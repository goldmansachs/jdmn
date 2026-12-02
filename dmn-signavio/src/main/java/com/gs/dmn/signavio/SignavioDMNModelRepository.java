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
package com.gs.dmn.signavio;

import com.gs.dmn.DMNModelRepository;
import com.gs.dmn.DRGElementReference;
import com.gs.dmn.Graph;
import com.gs.dmn.ImportPath;
import com.gs.dmn.ast.*;
import com.gs.dmn.error.SemanticErrorException;
import com.gs.dmn.signavio.extension.MultiInstanceDecisionLogic;
import com.gs.dmn.signavio.extension.SignavioExtension;
import org.apache.commons.lang3.StringUtils;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;
import java.util.*;
import java.util.stream.Collectors;

import static com.gs.dmn.serialization.DMNVersion.LATEST;
import static com.gs.dmn.signavio.extension.SignavioExtension.SIG_EXT_NAMESPACE;

public class SignavioDMNModelRepository extends DMNModelRepository {
    private String schemaNamespace = SIG_EXT_NAMESPACE;
    private final String[] schemaPrefixes = new String[] {
        "signavio", "sigExt", XMLConstants.DEFAULT_NS_PREFIX
    };

    private QName diagramIdQName = new QName(this.schemaNamespace, "diagramId");
    private QName shapeIdQName = new QName(this.schemaNamespace, "shapeId");
    private QName glossaryIdQName = new QName(this.schemaNamespace, "glossaryId");

    public final SignavioExtension extension = new SignavioExtension(this);

    private final Map<String, TDRGElement> cache = new LinkedHashMap<>();
    private final Set<TInputData> iterators = new LinkedHashSet<>();

    public SignavioDMNModelRepository() {
        this(Collections.emptyList());
    }

    public SignavioDMNModelRepository(TDefinitions definitions) {
        this(Collections.singletonList(definitions));
    }

    public SignavioDMNModelRepository(List<TDefinitions> definitionsList) {
        super(definitionsList);
        populateSignavioCaches(definitionsList);
    }

    // Testing only
    public SignavioDMNModelRepository(TDefinitions definitions, String schemaNamespace) {
        this(Collections.singletonList(definitions), schemaNamespace);
    }

    // Testing only
    public SignavioDMNModelRepository(List<TDefinitions> definitionsList, String schemaNamespace) {
        super(definitionsList);
        this.schemaNamespace = schemaNamespace;
        this.diagramIdQName = new QName(schemaNamespace, "diagramId");
        this.shapeIdQName = new QName(schemaNamespace, "shapeId");
        this.glossaryIdQName = new QName(schemaNamespace, "glossaryId");
        populateSignavioCaches(definitionsList);
    }

    private void populateSignavioCaches(List<TDefinitions> definitionsList) {
        for (TDefinitions definitions: definitionsList) {
            // Add DSs
            List<Object> elementList = this.extension.findExtensions(definitions.getExtensionElements(), LATEST.getNamespace(), "decisionService");
            for (Object element: elementList) {
                if (element instanceof TDecisionService) {
                    this.addElementMap((TDecisionService) element, definitions);
                }
            }
            // Populate MID iterators
            for (TDecision element: findDecisions(definitions)) {
                if (isMultiInstanceDecision(element)) {
                    MultiInstanceDecisionLogic midLogic = this.extension.multiInstanceDecisionLogic(element);
                    this.iterators.add((TInputData) midLogic.getIterator());
                }
            }
        }
    }

    public String getSchemaNamespace() {
        return this.schemaNamespace;
    }

    public String[] getSchemaPrefixes() {
        return this.schemaPrefixes;
    }

    private QName getDiagramIdQName() {
        return this.diagramIdQName;
    }

    private QName getShapeIdQName() {
        return this.shapeIdQName;
    }

    private QName getGlossaryIdQName() {
        return this.glossaryIdQName;
    }

    public String getDiagramId(TDMNElement element) {
        String diagramId = getAttribute(element, getDiagramIdQName());
        if (StringUtils.isBlank(diagramId)) {
            // BKMs and DSs don't have the diagramId attribute, so we need to get it from the model
            if (element instanceof TBusinessKnowledgeModel || element instanceof TDecisionService) {
                diagramId = getDiagramId(getModel((TNamedElement) element));
            }
        }
        return diagramId;
    }

    public String getDiagramId(TDefinitions model) {
        if (model == null) {
            throw new SemanticErrorException("Cannot extract diagramId from null model");
        }

        String namespace = model.getNamespace();
        int firstIndex = namespace.lastIndexOf("/");
        int lastIndex = namespace.lastIndexOf(".xml");
        if (firstIndex != -1 && lastIndex != -1 && firstIndex < lastIndex) {
            return namespace.substring(firstIndex + 1, lastIndex);
        } else {
            throw new SemanticErrorException("Cannot extract diagramId from namespace '%s'".formatted(namespace));
        }
    }

    public String getShapeId(TDMNElement element) {
        return getAttribute(element, getShapeIdQName());
    }

