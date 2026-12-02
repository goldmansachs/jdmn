/*
 * Copyright 2016 Goldman Sachs.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with the License.
 *
 * You may obtain a copy of the License at
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package com.gs.dmn;

import com.gs.dmn.ast.*;
import com.gs.dmn.ast.dmndi.DMNDI;
import com.gs.dmn.ast.dmndi.DMNDiagram;
import com.gs.dmn.ast.dmndi.DMNStyle;
import com.gs.dmn.ast.dmndi.DiagramElement;
import com.gs.dmn.error.SemanticErrorException;
import com.gs.dmn.feel.analysis.semantics.type.FEELType;
import com.gs.dmn.runtime.Pair;
import com.gs.dmn.serialization.DMNVersion;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.xml.namespace.QName;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static com.gs.dmn.ast.TBuiltinAggregator.COUNT;
import static com.gs.dmn.ast.TBuiltinAggregator.SUM;

public class DMNModelRepository {
    public static final String HREF_SEPARATOR = "#";
    public static final String FREE_TEXT_LANGUAGE = "free_text";

    private static final Pattern WORD = Pattern.compile("\\w+");

    protected static final Logger LOGGER = LoggerFactory.getLogger(DMNModelRepository.class);

    protected final List<TDefinitions> definitionsList;

    // Derived properties to optimise search
    protected final List<TDefinitions> allDefinitions = new ArrayList<>();
    protected final Map<String, TDefinitions> namespaceToDefinitions = new LinkedHashMap<>();
    // Cache for DRGElements and top ItemDefinitions initialized by the constructor
    protected final Map<TNamedElement, TDefinitions> elementToDefinitions = new LinkedHashMap<>();
    // Caches for DRG elements initialized on demand
    protected List<TInvocable> invocables;
    protected Map<String, TDRGElement> drgElementByName = new LinkedHashMap<>();
    protected Map<String, TInvocable> invocablesByName = new LinkedHashMap<>();
    protected Map<String, TDRGElement> drgElementByRef = new LinkedHashMap<>();
    protected Map<TDefinitions, List<TDecision>> decisionsByModel = new LinkedHashMap<>();
    protected Map<TDefinitions, List<TInputData>> inputDatasByModel = new LinkedHashMap<>();
    protected Map<TDefinitions, List<TBusinessKnowledgeModel>> bkmsByModel = new LinkedHashMap<>();
    protected Map<TDefinitions, List<TDecisionService>> dssByModel = new LinkedHashMap<>();

    public DMNModelRepository() {
        this(Collections.emptyList());
    }

    public DMNModelRepository(TDefinitions definitions) {
        this(Collections.singletonList(definitions));
    }

    public DMNModelRepository(List<TDefinitions> definitionsList) {
        this.definitionsList = definitionsList;
        // Normalize definitions
        if (definitionsList != null) {
            this.definitionsList.sort(Comparator.comparing((TDefinitions o) -> NameUtils.removeSingleQuotes(o.getName())));
            for (TDefinitions definitions : definitionsList) {
                this.allDefinitions.add(definitions);
                // Update caches
                if (!this.namespaceToDefinitions.containsKey(definitions.getNamespace())) {
                    this.namespaceToDefinitions.put(definitions.getNamespace(), definitions);
                } else {
                    throw new SemanticErrorException(String.format("Duplicated model namespace '%s'", definitions.getNamespace()));
                }
            }
        }

        // Process all definitions
        for (TDefinitions definitions : this.getAllDefinitions()) {
            // Normalize
            normalizeDefinitions(definitions);

            // Set derived properties
            for (TNamedElement element : findImports(definitions)) {
                this.elementToDefinitions.put(element, definitions);
            }
            addItemDefinitions(findTopLevelItemDefinitions(definitions), definitions);
            for (TDRGElement element : findDRGElements(definitions)) {
                this.elementToDefinitions.put(element, definitions);
            }
        }
    }

    private void addItemDefinitions(List<TItemDefinition> itemDefinitions, TDefinitions definitions) {
        for (TItemDefinition itemDefinition : itemDefinitions) {
            addItemDefinition(itemDefinition, definitions);
        }
    }

    private void addItemDefinition(TItemDefinition itemDefinition, TDefinitions definitions) {
        // Add both top level and inner ItemDefinitions
        this.elementToDefinitions.put(itemDefinition, definitions);
        // Add children
        List<TItemDefinition> itemComponent = itemDefinition.getItemComponent();
        for (TItemDefinition child : itemComponent) {
            // Could be a typeReference or a type definition
            if (!this.elementToDefinitions.containsKey(child)) {
                addItemDefinition(child, definitions);
            }
        }
    }

    protected void normalizeDefinitions(TDefinitions definitions) {
        if (definitions != null) {
            sortDRGElements(definitions.getDrgElement());
            sortNamedElements(definitions.getItemDefinition());
            sortDMNDI(definitions.getDMNDI());
        }
    }

    public Set<String> computeCachedElements(boolean cachingFlag, int cachingThreshold) {
        if (!cachingFlag) {
            return new LinkedHashSet<>();
        }

        LOGGER.info("Scanning for decisions to cache ...");

        Map<String, Integer> map = new LinkedHashMap<>();
        Map<String, TDecision> parentMap = new LinkedHashMap<>();
        for (TDefinitions definitions : this.getAllDefinitions()) {
            for (TDecision decision : findDecisions(definitions)) {
                addCachedChildren(definitions, decision, parentMap, map);
            }
            for (TDecisionService service : findDSs(definitions)) {
                addCachedChildren(definitions, service, parentMap, map);
            }
        }

        Set<String> result = new LinkedHashSet<>();
        for (Map.Entry<String, Integer> entry : map.entrySet()) {
            if (entry.getValue() > cachingThreshold) {
                String key = entry.getKey();
                TDecision drgElement = this.findDecisionByRef(parentMap.get(key), key);
                if (drgElement != null) {
                    result.add(cacheKey(drgElement));
                }
            }
        }

        LOGGER.info("Decisions to be cached: {}", String.join(", ", result));

        return result;
    }

    private void addCachedChildren(TDefinitions definitions, TDecision decision, Map<String, TDecision> parentMap, Map<String, Integer> map) {
        for (TInformationRequirement ir : decision.getInformationRequirement()) {
            TDMNElementReference requiredDecision = ir.getRequiredDecision();
            if (requiredDecision != null) {
                String href = normalizeHref(definitions.getNamespace(), requiredDecision);
                map.compute(href, (k, v) -> v == null ? 1 : v + 1);
                parentMap.put(href, decision);
            }
        }
    }

    private void addCachedChildren(TDefinitions definitions, TDecisionService decisionService, Map<String, TDecision> parentMap, Map<String, Integer> map) {
        for (TDMNElementReference inputDecisionRef : decisionService.getInputDecision()) {
            if (inputDecisionRef != null) {
                String href = normalizeHref(definitions.getNamespace(), inputDecisionRef);
                map.compute(href, (k, v) -> v == null ? 1 : v + 1);
                TDecision inputDecision = findDecisionByRef(decisionService, href);
                parentMap.put(href, inputDecision);
            }
        }
    }

    public static boolean isDMNImport(TImport import_) {
        if (import_ == null) {
            // Ignore invalid ones
            return false;
        } else {
            // Always the latest version - a transformation to latest is performed when reading
            return DMNVersion.LATEST.getNamespace().equals(import_.getImportType());
        }
    }

    public boolean isEmptyPrefixImport(TImport import_) {
        if (import_ == null || import_.getName() == null) {
            // Ignore invalid ones
            return false;
        } else {
            return StringUtils.isBlank(import_.getName());
        }
    }

    public boolean isEmptyPrefix(String prefix) {
        return StringUtils.isBlank(prefix);
    }

    public static boolean matchesPrefix(TImport import_, String prefix) {
        if (import_ == null || import_.getName() == null) {
            // Ignore invalid ones
            return false;
        } else if (StringUtils.isBlank(import_.getName()) && StringUtils.isBlank(prefix)) {
            return true;
        } else {
            return import_.getName().equals(prefix);
        }
    }

    public boolean matchesNamespace(TImport import_, String namespace) {
        if (import_ == null || import_.getNamespace() == null) {
            // Ignore invalid ones
            return false;
        } else {
            return import_.getNamespace().equals(namespace);
        }
    }

    public List<TDefinitions> getAllDefinitions() {
        return this.allDefinitions;
    }

    // Model name might not be unique
    public TDefinitions findModelByName(String modelName) {
        List<TDefinitions> result = new ArrayList<>();
        for (TDefinitions definitions : this.allDefinitions) {
            if (modelName.equals(definitions.getName())) {
                result.add(definitions);
            }
        }
        if (result.isEmpty()) {
            throw new SemanticErrorException(String.format("Cannot find model '%s'", modelName));
        } else if (result.size() == 1) {
            return result.get(0);
        } else {
            throw new SemanticErrorException(String.format("Model name '%s' is not unique", modelName));
        }
    }

    public void addElementMap(TDRGElement element, TDefinitions definitions) {
        this.elementToDefinitions.put(element, definitions);
    }

    public List<String> getImportedNames(TDefinitions definitions) {
        List<String> names = new ArrayList<>();
        for (TImport imp : definitions.getImport()) {
            if (isDMNImport(imp)) {
                String name = imp.getName();
                if (!StringUtils.isBlank(name) && !names.contains(name)) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    // Build the import graph
    public Graph<TDefinitions> createImportGraph() {
        return createImportGraph(DMNModelRepository::isDMNImport);
    }

    private Graph<TDefinitions> createImportGraph(Predicate<TImport> filter) {
        Graph<TDefinitions> graph = new Graph<>();
        graph.addNodes(this.allDefinitions);
        for (TDefinitions definitions : this.allDefinitions) {
            for (TImport imp : definitions.getImport()) {
                if (filter.test(imp)) {
                    String namespace = imp.getNamespace();
                    TDefinitions imported = findModelByNamespace(namespace);
                    graph.addEdge(definitions, imported);
                }
            }
        }
        return graph;
    }

    // Build the item definition type reference graph
    public Graph<TItemDefinition> createItemDefinitionGraph() {
        Graph<TItemDefinition> graph = new Graph<>();

        // Add all item definitions as nodes
        for (TDefinitions definitions : getAllDefinitions()) {
            List<TItemDefinition> topLevelItemDefinitions = findTopLevelItemDefinitions(definitions);
            for (TItemDefinition itemDef : topLevelItemDefinitions) {
                graph.addNode(itemDef);
            }
        }
        // Add edges based on typeRef relationships
        for (TDefinitions definitions : getAllDefinitions()) {
            List<TItemDefinition> itemDefinitions = findTopLevelItemDefinitions(definitions);
            for (TItemDefinition itemDef : itemDefinitions) {
                QName typeRef = itemDef.getTypeRef();
                TypeReference typeReference = TypeReference.toTypeReference(definitions, typeRef);
                TItemDefinition referencedItemDef = lookupItemDefinition(definitions, typeReference);
                if (referencedItemDef != null) {
                    graph.addEdge(itemDef, referencedItemDef);
                }
            }
        }

        return graph;
    }

    // Build the information requirements graph for Decisions only.
    // The Inputs, BKMs and DSs do not have information requirements
    public Graph<TDecision> createInformationRequirementGraph() {
        Graph<TDecision> requirementsGraph = new Graph<>();
        List<TDecision> allDecisions = findAllDecisions();

        // Add all decisions as nodes
        requirementsGraph.addNodes(allDecisions);

        // Add edges for each required decision
        for (TDecision decision : allDecisions) {
            List<DRGElementReference<TDecision>> directSubDecisions = directSubDecisions(decision);
            for (DRGElementReference<TDecision> subDecisionRef : directSubDecisions) {
                TDecision subDecision = subDecisionRef.getElement();
                if (subDecision != null) {
                    requirementsGraph.addEdge(decision, subDecision);
                }
            }
        }
        return requirementsGraph;
    }

    // Build the knowledge requirements graph for BKMs only
    // The Inputs, Decisions and DSs do not have KnowledgeRequirements
    public Graph<TBusinessKnowledgeModel> createKnowledgeRequirementGraph() {
        Graph<TBusinessKnowledgeModel> requirementsGraph = new Graph<>();
        List<TDefinitions> allDefinitions = getAllDefinitions();
        // Add BKMs as nodes
        for (TDefinitions definitions : allDefinitions) {
            List<TBusinessKnowledgeModel> bkms = findBKMs(definitions);
            requirementsGraph.addNodes(bkms);
        }

        // Add edges for each BKM
        for (TDefinitions definitions : allDefinitions) {
            List<TBusinessKnowledgeModel> bkms = findBKMs(definitions);
            for (TBusinessKnowledgeModel bkm : bkms) {
                List<TKnowledgeRequirement> krs = bkm.getKnowledgeRequirement();
                for (TKnowledgeRequirement kr : krs) {
                    TDMNElementReference reference = kr.getRequiredKnowledge();
                    TDRGElement drgElenent = findDRGElementByRef(bkm, reference.getHref());
                    if (drgElenent instanceof TBusinessKnowledgeModel child) {
                        requirementsGraph.addEdge(bkm, child);
                    }
                }
            }
        }
        return requirementsGraph;
    }

    public <T> List<List<T>> partition(List<T> list, BiFunction<T, T, Boolean> isSameGroup) {
        List<List<T>> result = new ArrayList<>();
        for (T element : list) {
            boolean found = false;
            for (List<T> group : result) {
                if (!group.isEmpty() && isSameGroup.apply(group.get(0), element)) {
                    group.add(element);
                    found = true;
                    break;
                }
            }
            if (!found) {
                List<T> newGroup = new ArrayList<>();
                newGroup.add(element);
                result.add(newGroup);
            }
        }
        return result;
    }

    public TDefinitions getModel(TNamedElement element) {
        return this.elementToDefinitions.get(element);
    }

    public TDefinitions findModelByNamespace(String namespace) {
        TDefinitions definitions = this.namespaceToDefinitions.get(namespace);
        if (definitions == null) {
            throw new SemanticErrorException(String.format("Cannot find DM for namespace '%s'", namespace));
        } else {
            return definitions;
        }
    }

    // Error location
    public String getNamespace(TNamedElement element) {
        TDefinitions definitions = this.elementToDefinitions.get(element);
        return definitions == null ? null : definitions.getNamespace();
    }

    public String getModelName(TNamedElement element) {
        TDefinitions definitions = this.elementToDefinitions.get(element);
        return definitions == null ? null : definitions.getName();
    }

    private List<TInvocable> findAllInvocables() {
        if (this.invocables == null) {
            this.invocables = new ArrayList<>();
            for (TDefinitions definitions : this.allDefinitions) {
                collectInvocables(definitions, this.invocables);
            }
        }
        return this.invocables;
    }

    public boolean isRecursiveBKM(TDRGElement element) {
        return element instanceof TBusinessKnowledgeModel && isRecursive(((TBusinessKnowledgeModel) element).getEncapsulatedLogic().getExpression(), element.getName());
    }

    public List<TDRGElement> findDRGElements(TDefinitions definitions) {
        return definitions.getDrgElement();
    }

    public List<TDecision> findAllDecisions() {
        List<TDecision> result = new ArrayList<>();
        for (TDefinitions definitions : this.getAllDefinitions()) {
            result.addAll(findDecisions(definitions));
        }
        return result;
    }

    public List<TDecision> findDecisions(TDefinitions definitions) {
        List<TDecision> result = this.decisionsByModel.get(definitions);
        if (result == null) {
            result = new ArrayList<>();
            collectDecisions(definitions, result);
            this.decisionsByModel.put(definitions, result);
        }
        return result;
    }

    public List<TInputData> findAllInputDatas() {
        List<TInputData> result = new ArrayList<>();
        for (TDefinitions definitions : this.getAllDefinitions()) {
            result.addAll(findInputDatas(definitions));
        }
        return result;
    }

    public List<TInputData> findInputDatas(TDefinitions definitions) {
        List<TInputData> result = this.inputDatasByModel.get(definitions);
        if (result == null) {
            result = new ArrayList<>();
            collectInputDatas(definitions, result);
            this.inputDatasByModel.put(definitions, result);
        }
        return result;
    }

    public List<TBusinessKnowledgeModel> findBKMs(TDefinitions definitions) {
        List<TBusinessKnowledgeModel> result = this.bkmsByModel.get(definitions);
        if (result == null) {
            result = new ArrayList<>();
            collectBKMs(definitions, result);
            this.bkmsByModel.put(definitions, result);
        }
        return result;
    }

    public List<TDecisionService> findDSs(TDefinitions definitions) {
        List<TDecisionService> result = this.dssByModel.get(definitions);
        if (result == null) {
            result = new ArrayList<>();
            collectDSs(definitions, result);
            this.dssByModel.put(definitions, result);
        }
        return result;
    }

    public String dsChildQName(DRGElementReference<? extends TDRGElement> reference) {
        return dsChildQName(reference.getImportPath(), reference.getElement());
    }

    private String dsChildQName(ImportPath relativeImportPath, TDRGElement element) {
        String label;
        if (ImportPath.isEmpty(relativeImportPath)) {
            label = element.getName();
        } else {
            String prefix = ImportPath.getImportName(relativeImportPath);
            label = "%s.%s".formatted(prefix, element.getName());
        }
        return label;
    }

    public List<TImport> findImports(TDefinitions definitions) {
        return definitions.getImport();
    }

    public String findNamespace(TDefinitions definitions, TypeReference reference) {
        if (definitions == null || reference == null) {
            return null;
        }

        if (isEmptyPrefix(reference.getPrefix())) {
            // Lookup local types
            TItemDefinition localItemDefinition = this.findLocalItemDefinition(definitions, reference.getName());
            if (localItemDefinition != null) {
                return definitions.getNamespace();
            }

            // Check FEEL types
            if (FEELType.FEEL_TYPE_NAMES.contains(reference.getName())) {
                return DMNVersion.LATEST.getFeelNamespace();
            }
        }

        // Lookup imported namespaces
        for (TImport import_ : definitions.getImport()) {
            if (isDMNImport(import_)) {
                if (matchesPrefix(import_, reference.getPrefix())) {
                    return import_.getNamespace();
                }
            }
        }

        // Check FEEL types
        if (DMNVersion.LATEST.getFeelPrefix().equals(reference.getPrefix())) {
            return DMNVersion.LATEST.getFeelNamespace();
        }

        return null;
    }

    public List<TItemDefinition> findTopLevelItemDefinitions(TDefinitions definitions) {
        return definitions.getItemDefinition();
    }

    protected void collectDecisions(TDefinitions definitions, List<TDecision> result) {
        for (TDRGElement element : definitions.getDrgElement()) {
            if (element instanceof TDecision) {
                result.add((TDecision) element);
            }
        }
    }

    protected void collectInputDatas(TDefinitions definitions, List<TInputData> result) {
        for (TDRGElement element : definitions.getDrgElement()) {
            if (element instanceof TInputData) {
                result.add((TInputData) element);
            }
        }
    }

    protected void collectBKMs(TDefinitions definitions, List<TBusinessKnowledgeModel> result) {
        for (TDRGElement element : definitions.getDrgElement()) {
            if (element instanceof TBusinessKnowledgeModel) {
                result.add((TBusinessKnowledgeModel) element);
            }
        }
    }

    protected void collectDSs(TDefinitions definitions, List<TDecisionService> result) {
        for (TDRGElement element : definitions.getDrgElement()) {
            if (element instanceof TDecisionService) {
                result.add((TDecisionService) element);
            }
        }
    }

    protected void collectInvocables(TDefinitions definitions, List<TInvocable> result) {
        for (TDRGElement element : definitions.getDrgElement()) {
            if (element instanceof TInvocable) {
                result.add((TInvocable) element);
            }
        }
    }

    public boolean hasComponents(TItemDefinition itemDefinition) {
        return !this.isEmpty(itemDefinition.getItemComponent());
    }

    public List<TItemDefinition> sortItemComponent(TItemDefinition itemDefinition) {
        if (itemDefinition == null || itemDefinition.getItemComponent() == null) {
            return new ArrayList<>();
        }
        List<TItemDefinition> children = new ArrayList<>(itemDefinition.getItemComponent());
        children.sort((o1, o2) -> {
            if (o1 == null && o2 == null) {
                return 0;
            } else if (o1 == null) {
                return 1;
            } else if (o2 == null) {
                return -1;
            } else {
                return o1.getName().compareTo(o2.getName());
            }
        });
        return children;
    }

    public Pair<TItemDefinition, TUnaryTests> findItemDefinitionAndAllowedValuesFor(TItemDefinition itemDefinition) {
        // 7.3.3. ItemDefinition metamodel If an ItemDefinition element contains one or
        // more allowedValues, the allowedValues specifies the complete range of values that this
        // ItemDefinition represents. If an ItemDefinition element does not contain allowedValues, its range
        // of allowed values is the full range of the referenced typeRef.
        // Scan the chain of ItemDefinitions and find the first allowedValues
        TUnaryTests restrictions = null;
        List<TItemDefinition> path = new ArrayList<>();
        while (true) {
            // Check for cycles
            if (path.contains(itemDefinition)) {
                path.add(itemDefinition);
                throw new SemanticErrorException("Cyclic type definitions '%s'".formatted(path));
            } else {
                path.add(itemDefinition);
            }

            // Collect constraints encountered first
            if (restrictions == null) {
                restrictions = itemDefinition.getAllowedValues();
            }
            TItemDefinition next = next(itemDefinition);

            // itemDefinition is element in the chain (has next == null)
            if (next == null) {
                break;
            } else {
                itemDefinition = next;
            }
        }
        return new Pair<>(itemDefinition, restrictions);
    }

    protected TItemDefinition next(TItemDefinition itemDefinition) {
        if (itemDefinition == null
                || itemDefinition.getTypeRef() == null
                || itemDefinition.isIsCollection()
                || !isEmpty(itemDefinition.getItemComponent())
                || itemDefinition.getFunctionItem() != null
        ) {
            return null;
        }
        TDefinitions model = getModel(itemDefinition);
        return lookupItemDefinition(model, TypeReference.toTypeReference(model, itemDefinition.getTypeRef()));
    }

    protected void sortDRGElements(List<? extends TDRGElement> elements) {
        elements.sort(Comparator.comparing((TDRGElement o) -> o == null || o.getName() == null ? "" : NameUtils.removeSingleQuotes(o.getName())));
    }

    public void sortNamedElements(List<? extends TNamedElement> elements) {
        elements.sort(Comparator.comparing((TNamedElement o) -> o == null || o.getName() == null ? "" : NameUtils.removeSingleQuotes(o.getName())));
    }

    private void sortDMNDI(DMNDI dmndi) {
        if (dmndi != null) {
            sortDMNDiagrams(dmndi);
            dmndi.getDMNStyle().sort(Comparator.comparing(this::styleKey));
        }
    }

    private String styleKey(DMNStyle s) {
        if (s == null) {
            return "";
        }
        return s.getId();
    }

    private void sortDMNDiagrams(DMNDI dmndi) {
        List<DMNDiagram> diagrams = dmndi.getDMNDiagram();
        diagrams.sort(Comparator.comparing(this::diagramKey));
        for (DMNDiagram d : diagrams) {
            d.getDMNDiagramElement().sort(Comparator.comparing(this::diagramElementKey));
        }
    }

    private String diagramKey(DMNDiagram d) {
        if (d == null) {
            return "";
        }
        return String.format("%s-%s", d.getName(), d.getId());
    }

    private String diagramElementKey(DiagramElement e) {
        if (e == null) {
            return "";
        }
        return String.format("%s-%s", e.getClass().getSimpleName(), e.getId());
    }

    public void sortNamedElementReferences(List<? extends DRGElementReference<? extends TNamedElement>> references) {
        references.sort(Comparator.comparing((DRGElementReference<? extends TNamedElement> o) -> NameUtils.removeSingleQuotes(o.getElementName())));
    }

    public TDRGElement findDRGElementByRef(TDRGElement parent, String href) {
        try {
            TDRGElement result;
            if (isAbsoluteURI(href)) {
                result = this.drgElementByRef.get(href);
                if (result == null) {
                    TDefinitions childDefinitions = this.findModelByNamespace(extractNamespaceURI(href));
                    result = findDRGElementByRef(childDefinitions, href);
                    // Update local cache
                    this.drgElementByRef.put(href, result);
                }
            } else {
                TDefinitions parentDefinitions = getModel(parent);
                result = findDRGElementById(parentDefinitions, href);
                TDefinitions childDefinitions = getModel(result);
                // Update local cache
                String key = makeRef(childDefinitions.getNamespace(), href);
                this.drgElementByRef.put(key, result);
            }
            if (result == null) {
                throw new SemanticErrorException(String.format("Cannot find DRG element for href='%s' in element '%s'", href, parent.getName()));
            } else {
                return result;
            }
        } catch (Exception e) {
            throw new SemanticErrorException(String.format("Cannot find DRG element for href='%s' in element '%s'", href, parent.getName()), e);
        }
    }

    private TDRGElement findDRGElementByRef(TDefinitions definitions, String href) {
        for (TDRGElement element : findDRGElements(definitions)) {
            if (sameId(element, href)) {
                return element;
            }
        }
        return null;
    }

    private TDRGElement findDRGElementById(TDefinitions definitions, String id) {
        TDRGElement element = findDRGElementByFilter(definitions, id, this::sameId);
        if (element == null) {
            throw new SemanticErrorException(String.format("Cannot find DRG element for id='%s' in model '%s%s%s'", id, definitions.getNamespace(), HREF_SEPARATOR, definitions.getName()));
        } else {
            return element;
        }
    }

    public TDecision findDecisionByRef(TDRGElement parent, String href) {
        TDRGElement drgElement = findDRGElementByRef(parent, href);
        if (drgElement instanceof TDecision) {
            return (TDecision) drgElement;
        } else {
            throw new SemanticErrorException(String.format("Cannot find Decision element for href='%s'", href));
        }
    }

    public TInputData findInputDataByRef(TDRGElement parent, String href) {
        TDRGElement drgElement = findDRGElementByRef(parent, href);
        if (drgElement instanceof TInputData) {
            return (TInputData) drgElement;
        } else {
            throw new SemanticErrorException(String.format("Cannot find InputData element for href='%s'", href));
        }
    }

    public TInvocable findInvocableByRef(TDRGElement parent, String href) {
        TDRGElement drgElement = findDRGElementByRef(parent, href);
        if (drgElement instanceof TInvocable) {
            return (TInvocable) drgElement;
        } else {
            throw new SemanticErrorException(String.format("Cannot find TInvocable element for href='%s'", href));
        }
    }

    public TInvocable findInvocableByName(String name) {
        TInvocable result = this.invocablesByName.get(name);
        if (result == null) {
            List<TInvocable> value = new ArrayList<>();
            for (TInvocable invocable : findAllInvocables()) {
                if (sameName(invocable, name)) {
                    value.add(invocable);
                }
            }
            if (value.size() == 1) {
                result = value.get(0);
                this.invocablesByName.put(name, result);
            } else if (value.size() > 1) {
                throw new SemanticErrorException(String.format("Found %s business knowledge models for name='%s'", value.size(), name));
            }
        }
        if (result == null) {
            throw new SemanticErrorException(String.format("Cannot find business knowledge model for name='%s'", name));
        } else {
            return result;
        }
    }

    public TDRGElement findDRGElementByName(String namespace, String name) {
        TDefinitions definitions = this.namespaceToDefinitions.get(namespace);
        if (definitions == null) {
            throw new SemanticErrorException(String.format("Cannot find model for namespace '%s'", namespace));
        }
        return findDRGElementByName(definitions, name);
    }

    public TDRGElement findDRGElementByName(TDefinitions definitions, String name) {
        TDRGElement element = findDRGElementByFilter(definitions, name, this::sameName);
        if (element == null) {
            throw new SemanticErrorException(String.format("Cannot find DRG element for name='%s'", name));
        } else {
            return element;
        }
    }

    private TDRGElement findDRGElementByFilter(TDefinitions definitions, String property, BiFunction<TNamedElement, String, Boolean> filter) {
        if (definitions == null) {
            throw new SemanticErrorException(String.format("Cannot find element for '%s'. Missing DM", property));
        }

        // Lookup in current model
        TDRGElement result = null;
        for (TDRGElement element : findDRGElements(definitions)) {
            if (filter.apply(element, property)) {
                result = element;
                break;
            }
        }
        return result;
    }

    public TDRGElement findDRGElementByName(String name) {
        TDRGElement result = this.drgElementByName.get(name);
        if (result == null) {
            List<TDRGElement> value = new ArrayList<>();
            for (TDefinitions definitions : getAllDefinitions()) {
                for (TDRGElement element : findDRGElements(definitions)) {
                    if (sameName(element, name)) {
                        value.add(element);
                    }
                }
            }
            if (value.size() == 1) {
                result = value.get(0);
                this.drgElementByName.put(name, result);
            } else if (value.size() > 1) {
                throw new SemanticErrorException(String.format("Found %s DRG elements for name='%s'", value.size(), name));
            }
        }
        if (result == null) {
            throw new SemanticErrorException(String.format("Cannot find element for name='%s'", name));
        } else {
            return result;
        }
    }

    public String getAttribute(TDMNElement element, String namespace, String localPart) {
        if (element == null || namespace == null || localPart == null) {
            return null;
        }
        return getAttribute(element, new QName(namespace, localPart));
    }

    public String getAttribute(TDMNElement element, QName qName) {
        if (element == null || qName == null) {
            return null;
        }
        Map<QName, String> otherAttributes = element.getOtherAttributes();
        return otherAttributes == null ? null : otherAttributes.get(qName);
    }

    public boolean sameId(TDMNElement element, String href) {
        String id = extractId(href);
        return element.getId().equals(id);
    }

    public boolean sameName(TNamedElement element, String name) {
        return element.getName().equals(name);
    }

    public <T extends TDRGElement> DRGElementReference<T> makeDRGElementReference(T element) {
        return makeDRGElementReference(new ImportPath(), element);
    }

    public <T extends TDRGElement> DRGElementReference<T> makeDRGElementReference(String importName, T element) {
        return makeDRGElementReference(new ImportPath(importName), element);
    }

    public <T extends TDRGElement> DRGElementReference<T> makeDRGElementReference(ImportPath importPath, T element) {
        return new DRGElementReference<>(importPath, getNamespace(element), getModelName(element), element);
    }

    public List<DRGElementReference<TInputData>> directInputDatas(TDRGElement parent) {
        List<DRGElementReference<TInputData>> result = new ArrayList<>();
        // Add reference for direct children
        List<TDMNElementReference> references = requiredInputDataReferences(parent);
        for (TDMNElementReference reference : references) {
            TInputData child = findInputDataByRef(parent, reference.getHref());
            if (child != null) {
                ImportPath importPath = findRelativeImportPath(parent, reference);
                result.add(makeDRGElementReference(importPath, child));
            } else {
                throw new SemanticErrorException(String.format("Cannot find InputData for '%s' in parent '%s'", reference.getHref(), parent.getName()));
            }
        }
        return result;
    }

    public List<DRGElementReference<TInputData>> inputDataClosure(DRGElementReference<? extends TDRGElement> parentReference, DRGElementFilter drgElementFilter) {
        return drgElementFilter.filterInputs(collectTransitiveInputDatas(parentReference));
    }

    protected List<DRGElementReference<TInputData>> collectTransitiveInputDatas(DRGElementReference<? extends TDRGElement> parentReference) {
        TDRGElement parent = parentReference.getElement();
        ImportPath parentImportPath = parentReference.getImportPath();
        List<DRGElementReference<TInputData>> result = new ArrayList<>();
        // Add reference for direct children
        List<TDMNElementReference> references = requiredInputDataReferences(parent);
        for (TDMNElementReference reference : references) {
            TInputData child = findInputDataByRef(parent, reference.getHref());
            if (child != null) {
                ImportPath importPath = findAbsoluteImportPath(parent, reference, parentImportPath);
                result.add(makeDRGElementReference(importPath, child));
            } else {
                throw new SemanticErrorException(String.format("Cannot find InputData for '%s' in parent '%s'", reference.getHref(), parent.getName()));
            }
        }

        // Process direct children and update reference
        List<TDMNElementReference> childReferences = requiredDecisionReferences(parent);
        for (TDMNElementReference reference : childReferences) {
            TDecision child = findDecisionByRef(parent, reference.getHref());
            if (child != null) {
                // Update reference for descendants
                ImportPath importPath = findAbsoluteImportPath(parent, reference, parentImportPath);
                List<DRGElementReference<TInputData>> inputReferences = collectTransitiveInputDatas(makeDRGElementReference(importPath, child));
                result.addAll(inputReferences);
            } else {
                throw new SemanticErrorException(String.format("Cannot find Decision for '%s' in parent '%s'", reference.getHref(), parent.getName()));
            }
        }
        return result;
    }

    public List<DRGElementReference<TDecision>> directSubDecisions(TDRGElement parent) {
        List<DRGElementReference<TDecision>> result = new ArrayList<>();
        if (parent instanceof TDecision) {
            // Add reference for direct children
            for (TInformationRequirement ir : ((TDecision) parent).getInformationRequirement()) {
                TDMNElementReference reference = ir.getRequiredDecision();
                if (reference != null) {
                    TDecision child = findDecisionByRef(parent, reference.getHref());
                    ImportPath importPath = findRelativeImportPath(parent, reference);
                    result.add(makeDRGElementReference(importPath, child));
                }
            }
        } else if (parent instanceof TDecisionService) {
            // Add reference for direct children
            result.addAll(directOutputDecisions((TDecisionService) parent));
        }
        sortNamedElementReferences(result);
        return result;
    }

    public List<DRGElementReference<TDecision>> directOutputDecisions(TDecisionService parent) {
        List<DRGElementReference<TDecision>> result = new ArrayList<>();
        // Add reference for direct children
        for (TDMNElementReference inputDecisionRef : parent.getOutputDecision()) {
            TDecision child = findDecisionByRef(parent, inputDecisionRef.getHref());
            ImportPath importPath = findRelativeImportPath(parent, inputDecisionRef);
            result.add(makeDRGElementReference(importPath, child));
        }
        sortNamedElementReferences(result);
        return result;
    }

    public List<DRGElementReference<TInputData>> directInputDatas(TDecisionService parent) {
        List<DRGElementReference<TInputData>> result = new ArrayList<>();
        // Add reference for direct children
        for (TDMNElementReference inputDecisionRef : parent.getInputData()) {
            TInputData child = findInputDataByRef(parent, inputDecisionRef.getHref());
            ImportPath importPath = findRelativeImportPath(parent, inputDecisionRef);
            result.add(makeDRGElementReference(importPath, child));
        }
        return result;
    }

    public List<DRGElementReference<TDecision>> directInputDecisions(TDecisionService parent) {
        List<DRGElementReference<TDecision>> result = new ArrayList<>();
        // Add reference for direct children
        for (TDMNElementReference inputDecisionRef : parent.getInputDecision()) {
            TDecision child = findDecisionByRef(parent, inputDecisionRef.getHref());
            ImportPath importPath = findRelativeImportPath(parent, inputDecisionRef);
            result.add(makeDRGElementReference(importPath, child));
        }
        return result;
    }

    public List<DRGElementReference<? extends TDRGElement>> dsInputs(TDecisionService service) {
        List<DRGElementReference<? extends TDRGElement>> inputs = new ArrayList<>();
        inputs.addAll(directInputDatas(service));
        inputs.addAll(directInputDecisions(service));
        return inputs;
    }

    public List<DRGElementReference<TInvocable>> directSubInvocables(TDRGElement element) {
        List<DRGElementReference<TInvocable>> result = new ArrayList<>();
        // Add reference for direct children
        List<TKnowledgeRequirement> knowledgeRequirements = knowledgeRequirements(element);
        for (TKnowledgeRequirement kr : knowledgeRequirements) {
            TDMNElementReference reference = kr.getRequiredKnowledge();
            if (reference != null) {
                TInvocable invocable = findInvocableByRef(element, reference.getHref());
                if (invocable != null) {
                    ImportPath importPath = findRelativeImportPath(element, reference);
                    result.add(makeDRGElementReference(importPath, invocable));
                } else {
                    throw new SemanticErrorException(String.format("Cannot find Invocable for '%s'", reference.getHref()));
                }
            }
        }
        return result;
    }

    public List<DRGElementReference<? extends TDRGElement>> directDRGElements(TDRGElement element) {
        List<DRGElementReference<? extends TDRGElement>> result = new ArrayList<>();
        result.addAll(directInputDatas(element));
        result.addAll(directSubDecisions(element));
        result.addAll(directSubInvocables(element));
        return result;
    }

    protected List<TDMNElementReference> requiredInputDataReferences(TDRGElement parent) {
        List<TDMNElementReference> references = new ArrayList<>();
        if (parent instanceof TDecision) {
            List<TInformationRequirement> informationRequirements = ((TDecision) parent).getInformationRequirement();
            references.addAll(informationRequirements.stream().map(TInformationRequirement::getRequiredInput).filter(Objects::nonNull).toList());
        } else if (parent instanceof TDecisionService) {
            List<TDMNElementReference> inputData = ((TDecisionService) parent).getInputData();
            references.addAll(inputData.stream().filter(Objects::nonNull).toList());
        }
        return references;
    }

    protected List<TDMNElementReference> requiredDecisionReferences(TDRGElement parent) {
        List<TDMNElementReference> references = new ArrayList<>();
        if (parent instanceof TDecision) {
            List<TInformationRequirement> informationRequirements = ((TDecision) parent).getInformationRequirement();
            references.addAll(informationRequirements.stream().map(TInformationRequirement::getRequiredDecision).filter(Objects::nonNull).toList());
        } else if (parent instanceof TDecisionService) {
            List<TDMNElementReference> inputDecisions = ((TDecisionService) parent).getInputDecision();
            references.addAll(inputDecisions.stream().filter(Objects::nonNull).toList());
            List<TDMNElementReference> outputDecisions = ((TDecisionService) parent).getOutputDecision();
            references.addAll(outputDecisions.stream().filter(Objects::nonNull).toList());
            List<TDMNElementReference> encapsulatedDecision = ((TDecisionService) parent).getEncapsulatedDecision();
            references.addAll(encapsulatedDecision.stream().filter(Objects::nonNull).toList());
        }
        return references;
    }

    protected List<TKnowledgeRequirement> knowledgeRequirements(TDRGElement element) {
        List<TKnowledgeRequirement> knowledgeRequirements;
        if (element instanceof TDecision) {
            knowledgeRequirements = ((TDecision) element).getKnowledgeRequirement();
        } else if (element instanceof TBusinessKnowledgeModel) {
            knowledgeRequirements = ((TBusinessKnowledgeModel) element).getKnowledgeRequirement();
        } else {
            knowledgeRequirements = new ArrayList<>();
        }
        return knowledgeRequirements;
    }

    public TDecisionTable decisionTable(TDRGElement element) {
        TExpression expression = expression(element);
        if (expression instanceof TDecisionTable) {
            return (TDecisionTable) expression;
        } else {
            throw new SemanticErrorException(String.format("Cannot find decision table in element '%s'", element.getName()));
        }
    }

    public boolean isLibraryImport(TImport import_) {
        return DMNVersion.FEEL_LIBRARY_IMPORT.equals(import_.getImportType());
    }

    public boolean isNull(String typeRef) {
        return typeRef == null;
    }

    public boolean isNull(TypeReference typeRef) {
        return typeRef == null;
    }

    public boolean isAny(TypeReference typeRef) {
        return typeRef != null && "Any".equals(typeRef.getName());
    }

    public boolean isNullOrAny(TypeReference typeRef) {
        return isNull(typeRef) || isAny(typeRef);
    }

    public TItemDefinition lookupItemDefinition(TDefinitions model, TypeReference typeReference) {
        return lookupItemDefinition(model, typeReference, new ArrayList<>());
    }

    public TItemDefinition lookupItemDefinition(TDefinitions parentModel, TypeReference typeReference, List<TDefinitions> path) {
        if (parentModel == null || typeReference == null) {
            return null;
        }

        // Check for import cycles
        if (path.contains(parentModel)) {
            List<TDefinitions> newPath = makeNewPath(path, parentModel);
            LOGGER.warn("Import cycle detected '%s'".formatted(newPath.stream().map(TNamedElement::getName).collect(Collectors.joining(", "))));
            return null;
        }

        // Check user types
        String prefix = typeReference.getPrefix();
        String name = typeReference.getName();
        if (isEmptyPrefix(prefix)) {
            // Search local item definition in parent model
            TItemDefinition referencedItemDef = findLocalItemDefinition(parentModel, name);
            if (referencedItemDef != null) {
                return referencedItemDef;
            }

            // Search in imported models with empty prefix
            List<TImport> importList = parentModel.getImport();
            for (TImport import_ : importList) {
                if (isDMNImport(import_)) {
                    if (isEmptyPrefixImport(import_)) {
                        TDefinitions importedModel = findModelByNamespace(import_.getNamespace());
                        referencedItemDef = findLocalItemDefinition(importedModel, name);
                        if (referencedItemDef != null) {
                            return referencedItemDef;
                        }
                    }
                }
            }
        } else {
            // Search in imported model with the same prefix
            List<TImport> importList = parentModel.getImport();
            for (TImport import_ : importList) {
                if (isDMNImport(import_)) {
                    if (matchesPrefix(import_, prefix)) {
                        // Check imported models
                        TDefinitions importedModel = findModelByNamespace(import_.getNamespace());
                        TItemDefinition referencedItemDef = findLocalItemDefinition(importedModel, name);
                        if (referencedItemDef != null) {
                            return referencedItemDef;
                        }
                    }
                }
            }
        }

        return null;
    }

    private TItemDefinition findLocalItemDefinition(TDefinitions definitions, String name) {
        if (definitions == null) {
            return null;
        }

        List<TItemDefinition> itemDefinitionList = findTopLevelItemDefinitions(definitions);
        for (TItemDefinition itemDef : itemDefinitionList) {
            if (itemDef.getName().equals(name)) {
                return itemDef;
            }
        }
        return null;
    }

    private List<TDefinitions> makeNewPath(List<TDefinitions> path, TDefinitions model) {
        List<TDefinitions> newPath = new ArrayList<>(path);
        newPath.add(model);
        return newPath;
    }

    public List<DRGElementReference<? extends TDRGElement>> sortedUniqueInputs(TDecision decision, DRGElementFilter drgElementFilter) {
        List<DRGElementReference<? extends TDRGElement>> inputs = new ArrayList<>();
        inputs.addAll(directInputDatas(decision));
        inputs.addAll(directSubDecisions(decision));
        List<DRGElementReference<? extends TDRGElement>> result = drgElementFilter.filterDRGElements(inputs);
        sortNamedElementReferences(result);
        return result;
    }

    public boolean hasDefaultValue(TDecisionTable decisionTable) {
        List<TOutputClause> outputClauses = decisionTable.getOutput();
        for (TOutputClause output : outputClauses) {
            TLiteralExpression defaultOutputEntry = output.getDefaultOutputEntry();
            if (defaultOutputEntry != null) {
                return true;
            }
        }
        return false;
    }

    public TExpression expression(TDRGElement element) {
        if (element instanceof TDecision) {
            return ((TDecision) element).getExpression();
        } else if (element instanceof TBusinessKnowledgeModel) {
            TFunctionDefinition encapsulatedLogic = ((TBusinessKnowledgeModel) element).getEncapsulatedLogic();
            if (encapsulatedLogic != null) {
                return encapsulatedLogic.getExpression();
            }
        } else if (element instanceof TDecisionService) {
            return null;
        } else {
            throw new UnsupportedOperationException(String.format("'%s' is not supported yet", element.getClass().getSimpleName()));
        }
        return null;
    }

    public boolean isLiteralExpression(TDRGElement element) {
        return expression(element) instanceof TLiteralExpression;
    }

    public boolean isFreeTextLiteralExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TLiteralExpression
                && FREE_TEXT_LANGUAGE.equals(((TLiteralExpression) expression).getExpressionLanguage());
    }

    public boolean isDecisionTableExpression(TDRGElement element) {
        return expression(element) instanceof TDecisionTable;
    }

    public boolean isCompoundDecisionTable(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TDecisionTable
                && ((TDecisionTable) expression).getOutput() != null
                && ((TDecisionTable) expression).getOutput().size() > 1;
    }

    public boolean isInvocationExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TInvocation;
    }

    public boolean isContextExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TContext;
    }

    public boolean isListExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TList;
    }

    public boolean isRelationExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TRelation;
    }

    public boolean isFunctionDefinitionExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TFunctionDefinition;
    }

    public boolean isFEELFunction(TFunctionKind kind) {
        return kind == null || kind == TFunctionKind.FEEL;
    }

    public boolean isJavaFunction(TFunctionKind kind) {
        return kind == TFunctionKind.JAVA;
    }

    public boolean isConditionalExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TConditional;
    }

    public boolean isFilterExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TFilter;
    }

    public boolean isForExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TFor;
    }

    public boolean isSomeExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TSome;
    }

    public boolean isEveryExpression(TDRGElement element) {
        TExpression expression = expression(element);
        return expression instanceof TEvery;
    }


    //
    // Item definition related functions
    //
    public boolean isEmpty(List<TItemDefinition> list) {
        return list == null || list.isEmpty();
    }

    public TypeReference variableTypeRef(TDefinitions model, TInformationItem element) {
        TInformationItem variable = variable(element);
        return variable == null ? null : TypeReference.toTypeReference(model, variable.getTypeRef());
    }

    public TypeReference variableTypeRef(TDefinitions model, TDRGElement element) {
        TInformationItem variable = variable(element);
        TypeReference typeRef = variable == null ? null : TypeReference.toTypeReference(model, variable.getTypeRef());
        // Derive from expression
        if (isNull(typeRef) && element instanceof TDecision) {
            typeRef = inferExpressionTypeRef(model, element);
        }
        return typeRef;
    }

    public TypeReference outputTypeRef(TDefinitions model, TDRGElement element) {
        // Derive from variable
        TInformationItem variable = variable(element);
        TypeReference typeRef = variable == null ? null : TypeReference.toTypeReference(model, variable.getTypeRef());
        // Derive from expression
        if (isNull(typeRef)) {
            typeRef = inferExpressionTypeRef(model, element);
        }
        return typeRef;
    }

    public TypeReference inferExpressionTypeRef(TDefinitions model, TDRGElement element) {
        TypeReference typeRef = null;
        // Derive from expression
        TExpression expression = expression(element);
        if (expression != null) {
            typeRef = TypeReference.toTypeReference(model, expression.getTypeRef());
            if (isNull(typeRef)) {
                if (expression instanceof TContext) {
                    // Derive from return entry
                    List<TContextEntry> contextEntryList = ((TContext) expression).getContextEntry();
                    for (TContextEntry ce : contextEntryList) {
                        if (ce.getVariable() == null) {
                            TExpression returnExp = ce.getExpression();
                            if (returnExp != null) {
                                typeRef = TypeReference.toTypeReference(model, returnExp.getTypeRef());
                            }
                        }
                    }
                } else if (expression instanceof TDecisionTable dt) {
                    // Derive from output clauses and rules
                    List<TOutputClause> outputList = dt.getOutput();
                    if (outputList.size() == 1) {
                        typeRef = TypeReference.toTypeReference(model, outputList.get(0).getTypeRef());
                        if (isNull(typeRef)) {
                            // Derive from rules
                            List<TDecisionRule> ruleList = dt.getRule();
                            List<TLiteralExpression> outputEntry = ruleList.get(0).getOutputEntry();
                            typeRef = TypeReference.toTypeReference(model, outputEntry.get(0).getTypeRef());
                        }
                        // Apply aggregation and hit policy
                        if (dt.getHitPolicy() == THitPolicy.COLLECT) {
                            // Type is list
                            typeRef = null;
                        }
                        TBuiltinAggregator aggregation = dt.getAggregation();
                        if (aggregation == SUM || aggregation == COUNT) {
                            typeRef = TypeReference.toTypeReference((TDefinitions) null, "number");
                        }
                    }
                }
            }
        }
        return typeRef;
    }

    //
    // Decision Service related functions
    //
    public TDecision getOutputDecision(TDecisionService decisionService) {
        List<TDMNElementReference> outputDecisionList = decisionService.getOutputDecision();
        if (outputDecisionList.size() != 1) {
            throw new SemanticErrorException(String.format("Missing or more than one decision services in BKM '%s'", decisionService.getName()));
        }
        return this.findDecisionByRef(decisionService, outputDecisionList.get(0).getHref());
    }

    //
    // DecisionTable related functions
    //
    public boolean isSingleHit(THitPolicy policy) {
        return policy == THitPolicy.FIRST
                || policy == THitPolicy.UNIQUE
                || policy == THitPolicy.ANY
                || policy == THitPolicy.PRIORITY
                || policy == null;
    }

    public boolean isFirstSingleHit(THitPolicy policy) {
        return policy == THitPolicy.FIRST;
    }

    public boolean atLeastTwoRules(TDecisionTable expression) {
        return expression.getRule() != null && expression.getRule().size() >= 2;
    }

    public boolean isMultipleHit(THitPolicy hitPolicy) {
        return THitPolicy.COLLECT == hitPolicy
                || THitPolicy.RULE_ORDER == hitPolicy
                || THitPolicy.OUTPUT_ORDER == hitPolicy
                ;
    }

    public boolean isOutputOrderHit(THitPolicy hitPolicy) {
        return THitPolicy.PRIORITY == hitPolicy
                || THitPolicy.OUTPUT_ORDER == hitPolicy
                ;
    }

    public boolean hasAggregator(TDecisionTable decisionTable) {
        return decisionTable.getAggregation() != null;
    }

    public int rulesCount(TDRGElement element) {
        TExpression expression = expression(element);
        if (expression instanceof TDecisionTable) {
            List<TDecisionRule> rules = ((TDecisionTable) expression).getRule();
            return rules == null ? 0 : rules.size();
        } else {
            return -1;
        }
    }

    public String outputClauseName(TDRGElement element, TOutputClause output) {
        // Try TOutputClause.name
        String outputClauseName = output.getName();
        // Try variable.name from parent
        if (StringUtils.isBlank(outputClauseName)) {
            if (!isCompoundDecisionTable(element)) {
                TInformationItem variable = variable(element);
                if (variable != null) {
                    outputClauseName = variable.getName();
                }
            }
        }
        if (StringUtils.isBlank(outputClauseName)) {
            throw new SemanticErrorException(String.format("Cannot resolve name for outputClause '%s' in element '%s'", output.getId(), element.getName()));
        }
        return outputClauseName;
    }

    public String annotationClauseName(TDRGElement parent, TDecisionTable decisionTable, int annotationIndex) {
        List<TRuleAnnotationClause> annotationClauses = decisionTable.getAnnotation();
        String annotationName = "";
        if (0 <= annotationIndex && annotationIndex < annotationClauses.size()) {
            annotationName = annotationClauses.get(annotationIndex).getName();
        } else {
            throw new SemanticErrorException(String.format("Cannot find annotationClause with index %s in element '%s'", annotationIndex, parent.getName()));
        }
        if (StringUtils.isBlank(annotationName)) {
            throw new SemanticErrorException(String.format("Cannot resolve name for annotationClause with index %s in element '%s'", annotationIndex, parent.getName()));
        }
        return annotationName;
    }

    public TInformationItem variable(TNamedElement element) {
        if (element instanceof TInputData) {
            return ((TInputData) element).getVariable();
        } else if (element instanceof TDecision) {
            return ((TDecision) element).getVariable();
        } else if (element instanceof TInvocable) {
            return ((TInvocable) element).getVariable();
        } else if (element instanceof TInformationItem) {
            return (TInformationItem) element;
        }
        return null;
    }

    public String namespace(TNamedElement element) {
        TDefinitions model = getModel(element);
        if (model != null) {
            return model.getNamespace();
        } else {
            return "";
        }
    }

    public String name(TNamedElement element) {
        String name = null;
        if (element != null) {
            name = element.getName();
        }
        if (StringUtils.isBlank(name)) {
            throw new SemanticErrorException(String.format("Name cannot be null for element '%s'", element == null ? null : element.getId()));
        }
        return name.trim();
    }

    public String label(TDMNElement element) {
        String label = element.getLabel();
        return label == null ? "" : label.replace('\"', '\'');
    }

    public String displayName(TNamedElement element) {
        String name = label(element);
        if (StringUtils.isBlank(name)) {
            name = element.getName();
        }
        if (StringUtils.isBlank(name)) {
            throw new SemanticErrorException(String.format("Display name cannot be null for element '%s'", element.getId()));
        }
        return name.trim();
    }

    public String qualifiedName(QualifiedName qName) {
        return qualifiedName(qName.getNamespace(), qName.getName());
    }

    public String qualifiedName(TNamedElement element) {
        String namespace = namespace(element);
        String name = name(element);
        return qualifiedName(namespace, name);
    }

    public String qualifiedName(DRGElementReference<? extends TDRGElement> reference) {
        return qualifiedName(reference.getNamespace(), reference.getElementName());
    }

    public String qualifiedName(String namespace, String elementName) {
        if (StringUtils.isBlank(namespace)) {
            return elementName;
        } else {
            return String.format("%s%s%s", namespace, DMNModelRepository.HREF_SEPARATOR, elementName);
        }
    }

    public String cacheKey(TNamedElement element) {
        return qualifiedName(element);
    }

    public String lazyEvaluationKey(TDRGElement element) {
        return qualifiedName(element);
    }

    public ImportPath findRelativeImportPath(TDRGElement parent, TDMNElementReference reference) {
        return findAbsoluteImportPath(parent, reference, new ImportPath());
    }

    public ImportPath findRelativeImportPath(TDRGElement parent, TDRGElement child) {
        TDefinitions parentModel = getModel(parent);
        String childNamespace = getNamespace(child);
        return findRelativeImportPath(parentModel, childNamespace);
    }

    private ImportPath findRelativeImportPath(TDefinitions parentDefinitions, String namespace) {
        return findAbsoluteImportPath(parentDefinitions, namespace, new ImportPath());
    }

    public ImportPath findAbsoluteImportPath(TDRGElement parent, TDMNElementReference reference, ImportPath parentPath) {
        TDefinitions parentDefinitions = this.elementToDefinitions.get(parent);
        String namespaceURI = extractNamespaceURI(reference.getHref());
        return findAbsoluteImportPath(parentDefinitions, namespaceURI, parentPath);
    }

    private ImportPath findAbsoluteImportPath(TDefinitions parentDefinitions, String namespace, ImportPath parentPath) {
        if (namespace == null || parentDefinitions.getNamespace().equals(namespace)) {
            // Same model
            return parentPath;
        } else {
            // Check imported declarations
            for (TImport import_ : parentDefinitions.getImport()) {
                if (isDMNImport(import_)) {
                    if (matchesNamespace(import_, namespace)) {
                        return new ImportPath(parentPath, import_.getName());
                    }
                }
            }
        }
        throw new SemanticErrorException(String.format("Cannot not find import for '%s' in '%s:%s'", namespace, parentDefinitions.getNamespace(), parentDefinitions.getName()));
    }

    protected static String makeRef(String absoluteURI, String href) {
        if (StringUtils.isBlank(absoluteURI)) {
            return href;
        } else {
            return absoluteURI + href;
        }
    }

    private static String normalizeHref(String absoluteURI, TDMNElementReference elementReference) {
        String href = elementReference.getHref();
        if (!isAbsoluteURI(href)) {
            href = makeRef(absoluteURI, href);
        }
        return href;
    }

    // absolute URI is a namespace
    public String extractNamespaceURI(String href) {
        String namespace = null;
        if (isAbsoluteURI(href)) {
            namespace = href.substring(0, href.indexOf(HREF_SEPARATOR));
        }
        return namespace;
    }

    public String extractId(String href) {
        if (isAbsoluteURI(href)) {
            href = href.substring(href.indexOf(HREF_SEPARATOR) + 1);
        } else if (href != null && href.startsWith(HREF_SEPARATOR)) {
            href = href.substring(1);
        }
        return href;
    }

    protected static boolean isAbsoluteURI(String href) {
        return href != null && href.indexOf(HREF_SEPARATOR) > 0;
    }

    private boolean isRecursive(TExpression exp, String bkm) {
        if (exp instanceof TLiteralExpression) {
            String text = ((TLiteralExpression) exp).getText();
            Matcher matcher = WORD.matcher(text);
            while (matcher.find()) {
                if (bkm.equals(matcher.group())) {
                    return true;
                }
            }
        }
        return false;
    }
}