    public String getGlossaryId(TDMNElement element) {
        return getAttribute(element, getGlossaryIdQName());
    }

    public Graph<String> createDiagramIdGraph(TDefinitions model) {
        Map<String, List<TDRGElement>> groupedByDiagramId = groupElementsByDiagramId(model);

        // Add all diagramIds as nodes
        Graph<String> graph = new Graph<>();
        graph.addNodes(new ArrayList<>(groupedByDiagramId.keySet()));

        // Add edges between diagramIds
        for (TDRGElement parentElement: findDRGElements(model)) {
            String parentDiagramId = getDiagramId(parentElement);
            List<DRGElementReference<? extends TDRGElement>> directChildren;
            if (parentElement instanceof TBusinessKnowledgeModel bkm) {
                TDecisionService decisionService = this.extension.referencedService(bkm);
                directChildren = directDRGElements(decisionService);
            } else {
                directChildren = directDRGElements(parentElement);
            }
            for (DRGElementReference<? extends TDRGElement> reference : directChildren) {
                TDRGElement childElement = reference.getElement();
                if (childElement != null) {
                    String childDiagramId = getDiagramId(childElement);
                    if (!parentDiagramId.equals(childDiagramId)) {
                        graph.addEdge(parentDiagramId, childDiagramId);
                    }
                }
            }
        }
        return graph;
    }

    public Map<String, List<TDRGElement>> groupElementsByDiagramId(TDefinitions model) {
        // Group all DRGElements by diagramId
        Map<String, List<TDRGElement>> groupsByDiagramId = new LinkedHashMap<>();
        for (TDRGElement element : model.getDrgElement()) {
            String diagramId = getDiagramId(element);
            if (StringUtils.isBlank(diagramId)) {
                throw new SemanticErrorException("Missing diagramId attribute in element '%s' with id '%s' in model '%s'".formatted(element.getName(), element.getId(), model.getName()));
            }
            groupsByDiagramId.putIfAbsent(diagramId, new ArrayList<>());
            groupsByDiagramId.get(diagramId).add(element);
        }
        return groupsByDiagramId;
    }

    public <T extends TNamedElement> Map<String, List<T>> groupElementsByDisplayName(List<T> elements) {
        // Group all DRGElements by diagramId
        Map<String, List<T>> groupsByDiagramId = new LinkedHashMap<>();
        for (T element : elements) {
            String displayName = displayName(element);
            if (StringUtils.isBlank(displayName)) {
                throw new SemanticErrorException("Missing display name in element '%s' with id '%s'".formatted(element.getName(), element.getId()));
            }
            groupsByDiagramId.putIfAbsent(displayName, new ArrayList<>());
            groupsByDiagramId.get(displayName).add(element);
        }
        return groupsByDiagramId;
    }

    public SignavioExtension getExtension() {
        return this.extension;
    }

    public boolean isBKMLinkedToDecision(TNamedElement element) {
        return element instanceof TBusinessKnowledgeModel
                && getOutputDecision((TBusinessKnowledgeModel) element) != null;
    }

    public TDecision getOutputDecision(TBusinessKnowledgeModel element) {
        TDecisionService decisionService = getExtension().referencedService(element);
        return decisionService == null ? null : this.getOutputDecision(decisionService);
    }

    public boolean isMultiInstanceDecision(TDRGElement decision) {
        return this.extension.isMultiInstanceDecision(decision);
    }

    public boolean isIterator(TInputData inputData) {
        return this.iterators.contains(inputData);
    }

    @Override
    protected List<DRGElementReference<TInputData>> collectTransitiveInputDatas(DRGElementReference<? extends TDRGElement> parentReference) {
        TDRGElement parent = parentReference.getElement();
        ImportPath parentImportPath = parentReference.getImportPath();
        List<DRGElementReference<TInputData>> result = new ArrayList<>();
        result.addAll(directInputDatas(parent));
        // Add inputs used in iteration body / topLevelDecision
        if (isMultiInstanceDecision(parent)) {
            MultiInstanceDecisionLogic multiInstanceDecisionLogic = this.extension.multiInstanceDecisionLogic(parent);
            TDecision topLevelDecision = multiInstanceDecisionLogic.getTopLevelDecision();
            DRGElementReference<? extends TDRGElement> topLevelReference = makeDRGElementReference(topLevelDecision);

            List<DRGElementReference<TInputData>> inputDataList = collectTransitiveInputDatas(topLevelReference);
            inputDataList.removeIf(tInputDataDMNReference -> tInputDataDMNReference.getElement() == multiInstanceDecisionLogic.getIterator());
            result.addAll(inputDataList);
        }

        // Process direct children
        List<TDMNElementReference> childReferences = requiredDecisionReferences(parent);
        for (TDMNElementReference reference: childReferences) {
            TDecision child = findDecisionByRef(parent, reference.getHref());
            if (child != null) {
                ImportPath importPath = findAbsoluteImportPath(parent, reference, parentImportPath);
                DRGElementReference<TDecision> childReference = makeDRGElementReference(importPath, child);
                List<DRGElementReference<TInputData>> inputReferences = collectTransitiveInputDatas(childReference);
                result.addAll(inputReferences);
            } else {
                throw new SemanticErrorException("Cannot find Decision for '%s' in parent '%s'".formatted(reference.getHref(), parent.getName()));
            }
        }
        return result;
    }

    public void addItemDefinition(TDefinitions definitions, TItemDefinition itemDefinition) {
        if (itemDefinition != null) {
            // Add to model
            definitions.getItemDefinition().add(itemDefinition);
            // Update caches
            this.elementToDefinitions.put(itemDefinition, definitions);
        }
    }

    public void removeDRGElement(TDRGElement elementToRemove) {
        if (elementToRemove != null) {
            // Remove from model
            TDefinitions definitions = getModel(elementToRemove);
            definitions.getDrgElement().remove(elementToRemove);
            // Update cache initialized by the constructor
            this.elementToDefinitions.remove(elementToRemove);
            // Clear the others
            clearCaches();
        }
    }

    protected void clearCaches() {
        this.invocables = null;
        this.drgElementByName.clear();
        this.invocablesByName.clear();
        this.drgElementByRef.clear();
        this.decisionsByModel.clear();
        this.inputDatasByModel.clear();
        this.bkmsByModel.clear();
        this.dssByModel.clear();
    }

    public TDRGElement findDRGElementById(String id) {
        String key = makeKey(id);
        TDRGElement result = cache.get(key);
        if (result == null) {
            for (TDefinitions definitions : getAllDefinitions()) {
                List<TDRGElement> drgElements = findDRGElements(definitions);
                for (TDRGElement element: drgElements) {
                    if (sameId(element, id)) {
                        result = element;
                        cache.put(key, result);
                        break;
                    }
                }
            }
        }
        return result;
    }

    public TDRGElement findDRGElementByDiagramAndShapeIds(String diagramId, String shapeId) {
        String key = makeKey(diagramId, shapeId);
        TDRGElement result = cache.get(key);
        if (result == null) {
            for (TDefinitions definitions : getAllDefinitions()) {
                List<TDRGElement> drgElements = findDRGElements(definitions);
                for (TDRGElement element: drgElements) {
                    if (idEndsWith(element, shapeId) || (sameDiagramId(element, diagramId) && sameShapeId(element, shapeId))) {
                        result = element;
                        cache.put(key, result);
                        break;
                    }
                }
            }
        }
        return result;
    }

    public TDRGElement findDRGElementByLabel(String label, String diagramId, String shapeId) {
        String key = makeKey(label, diagramId, shapeId);
        TDRGElement result = cache.get(key);
        if (result == null) {
            for (TDefinitions definitions : getAllDefinitions()) {
                List<TDRGElement> drgElements = findDRGElements(definitions);
                List<TDRGElement> elements = drgElements.stream().filter(element -> sameLabel(element, label)).toList();
                if (elements.isEmpty()) {
                    result = null;
                } else if (elements.size() == 1) {
                    result = elements.get(0);
                } else {
                    List<TDRGElement> sameShapeIdElements = elements.stream().filter(e -> sameShapeId(e, shapeId)).toList();
                    if (sameShapeIdElements.size() == 1) {
                        result = sameShapeIdElements.get(0);
                    } else {
                        String diagramIds = sameShapeIdElements.stream().map(this::getDiagramId).collect(Collectors.joining(", "));
                        throw new SemanticErrorException("Multiple DRGElements for label '%s' with diagramId='%s' shapeId='%s'. The models with duplicates are '%s'".formatted(label, diagramId, shapeId, diagramIds));
                    }
                }
                if (result != null) {
                    cache.put(key, result);
                }
            }
        }
        return result;
    }

    public boolean idEndsWith(TNamedElement element, String id) {
        return id != null && element.getId().endsWith(id);
    }

    private boolean sameId(TNamedElement element, String id) {
        return id != null && id.equals(element.getId());
    }

    private boolean sameDiagramId(TDRGElement element, String id) {
        if (id == null) {
            return false;
        }
        Map<QName, String> otherAttributes = element.getOtherAttributes();
        QName diagramIdQName = getDiagramIdQName();
        String diagramId = otherAttributes.get(diagramIdQName);
        return id.equals(diagramId);
    }

    private boolean sameShapeId(TDRGElement element, String id) {
        if (id == null) {
            return false;
        }
        Map<QName, String> otherAttributes = element.getOtherAttributes();
        QName shapeIdQName = this.getShapeIdQName();
        String shapeId = otherAttributes.get(shapeIdQName);
        return id.equals(shapeId);
    }

    public boolean sameLabel(TNamedElement element, String label) {
        return label != null && label.equals(element.getLabel());
    }

    private String makeKey(String id) {
        return "%s::".formatted(id);
    }

    private String makeKey(String diagramId, String shapeId) {
        return "%s:%s:".formatted(diagramId, shapeId);
    }

    private String makeKey(String label, String diagramId, String shapeId) {
        return "%s:%s:%s".formatted(label, diagramId, shapeId);
    }
}
