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
package com.gs.dmn.transformation.basic;

import com.gs.dmn.*;
import com.gs.dmn.ast.*;
import com.gs.dmn.context.DMNContext;
import com.gs.dmn.context.environment.Environment;
import com.gs.dmn.context.environment.EnvironmentFactory;
import com.gs.dmn.dialect.DMNDialectDefinition;
import com.gs.dmn.el.analysis.semantics.type.AnyType;
import com.gs.dmn.el.analysis.semantics.type.NullType;
import com.gs.dmn.el.analysis.semantics.type.Parameter;
import com.gs.dmn.el.analysis.semantics.type.Type;
import com.gs.dmn.el.analysis.syntax.ast.expression.Expression;
import com.gs.dmn.el.synthesis.ELTranslator;
import com.gs.dmn.error.SemanticError;
import com.gs.dmn.error.SemanticErrorException;
import com.gs.dmn.feel.analysis.semantics.type.*;
import com.gs.dmn.feel.analysis.syntax.ConversionKind;
import com.gs.dmn.feel.analysis.syntax.ast.expression.function.Conversion;
import com.gs.dmn.feel.analysis.syntax.ast.expression.function.FormalParameter;
import com.gs.dmn.feel.analysis.syntax.ast.expression.function.FunctionDefinition;
import com.gs.dmn.feel.analysis.syntax.ast.library.LibraryRepository;
import com.gs.dmn.feel.lib.StringEscapeUtil;
import com.gs.dmn.feel.synthesis.FEELTranslator;
import com.gs.dmn.feel.synthesis.type.NativeTypeFactory;
import com.gs.dmn.runtime.*;
import com.gs.dmn.runtime.annotation.AnnotationSet;
import com.gs.dmn.runtime.annotation.DRGElementKind;
import com.gs.dmn.runtime.annotation.ExpressionKind;
import com.gs.dmn.runtime.annotation.HitPolicy;
import com.gs.dmn.runtime.cache.Cache;
import com.gs.dmn.runtime.cache.DefaultCache;
import com.gs.dmn.runtime.discovery.ModelElementRegistry;
import com.gs.dmn.runtime.external.DefaultExternalFunctionExecutor;
import com.gs.dmn.runtime.external.ExternalFunctionExecutor;
import com.gs.dmn.runtime.external.JavaExternalFunction;
import com.gs.dmn.runtime.external.JavaFunctionInfo;
import com.gs.dmn.runtime.listener.*;
import com.gs.dmn.runtime.listener.EventListener;
import com.gs.dmn.transformation.DMNToJavaTransformer;
import com.gs.dmn.transformation.InputParameters;
import com.gs.dmn.transformation.NameKind;
import com.gs.dmn.transformation.lazy.LazyEvaluationDetector;
import com.gs.dmn.transformation.lazy.LazyEvaluationOptimisation;
import com.gs.dmn.transformation.native_.JavaFactory;
import com.gs.dmn.transformation.native_.NativeFactory;
import com.gs.dmn.transformation.native_.statement.CompoundStatement;
import com.gs.dmn.transformation.native_.statement.Statement;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.stream.Collectors;

import static com.gs.dmn.el.analysis.semantics.type.AnyType.ANY;

public class BasicDMNToJavaTransformer implements BasicDMNToNativeTransformer<DMNContext> {
    protected static final Logger LOGGER = LoggerFactory.getLogger(BasicDMNToJavaTransformer.class);

    public static final String NATIVE_QUALIFIED_VARIABLE_NAME_SEPARATOR = "_";

    private final DMNDialectDefinition<?, ?, ?, ?, ?, ?> dialect;
    protected final DMNModelRepository dmnModelRepository;
    protected final EnvironmentFactory environmentFactory;
    protected final NativeTypeFactory nativeTypeFactory;
    protected final LibraryRepository libraryRepository;
    private final LazyEvaluationDetector lazyEvaluationDetector;

    private final InputParameters inputParameters;
    private final boolean onePackage;

    private final LazyEvaluationOptimisation lazyEvaluationOptimisation;
    private final Set<String> cachedElements;

    protected DMNEnvironmentFactory dmnEnvironmentFactory;
    protected NativeFactory nativeFactory;
    protected ELTranslator<DMNContext> feelTranslator;
    protected DMNExpressionToNativeTransformer expressionToNativeTransformer;
    protected final DRGElementFilter drgElementFilter;
    protected final JavaTypeMemoizer nativeTypeMemoizer;

    public BasicDMNToJavaTransformer(DMNDialectDefinition<?, ?, ?, ?, ?, ?> dialect, DMNModelRepository dmnModelRepository, LazyEvaluationDetector lazyEvaluationDetector, InputParameters inputParameters) {
        this.dialect = dialect;
        this.dmnModelRepository = dmnModelRepository;
        this.libraryRepository = dialect.createLibraryRepository(inputParameters);
        this.environmentFactory = dialect.createEnvironmentFactory();
        this.nativeTypeFactory = dialect.createNativeTypeFactory();
        this.lazyEvaluationDetector = lazyEvaluationDetector;

        // Configuration
        this.inputParameters = inputParameters;
        this.onePackage = this.inputParameters.isOnePackage() || dmnModelRepository.getAllDefinitions().size() == 1;

        // Derived data
        this.lazyEvaluationOptimisation = this.lazyEvaluationDetector.detect(this.dmnModelRepository);
        this.cachedElements = this.dmnModelRepository.computeCachedElements(this.inputParameters.isCaching(), this.inputParameters.getCachingThreshold());

        // Helpers
        setNativeFactory(this);
        setFEELTranslator(this);
        setDMNEnvironmentFactory(this);
        setExpressionToNativeTransformer(this);

        this.drgElementFilter = new DRGElementFilter();
        this.nativeTypeMemoizer = new JavaTypeMemoizer();
    }

    protected void setDMNEnvironmentFactory(BasicDMNToNativeTransformer<DMNContext> transformer) {
        this.dmnEnvironmentFactory = new StandardDMNEnvironmentFactory(transformer);
    }

    protected void setNativeFactory(BasicDMNToNativeTransformer<DMNContext> transformer) {
        this.nativeFactory = new JavaFactory(transformer);
    }

    protected void setExpressionToNativeTransformer(BasicDMNToNativeTransformer<DMNContext> transformer) {
        this.expressionToNativeTransformer = new DMNExpressionToNativeTransformer(transformer);
    }

    private void setFEELTranslator(BasicDMNToNativeTransformer<DMNContext> transformer) {
        this.feelTranslator = new FEELTranslator(transformer);
    }

    @Override
    public DMNDialectDefinition<?, ?, ?, ?, ?, ?> getDialect() {
        return this.dialect;
    }

    @Override
    public DMNModelRepository getDMNModelRepository() {
        return this.dmnModelRepository;
    }

    @Override
    public LibraryRepository getLibraryRepository() {
        return this.libraryRepository;
    }

    @Override
    public EnvironmentFactory getEnvironmentFactory() {
        return this.environmentFactory;
    }

    @Override
    public DMNEnvironmentFactory getDMNEnvironmentFactory() {
        return this.dmnEnvironmentFactory;
    }

    @Override
    public ELTranslator<DMNContext> getFEELTranslator() {
        return this.feelTranslator;
    }

    @Override
    public NativeTypeFactory getNativeTypeFactory() {
        return this.nativeTypeFactory;
    }

    @Override
    public NativeFactory getNativeFactory() {
        return this.nativeFactory;
    }

    @Override
    public DRGElementFilter getDrgElementFilter() {
        return this.drgElementFilter;
    }

    //
    // Configuration
    //
    @Override
    public boolean isOnePackage() {
        return this.onePackage;
    }

    @Override
    public boolean isStrongTyping() {
        return this.inputParameters.isStrongTyping();
    }

    //
    // TItemDefinition related functions
    //
    @Override
    public boolean isComplexType(TItemDefinition itemDefinition) {
        Type type = toFEELType(itemDefinition);
        return isComplexType(type);
    }

    @Override
    public String itemDefinitionNativeSimpleInterfaceName(TItemDefinition itemDefinition) {
        Type type = toFEELType(itemDefinition);
        // ItemDefinition can be a complex type with isCollection = true
        if (type instanceof ListType && ((ListType) type).getElementType() instanceof ItemDefinitionType) {
            type = ((ListType) type).getElementType();
        }
        if (type instanceof ItemDefinitionType) {
            return upperCaseFirst(((ItemDefinitionType) type).getName());
        } else {
            throw new IllegalArgumentException(String.format("Unexpected type '%s' for ItemDefinition '%s'", type, itemDefinition.getName()));
        }
    }

    @Override
    public String itemDefinitionNativeQualifiedInterfaceName(TItemDefinition itemDefinition) {
        Type type = toFEELType(itemDefinition);
        return toNativeType(type);
    }

    @Override
    public String itemDefinitionNativeSimpleInterfaceName(String className) {
        return className.substring(0, className.length() - "Impl".length());
    }

    @Override
    public String itemDefinitionNativeClassName(String interfaceName) {
        return interfaceName + "Impl";
    }

    @Override
    public String itemDefinitionSignature(TItemDefinition itemDefinition) {
        List<Pair<String, String>> parameters = new ArrayList<>();
        List<TItemDefinition> itemComponents = itemDefinition.getItemComponent();
        this.dmnModelRepository.sortNamedElements(itemComponents);
        for (TItemDefinition child : itemComponents) {
            parameters.add(new Pair<>(nativeVariableName(child), itemDefinitionNativeQualifiedInterfaceName(child)));
        }
        return parameters.stream().map(p -> this.nativeFactory.nullableParameter(p.getRight(), p.getLeft())).collect(Collectors.joining(", "));
    }

    @Override
    public List<String> itemDefinitionComplexComponents(TItemDefinition itemDefinition) {
        Type type = toFEELType(itemDefinition);
        Set<String> nameSet = new LinkedHashSet<>();
        addClassName(type, nameSet, false);
        return sortNames(nameSet);
    }

    @Override
    public String getter(TItemDefinition itemDefinition) {
        return getter(nativeVariableName(itemDefinition));
    }

    @Override
    public String setter(TItemDefinition itemDefinition, String args) {
        return setter(nativeVariableName(itemDefinition), args);
    }

    //
    // TInformationItem related functions
    //
    private Type informationItemType(TBusinessKnowledgeModel bkm, TInformationItem element) {
        TDefinitions model = this.dmnModelRepository.getModel(bkm);
        String typeRef = TypeReference.toName(element.getTypeRef());
        Type type = null;
        if (!StringUtils.isEmpty(typeRef)) {
            type = toFEELType(model, TypeReference.toTypeReference(model, typeRef));
        }
        return type;
    }

    @Override
    public String defaultConstructor(String className) {
        return this.nativeFactory.constructor(className, "", false);
    }

    @Override
    public String constructor(String className, String arguments) {
        return this.nativeFactory.constructor(className, arguments, false);
    }

    //
    // DRGElement related functions
    //
    @Override
    public boolean hasListType(TDRGElement element) {
        Type feelType = drgElementOutputFEELType(element);
        return feelType instanceof ListType;
    }

    @Override
    public String drgElementClassName(DRGElementReference<? extends TDRGElement> reference) {
        return drgElementClassName(reference.getElement());
    }

    @Override
    public String drgElementClassName(TDRGElement element) {
        return upperCaseFirst(element.getName());
    }

    @Override
    public String drgElementOutputType(DRGElementReference<? extends TDRGElement> reference) {
        return drgElementOutputType(reference.getElement());
    }

    @Override
    public String drgElementOutputType(TDRGElement element) {
        Type type = drgElementOutputFEELType(element);
        return toNativeType(type);
    }

    @Override
    public String drgElementOutputInterfaceName(TDRGElement element) {
        Type type = drgElementOutputFEELType(element);
        if (type instanceof ListType) {
            type = ((ListType) type).getElementType();
        }
        return toNativeType(type);
    }

    @Override
    public String drgElementOutputClassName(TDRGElement element) {
        Type type = drgElementOutputFEELType(element);
        if (type instanceof ListType) {
            type = ((ListType) type).getElementType();
        }
        String interfaceName = toNativeType(type);
        return type instanceof ItemDefinitionType ? itemDefinitionNativeClassName(interfaceName) : interfaceName;
    }

    @Override
    public Type drgElementOutputFEELType(TDRGElement element) {
        return this.dmnEnvironmentFactory.drgElementOutputFEELType(element);
    }

    @Override
    public Type drgElementOutputFEELType(TDRGElement element, DMNContext context) {
        return this.dmnEnvironmentFactory.drgElementOutputFEELType(element, context);
    }

    @Override
    public Type drgElementVariableFEELType(TDRGElement element) {
        return this.dmnEnvironmentFactory.drgElementVariableFEELType(element);
    }

    @Override
    public Type drgElementVariableFEELType(TDRGElement element, DMNContext context) {
        return this.dmnEnvironmentFactory.drgElementVariableFEELType(element, context);
    }

    @Override
    public List<Pair<String, String>> annotations(TDRGElement element, List<Pair<String, String>> annotations) {
        List<Pair<String, String>> annotationStatements = new ArrayList<>();
        DMNContext context = this.makeGlobalContext(element);
        for (Pair<String, String> pair : annotations) {
            if (pair == null) {
                continue;
            }
            String annotationText = pair.getRight();
            try {
                // Add rule annotation
                if (!StringUtils.isBlank(annotationText)) {
                    Statement statement = annotation(element, annotationText, context);
                    String code = statement.getText();
                    if (!StringUtils.isBlank(code)) {
                        annotationStatements.add(new Pair<>(pair.getLeft(), code));
                    }
                }
            } catch (Exception e) {
                handleAnnotationError(element, pair, annotationStatements, e);
            }
        }
        return annotationStatements;
    }

    protected void handleAnnotationError(TDRGElement element, Pair<String, String> pair, List<Pair<String, String>> annotationStatements, Exception e) {
        throw new SemanticErrorException(String.format("Cannot process annotation '%s' for element '%s'", pair.getRight(), element == null ? "" : element.getName()), e);
    }

    protected Statement annotation(TDRGElement element, String annotationText, DMNContext context) {
        return this.expressionToNativeTransformer.literalExpressionToNative(element, annotationText, context);
    }

    @Override
    public boolean canGenerateApplyMap(TDRGElement element) {
        if (element instanceof TDecision) {
            List<Parameter> parameters = drgElementTypeSignature(element);
            return parameters.stream().allMatch(p -> this.nativeFactory.isSerializable(p.getType()));
        } else if (element instanceof TInvocable) {
            List<Parameter> parameters = drgElementTypeSignature(element);
            return parameters.stream().allMatch(p -> this.nativeFactory.isSerializable(p.getType()));
        } else {
            throw new SemanticErrorException(String.format("No supported yet '%s'", element.getClass().getSimpleName()));
        }
    }

    @Override
    public String drgElementSignatureApplyMap(TDRGElement element) {
        return String.format("%s %s, %s %s", inputMapClassName(), inputVariableName(), executionContextClassName(), executionContextVariableName());
    }

    @Override
    public String drgElementArgumentListApplyMap(TDRGElement element) {
        DRGElementReference<? extends TDRGElement> reference = this.dmnModelRepository.makeDRGElementReference(element);
        return drgElementArgumentListApplyMap(reference);
    }

    protected String drgElementArgumentListApplyMap(DRGElementReference<? extends TDRGElement> reference) {
        TDRGElement element = reference.getElement();
        if (element instanceof TDecision) {
            List<Parameter> parameters = drgElementTypeSignature(reference);
            String arguments = parameters.stream().map(this::extractAndConvertInputMember).collect(Collectors.joining(", "));
            return augmentArgumentList(arguments);
        } else if (element instanceof TInvocable) {
            List<Parameter> parameters = drgElementTypeSignature(reference);
            String arguments = parameters.stream().map(this::extractAndConvertInputMember).collect(Collectors.joining(", "));
            return augmentArgumentList(arguments);
        } else {
            throw new SemanticErrorException(String.format("Not supported yet for '%s'", element.getClass().getSimpleName()));
        }
    }

    private String extractAndConvertInputMember(Parameter parameter) {
        String member = extractInputMember(applyMapKey(parameter));
        return String.format("%s", this.nativeFactory.convertArgumentFromString(member, parameter.getType()));
    }

    private String extractInputMember(String name) {
        return String.format("%s.%s", inputVariableName(), contextGetter(name));
    }

    @Override
    public String drgElementSignatureApplyPojo(TDRGElement element) {
        return String.format("%s %s, %s %s", drgElementInputPojoInterfaceName(), inputVariableName(), executionContextClassName(), executionContextVariableName());
    }

    @Override
    public String drgElementArgumentListApplyPojo(TDRGElement element) {
        DRGElementReference<? extends TDRGElement> reference = this.dmnModelRepository.makeDRGElementReference(element);
        return drgElementArgumentListApplyPojo(reference);
    }

    protected String drgElementArgumentListApplyPojo(DRGElementReference<? extends TDRGElement> reference) {
        TDRGElement element = reference.getElement();
        if (element instanceof TDecision) {
            List<Parameter> parameters = drgElementTypeSignature(reference);
            String arguments = parameters.stream().map(p -> extractInputPojoMember(element, nativeVariableName(p))).collect(Collectors.joining(", "));
            return augmentArgumentList(arguments);
        } else if (element instanceof TInvocable) {
            List<Parameter> parameters = drgElementTypeSignature(reference);
            String arguments = parameters.stream().map(p -> extractInputPojoMember(element, nativeVariableName(p))).collect(Collectors.joining(", "));
            return augmentArgumentList(arguments);
        } else {
            throw new SemanticErrorException(String.format("Not supported yet for '%s'", element.getClass().getSimpleName()));
        }
    }

    private String extractInputPojoMember(TDRGElement element, String memberName) {
        return String.format("((%s)%s).%s", drgElementInputPojoClassName(element), inputVariableName(), getter(memberName));
    }

    @Override
    public String drgElementInputPojoInterfaceName() {
        return qualifiedNativeName(ExecutableDRGElementInput.class);
    }

    @Override
    public String drgElementInputPojoClassName(TDRGElement element) {
        return drgElementClassName(element) + "Input_";
    }

    @Override
    public List<Pair<Parameter, NativeParameter>> drgElementArgumentListInputPojo(TDRGElement element) {
        DRGElementReference<? extends TDRGElement> reference = this.dmnModelRepository.makeDRGElementReference(element);
        return drgElementArgumentListInputPojo(reference);
    }

    protected List<Pair<Parameter, NativeParameter>> drgElementArgumentListInputPojo(DRGElementReference<? extends TDRGElement> reference) {
        List<Parameter> parameters = drgElementTypeSignature(reference);
        return parameters.stream().map(this::makePair).collect(Collectors.toList());
    }

    private Pair<Parameter, NativeParameter> makePair(Parameter p) {
        return new Pair<>(p, new NativeParameter(this.nativeFactory.nullableParameterType(toNativeType(p.getType())), nativeVariableName(p)));
    }

    @Override
    public String drgElementSignatureApplyContext(TDRGElement element) {
        return String.format("%s %s, %s %s", contextClassName(), inputVariableName(), executionContextClassName(), executionContextVariableName());
    }

    @Override
    public String drgElementArgumentListApplyContext(TDRGElement element) {
        String inputClassName = drgElementInputPojoClassName(element);
        return String.format("%s, %s", constructor(inputClassName, inputVariableName()), executionContextVariableName());
    }

    @Override
    public boolean shouldGenerateApplyString(TDRGElement element) {
        if (element instanceof TDecision) {
            List<Parameter> parameters = inputDataParametersClosure(this.dmnModelRepository.makeDRGElementReference((TDecision) element));
            return parameters.stream().anyMatch(p -> p.getType() != StringType.STRING) && parameters.stream().allMatch(p -> this.nativeFactory.isSerializable(p.getType()));
        } else if (element instanceof TInvocable) {
            return false;
        } else {
            throw new SemanticErrorException(String.format("No supported yet '%s'", element.getClass().getSimpleName()));
        }
    }

    @Override
    public String drgElementSignatureApplyString(TDRGElement element) {
        if (element instanceof TDecision) {
            List<Parameter> parameters = inputDataParametersClosure(this.dmnModelRepository.makeDRGElementReference((TDecision) element));
            String decisionSignature = parameters.stream().map(p -> this.nativeFactory.nullableParameter(toStringNativeType(p.getType()), nativeVariableName(p))).collect(Collectors.joining(", "));
            return augmentSignature(decisionSignature);
        } else {
            throw new SemanticErrorException(String.format("No supported yet '%s'", element.getClass().getSimpleName()));
        }
    }

    @Override
    public String drgElementArgumentListApplyString(TDRGElement element) {
        if (element instanceof TDecision) {
            List<Parameter> parameters = inputDataParametersClosure(this.dmnModelRepository.makeDRGElementReference((TDecision) element));
            String arguments = parameters.stream().map(p -> String.format("%s", this.nativeFactory.convertArgumentFromString(nativeVariableName(p), p.getType()))).collect(Collectors.joining(", "));
            return augmentArgumentList(arguments);
        } else {
            throw new SemanticErrorException(String.format("No supported yet '%s'", element.getClass().getSimpleName()));
        }
    }

    @Override
    public String drgElementSignature(TDRGElement element) {
        DRGElementReference<? extends TDRGElement> reference = this.dmnModelRepository.makeDRGElementReference(element);
        return drgElementSignature(reference);
    }

    @Override
    public String drgElementSignature(DRGElementReference<? extends TDRGElement> reference) {
        List<Parameter> parameters = drgElementTypeSignature(reference);
        String decisionSignature = parameters.stream().map(p -> this.nativeFactory.nullableParameter(toNativeType(p.getType()), nativeVariableName(p))).collect(Collectors.joining(", "));
        return augmentSignature(decisionSignature);
    }

    @Override
    public List<NativeParameter> drgElementSignatureParameters(TDRGElement element) {
        DRGElementReference<? extends TDRGElement> reference = this.dmnModelRepository.makeDRGElementReference(element);
        return drgElementSignatureParameters(reference);
    }

    @Override
    public List<NativeParameter> drgElementSignatureParameters(DRGElementReference<? extends TDRGElement> reference) {
        List<Parameter> parameters = drgElementTypeSignature(reference);
        List<NativeParameter> elementSignature = parameters.stream().map(p -> new NativeParameter(this.nativeFactory.nullableParameterType(toNativeType(p.getType())), nativeVariableName(p))).collect(Collectors.toList());
        return augmentSignatureParameters(elementSignature);
    }

    @Override
    public List<Parameter> drgElementTypeSignature(DRGElementReference<? extends TDRGElement> reference) {
        TDRGElement element = reference.getElement();
        if (element instanceof TBusinessKnowledgeModel) {
            return bkmParameters((DRGElementReference<TBusinessKnowledgeModel>) reference);
        } else if (element instanceof TDecisionService) {
            return dsParameters((DRGElementReference<TDecisionService>) reference);
        } else if (element instanceof TDecision) {
            return inputDataParametersClosure((DRGElementReference<TDecision>) reference);
        } else {
            throw new SemanticErrorException(String.format("Not supported yet '%s'", element.getClass().getSimpleName()));
        }
    }

    @Override
    public List<Parameter> drgElementTypeSignature(TDRGElement element) {
        DRGElementReference<? extends TDRGElement> reference = this.dmnModelRepository.makeDRGElementReference(element);
        return drgElementTypeSignature(reference);
    }

    @Override
    public List<String> drgElementComplexInputClassNames(TDRGElement element) {
        Set<String> nameSet = new LinkedHashSet<>();
        // Input
        List<Parameter> parameters = drgElementTypeSignature(element);
        for (Parameter parameter : parameters) {
            Type type = parameter.getType();
            addClassName(type, nameSet, true);
        }
        // Output
        Type type = drgElementOutputFEELType(element);
        addClassName(type, nameSet, true);
        return sortNames(nameSet);
    }

    private ArrayList<String> sortNames(Set<String> nameSet) {
        ArrayList<String> list = new ArrayList<>(nameSet);
        Collections.sort(list);
        return list;
    }

    private void addClassName(Type type, Set<String> result, boolean addClass) {
        while (type instanceof ListType) {
            type = ((ListType) type).getElementType();
        }
        if (type instanceof ItemDefinitionType itemType) {
            Set<ItemDefinitionType> types = new LinkedHashSet<>();
            collect(itemType, types);
            for (ItemDefinitionType node : types) {
                String packageName = nativeTypePackageName(node.getModelName());
                String moduleName = this.upperCaseFirst(node.getName());
                result.add(qualifiedNativeModuleName(packageName, moduleName));
                if (addClass) {
                    result.add(qualifiedNativeModuleName(packageName, itemDefinitionNativeClassName(moduleName)));
                }
            }
        }
    }

    private void collect(ItemDefinitionType itemType, Set<ItemDefinitionType> types) {
        types.add(itemType);
        for (String member : itemType.getMembers()) {
            Type memberType = itemType.getMemberType(member);
            while (memberType instanceof ListType) {
                memberType = ((ListType) memberType).getElementType();
            }
            if (memberType instanceof ItemDefinitionType && !types.contains(memberType)) {
                collect((ItemDefinitionType) memberType, types);
            }
        }
    }

    @Override
    public String drgElementArgumentList(TDRGElement element) {
        DRGElementReference<? extends TDRGElement> reference = this.dmnModelRepository.makeDRGElementReference(element);
        return drgElementArgumentList(reference);
    }

    @Override
    public String drgElementArgumentList(DRGElementReference<? extends TDRGElement> reference) {
        List<Parameter> parameters = drgElementTypeSignature(reference);
        String arguments = parameters.stream().map(p -> String.format("%s", nativeVariableName(p))).collect(Collectors.joining(", "));
        return augmentArgumentList(arguments);
    }

    @Override
    public String drgElementConvertedArgumentList(TDRGElement element) {
        DRGElementReference<? extends TDRGElement> reference = this.dmnModelRepository.makeDRGElementReference(element);
        return drgElementConvertedArgumentList(reference);
    }

    @Override
    public String drgElementConvertedArgumentList(DRGElementReference<? extends TDRGElement> reference) {
        List<Parameter> parameters = drgElementTypeSignature(reference);
        String arguments = parameters.stream().map(p -> {
            String paramName = nativeVariableName(p);
            return String.format("%s", convertExpression(paramName, p.getType()));
        }).collect(Collectors.joining(", "));
        return augmentArgumentList(arguments);
    }

    @Override
    public boolean hasComplexInputDatas(TDRGElement element) {
        return !this.drgElementComplexInputClassNames(element).isEmpty();
    }

    @Override
    public boolean hasDirectSubDecisions(TDRGElement element) {
        return !this.dmnModelRepository.directSubDecisions(element).isEmpty();
    }

    @Override
    public boolean hasDirectSubInvocables(TDRGElement element) {
        return !this.dmnModelRepository.directSubInvocables(element).isEmpty();
    }

    @Override
    public String drgElementConstructorSignature(TDRGElement element) {
        List<DRGElementReference<TDecision>> subDecisionReferences = this.dmnModelRepository.directSubDecisions(element);
        this.dmnModelRepository.sortNamedElementReferences(subDecisionReferences);
        return subDecisionReferences.stream().map(r -> this.nativeFactory.decisionConstructorParameter(r)).collect(Collectors.joining(", "));
    }

    @Override
    public String drgElementConstructorArguments(TDRGElement element) {
        List<DRGElementReference<TDecision>> subDecisionReferences = this.dmnModelRepository.directSubDecisions(element);
        this.dmnModelRepository.sortNamedElementReferences(subDecisionReferences);
        return subDecisionReferences.stream().map(this::nativeVariableName).collect(Collectors.joining(", "));
    }

    @Override
    public String drgElementConstructorNewArgumentList(TDRGElement element) {
        List<DRGElementReference<TDecision>> directSubDecisionReferences = this.dmnModelRepository.directSubDecisions(element);
        this.dmnModelRepository.sortNamedElementReferences(directSubDecisionReferences);
        return directSubDecisionReferences
                .stream()
                .map(r -> String.format("%s", defaultConstructor(qualifiedNativeName(r))))
                .collect(Collectors.joining(", "));
    }

    @Override
    public boolean isSingletonDecision() {
        return this.inputParameters.isSingletonDecision();
    }

    @Override
    public String singletonDecisionConstructor(String nativeClassName, TDecision decision) {
        List<DRGElementReference<TDecision>> directSubDecisionReferences = this.dmnModelRepository.directSubDecisions(decision);
        if (directSubDecisionReferences.isEmpty()) {
            return defaultConstructor(nativeClassName);
        } else {
            this.dmnModelRepository.sortNamedElementReferences(directSubDecisionReferences);
            String arguments = directSubDecisionReferences
                    .stream()
                    .map(r -> singletonDecisionInstance(qualifiedNativeName(r)))
                    .collect(Collectors.joining(", "));
            return constructor(nativeClassName, arguments);
        }
    }

    @Override
    public String singletonDecisionInstance(String decisionQName) {
        return String.format("%s.instance()", decisionQName);
    }

    //
    // NamedElement related functions
    //
    //
    // API methods
    //
    @Override
    public String registryKey(TDRGElement element) {
        return this.dmnModelRepository.qualifiedName(element);
    }

    @Override
    public String applyMapKey(Parameter parameter) {
        if (parameter instanceof FEELParameter feelParameter) {
            Object modelElement = feelParameter.getModelElement();
            if (modelElement instanceof DRGElementReference<?> reference) {
                modelElement = reference.getElement();
            }
            if (modelElement instanceof TNamedElement namedElement) {
                return applyMapKey(namedElement);
            }
            throw new SemanticErrorException(String.format("Cannot process apply map argument for element '%s'", modelElement == null ? "" : modelElement.getClass().getSimpleName()));
        } else if (parameter instanceof FormalParameter formalParameter) {
            return formalParameter.getName();
        } else {
            throw new SemanticErrorException("Not supported parameter type '%s'".formatted(parameter == null ? null : parameter.getClass().getSimpleName()));
        }
    }

    private String applyMapKey(TNamedElement element) {
        if (this.inputParameters.getApplyNameKind() == NameKind.SimpleName) {
            return elementName(element);
        } else if (this.inputParameters.getApplyNameKind() == NameKind.DisplayName) {
            return displayName(element);
        } else {
            return this.dmnModelRepository.qualifiedName(element);
        }
    }

    @Override
    public String itemDefinitionSerializationKey(TItemDefinition element) {
        String key;
        if (this.inputParameters.getApplyNameKind() == NameKind.SimpleName) {
            key = elementName(element);
        } else if (this.inputParameters.getApplyNameKind() == NameKind.DisplayName) {
            key = displayName(element);
        } else {
            key = elementName(element);
        }
        return escapeInString(key);
    }

    @Override
    public String outputClauseSerializationKey(TDRGElement element, TOutputClause output) {
        return this.dmnModelRepository.outputClauseName(element, output);
    }

    @Override
    public String applyContextKey(Parameter parameter) {
        if (parameter instanceof FEELParameter feelParameter) {
            Object modelElement = feelParameter.getModelElement();
            if (modelElement instanceof DRGElementReference<?> reference) {
                return applyContextKey(reference);
            } else if (modelElement instanceof TNamedElement namedElement) {
                return this.dmnModelRepository.qualifiedName(namedElement);
            }
            throw new SemanticErrorException("Cannot process apply context argument for element '%s'".formatted(modelElement == null ? "" : modelElement.getClass().getSimpleName()));
        } else if (parameter instanceof FormalParameter formalParameter) {
            return formalParameter.getName();
        } else {
            throw new SemanticErrorException("Not supported parameter type '%s'".formatted(parameter == null ? null : parameter.getClass().getSimpleName()));
        }
    }

    @Override
    public String applyContextKey(DRGElementReference<? extends TDRGElement> reference) {
        return this.dmnModelRepository.qualifiedName(reference);
    }

    @Override
    public String cacheKey(TDRGElement element) {
        return this.dmnModelRepository.cacheKey(element);
    }

    @Override
    public String listenerArgumentsKey(Parameter parameter) {
        return applyContextKey(parameter);
    }

    //
    // Model names
    //
    private String elementName(TNamedElement element) {
        return this.dmnModelRepository.name(element);
    }

    private String displayName(TNamedElement element) {
        if (this.inputParameters.getApplyNameKind() == NameKind.SimpleName) {
            return elementName(element);
        } else {
            return this.dmnModelRepository.displayName(element);
        }
    }

    //
    // Native names
    //
    @Override
    public String nativeVariableName(Parameter parameter) {
        if (parameter instanceof FEELParameter feelParameter) {
            Object obj = feelParameter.getModelElement();
            if (obj instanceof DRGElementReference<? extends TDRGElement>) {
                return nativeVariableName((DRGElementReference<? extends TDRGElement>) obj);
            } else {
                return nativeVariableName((TInformationItem) obj);
            }
        } else if (parameter instanceof FormalParameter formalParameter) {
            return nativeVariableName(formalParameter.getName());
        } else {
            throw new SemanticErrorException("Not supported parameter type '%s'".formatted(parameter == null ? null : parameter.getClass().getSimpleName()));
        }
    }

    @Override
    public String nativeVariableName(TNamedElement element) {
        String name = elementName(element);
        if (StringUtils.isBlank(name)) {
            throw new SemanticErrorException(String.format("Variable name cannot be null. Element id '%s'", element.getId()));
        }
        return nativeVariableName(name);
    }

    private String nativeVariableName(String name) {
        return lowerCaseFirst(name);
    }

    @Override
    public String nativeVariableName(DRGElementReference<? extends TDRGElement> reference) {
        String elementName = reference.getElementName();
        if (elementName == null) {
            throw new SemanticErrorException(String.format("Variable name cannot be null. Element id '%s'", reference.getElement().getId()));
        }

        // Qualify variable name to avoid clashes
        List<String> prefixParts = referencePrefixNameParts(reference);
        String nativePrefix = prefixParts.stream().map(this::nativePackageName).collect(Collectors.joining(NATIVE_QUALIFIED_VARIABLE_NAME_SEPARATOR));
        String nativeName = lowerCaseFirst(elementName);
        if (StringUtils.isBlank(nativePrefix)) {
            return nativeName;
        } else {
            return String.format("%s%s%s", nativePrefix, NATIVE_QUALIFIED_VARIABLE_NAME_SEPARATOR, nativeName);
        }
    }

    private List<String> referencePrefixNameParts(DRGElementReference<? extends TDRGElement> reference) {
        if (isOnePackage()) {
            return Collections.emptyList();
        } else {
            String modelName = reference.getModelName();
            if (ImportPath.isEmpty(reference.getImportPath())) {
                modelName = "";
            }
            return Collections.singletonList(modelName);
        }
    }

    @Override
    public String qualifiedNativeName(TDRGElement element) {
        TDefinitions definitions = this.dmnModelRepository.getModel(element);
        String pkg = this.nativeModelPackageName(definitions.getName());
        String name = drgElementClassName(element);
        return qualifiedNativeName(pkg, name);
    }

    @Override
    public String qualifiedNativeName(DRGElementReference<? extends TDRGElement> reference) {
        return qualifiedNativeName(reference.getElement());
    }

    @Override
    public String qualifiedNativeName(String pkg, String clsName) {
        if (StringUtils.isBlank(pkg)) {
            return clsName;
        } else {
            return String.format("%s.%s", pkg, clsName);
        }
    }

    @Override
    public String qualifiedNativeName(Class<?> cls) {
        return cls.getName();
    }

    @Override
    public String qualifiedNativeModuleName(TDRGElement element) {
        throw new SemanticErrorException("Not supported yet");
    }

    @Override
    public String qualifiedNativeModuleName(DRGElementReference<? extends TDRGElement> reference) {
        throw new SemanticErrorException("Not supported yet");
    }

    @Override
    public String qualifiedNativeModuleName(String pkg, String moduleName) {
        throw new SemanticErrorException("Not supported yet");
    }

    @Override
    public String lambdaApplySignature() {
        return "Object... " + lambdaArgsVariableName();
    }

    @Override
    public String lambdaArgsVariableName() {
        return "args_";
    }

    //
    // Comment related functions
    //
    @Override
    public String startElementCommentText(TDRGElement element) {
        if (element instanceof TDecision) {
            return String.format("Start decision '%s'", element.getName());
        } else if (element instanceof TBusinessKnowledgeModel) {
            return String.format("Start BKM '%s'", element.getName());
        } else if (element instanceof TDecisionService) {
            return String.format("Start DS '%s'", element.getName());
        } else {
            throw new SemanticErrorException(String.format("No supported yet '%s'", element.getClass().getSimpleName()));
        }
    }

    @Override
    public String endElementCommentText(TDRGElement element) {
        if (element instanceof TDecision) {
            return String.format("End decision '%s'", element.getName());
        } else if (element instanceof TBusinessKnowledgeModel) {
            return String.format("End BKM '%s'", element.getName());
        } else if (element instanceof TDecisionService) {
            return String.format("End DS '%s'", element.getName());
        } else {
            throw new SemanticErrorException(String.format("No supported yet '%s'", element.getClass().getSimpleName()));
        }
    }

    @Override
    public String evaluateElementCommentText(TDRGElement element) {
        if (element instanceof TDecision) {
            return String.format("Evaluate decision '%s'", element.getName());
        } else if (element instanceof TBusinessKnowledgeModel) {
            return String.format("Evaluate BKM '%s'", element.getName());
        } else if (element instanceof TDecisionService) {
            return String.format("Evaluate DS '%s'", element.getName());
        } else {
            throw new SemanticErrorException(String.format("No supported yet '%s'", element.getClass().getSimpleName()));
        }
    }

    @Override
    public TypeReference drgElementOutputTypeRef(TDRGElement element) {
        TDefinitions model = this.dmnModelRepository.getModel(element);
        TypeReference typeRef = this.dmnModelRepository.outputTypeRef(model, element);
        if (this.dmnModelRepository.isNull(typeRef)) {
            throw new SemanticErrorException(String.format("Cannot infer return type for BKM '%s'", element.getName()));
        }
        return typeRef;
    }

    //
    // InputData related functions
    //
    @Override
    public Type toFEELType(TInputData inputData) {
        return this.dmnEnvironmentFactory.toFEELType(inputData);
    }

    private String inputDataNativeType(TInputData inputData) {
        Type type = toFEELType(inputData);
        return toNativeType(type);
    }

    //
    // Invocable  related functions
    //
    @Override
    public String singletonInvocableInstance(TInvocable invocable) {
        return qualifiedNativeName(qualifiedNativeName(invocable), "instance()");
    }

    @Override
    public List<Parameter> invocableFormalParameters(TDRGElement invocable) {
        if (invocable instanceof TBusinessKnowledgeModel) {
            return bkmFormalParameters((TBusinessKnowledgeModel) invocable);
        } else if (invocable instanceof TDecisionService) {
            return dsFormalParameters((TDecisionService) invocable);
        } else {
            throw new SemanticErrorException(String.format("Illegal invocable '%s'", invocable.getClass().getSimpleName()));
        }
    }

    @Override
    public List<String> invocableFormalParameterNames(TDRGElement invocable) {
        List<Parameter> formalParameters = invocableFormalParameters(invocable);
        return formalParameters.stream().map(Parameter::getName).collect(Collectors.toList());
    }

    //
    // BKM related functions
    //
    protected List<Parameter> bkmFormalParameters(TBusinessKnowledgeModel bkm) {
        // Check variable.typeRef
        TDefinitions model = this.dmnModelRepository.getModel(bkm);
        TypeReference typeRef = this.dmnModelRepository.variableTypeRef(model, bkm);
        Type declaredType = this.dmnModelRepository.isNullOrAny(typeRef) ? null : toFEELType(model, typeRef);
        if (declaredType instanceof DMNFunctionType functionType) {
            return functionType.getParameters();
        } else if (Type.isNullOrAny(declaredType)) {
            // Infer from expression
            List<Parameter> parameters = new ArrayList<>();
            for (TInformationItem parameter : bkm.getEncapsulatedLogic().getFormalParameter()) {
                Type parameterType = informationItemType(bkm, parameter);
                parameters.add(new FormalParameter(parameter.getName(), parameterType));
            }
            return parameters;
        } else {
            throw new SemanticErrorException(String.format("Expected DMN function type, found '%s' for '%s'", declaredType, bkm.getName()));
        }
    }

    protected List<Parameter> bkmParameters(DRGElementReference<TBusinessKnowledgeModel> reference) {
        List<Parameter> parameters = new ArrayList<>();
        TBusinessKnowledgeModel bkm = reference.getElement();
        TFunctionDefinition encapsulatedLogic = bkm.getEncapsulatedLogic();
        List<TInformationItem> formalParameters = encapsulatedLogic.getFormalParameter();
        for (TInformationItem parameter : formalParameters) {
            Type parameterType = informationItemType(bkm, parameter);
            parameters.add(new FEELParameter(parameter, parameterType));
        }
        return sortParameters(parameters, bkmFormalParameters(bkm));
    }

    //
    // Decision Service related functions
    //
    protected List<Parameter> dsFormalParameters(TDecisionService service) {
        // Check variable.typeRef
        TDefinitions model = this.dmnModelRepository.getModel(service);
        TypeReference typeRef = this.dmnModelRepository.variableTypeRef(model, service);
        Type declaredType = this.dmnModelRepository.isNullOrAny(typeRef) ? null : toFEELType(model, typeRef);
        if (declaredType instanceof DMNFunctionType functionType) {
            return functionType.getParameters();
        } else if (Type.isNullOrAny(declaredType)) {
            // Infer from inputs
            List<Parameter> parameters = new ArrayList<>();
            List<DRGElementReference<? extends TDRGElement>> inputRefs = this.dmnModelRepository.dsInputs(service);
            for (DRGElementReference<? extends TDRGElement> inputRef : inputRefs) {
                TDRGElement input = inputRef.getElement();
                String qName = this.dmnModelRepository.dsChildQName(inputRef);
                if (input instanceof TInputData) {
                    // TInputData
                    parameters.add(new FormalParameter(qName, toFEELType((TInputData) input)));
                } else {
                    // TDecision
                    parameters.add(new FormalParameter(qName, drgElementOutputFEELType(input)));
                }
            }
            return parameters;
        } else {
             throw new SemanticErrorException(String.format("Expected DMN function type, found '%s' for '%s'", declaredType, service.getName()));
        }
    }

    private List<Parameter> dsParameters(DRGElementReference<TDecisionService> reference) {
        TDecisionService service = reference.getElement();
        List<Parameter> parameters = new ArrayList<>();
        List<DRGElementReference<? extends TDRGElement>> inputRefs = this.dmnModelRepository.dsInputs(service);
        for (DRGElementReference<? extends TDRGElement> inputRef : inputRefs) {
            TDRGElement input = inputRef.getElement();
            ImportPath importPath = this.dmnModelRepository.findRelativeImportPath(service, input);
            DRGElementReference<? extends TDRGElement> drgElementReference = this.dmnModelRepository.makeDRGElementReference(importPath, input);
            Type parameterType = drgElementOutputFEELType(input);
            parameters.add(new FEELParameter(drgElementReference, parameterType));
        }
        return sortParameters(parameters, dsFormalParameters(service));
    }

    private List<Parameter> sortParameters(List<Parameter> parameters, List<Parameter> formalParameters) {
        return parameters.stream()
                .sorted(Comparator.comparingInt(p -> formalParameters.indexOf(new FormalParameter(p.getName(), p.getType()))))
                .collect(Collectors.toList());
    }

    //
    // Decision related functions
    //
    @Override
    public String convertExpression(String nativeExpression, Type expectedType) {
        if (isComplexType(expectedType)) {
            return this.nativeFactory.convertExpression(nativeExpression, new Conversion(ConversionKind.TO_ITEM_DEFINITION, expectedType));
        } else if (isListOfComplexType(expectedType)) {
            return this.nativeFactory.convertExpression(nativeExpression, new Conversion(ConversionKind.TO_LIST_OF_ITEM_DEFINITION, expectedType));
        } else {
            return nativeExpression;
        }
    }

    @Override
    public String convertExpression(String nativeExpression, Type expectedType, String expectedNativeType) {
        if (isComplexType(expectedType)) {
            return this.nativeFactory.convertExpression(nativeExpression, new Conversion(ConversionKind.TO_ITEM_DEFINITION, expectedType));
        } else if (isListOfComplexType(expectedType)) {
            nativeExpression = "((java.util.List)%s)".formatted(nativeExpression);
            String convertExpression = this.nativeFactory.convertExpression(nativeExpression, new Conversion(ConversionKind.TO_LIST_OF_ITEM_DEFINITION, expectedType));
            return "(%s)%s".formatted(expectedNativeType, convertExpression);
        } else {
            return "(%s)%s".formatted(expectedNativeType, nativeExpression);
        }
    }

    @Override
    public String convertMethodName(TItemDefinition itemDefinition) {
        return this.nativeFactory.convertMethodName(itemDefinition);
    }

    @Override
    public String augmentSignature(String signature) {
        String contextParameter = this.nativeFactory.parameter(executionContextClassName(), executionContextVariableName());
        if (StringUtils.isBlank(signature)) {
            return String.format("%s", contextParameter);
        } else {
            return String.format("%s, %s", signature, contextParameter);
        }
    }

    @Override
    public List<NativeParameter> augmentSignatureParameters(List<NativeParameter> signature) {
        List<NativeParameter> result = new ArrayList<>(signature);
        result.add(new NativeParameter(executionContextClassName(), executionContextVariableName()));
        return result;
    }

    @Override
    public String augmentArgumentList(String arguments) {
        String contextVar = executionContextVariableName();
        if (StringUtils.isBlank(arguments)) {
            return String.format("%s", contextVar);
        } else {
            return String.format("%s, %s", arguments, contextVar);
        }
    }

    @Override
    public List<String> extractExtraParametersFromExecutionContext() {
        List<Pair<Pair<String, String>, String>> result = new ArrayList<>();
        result.add(new Pair<>(new Pair<>(annotationSetClassName(), annotationSetVariableName()), "annotations"));
        result.add(new Pair<>(new Pair<>(eventListenerClassName(), eventListenerVariableName()), "eventListener"));
        result.add(new Pair<>(new Pair<>(externalExecutorClassName(), externalExecutorVariableName()), "externalFunctionExecutor"));
        result.add(new Pair<>(new Pair<>(cacheInterfaceName(), cacheVariableName()), "cache"));

        return result.stream().map(this::extractParameter).collect(Collectors.toList());
    }

    protected String extractParameter(Pair<Pair<String, String>, String> param) {
        String type = param.getLeft().getLeft();
        String varName = param.getLeft().getRight();
        String propertyName = param.getRight();
        return String.format("%s %s = %s != null ? %s.%s : null;",
                type, varName, executionContextVariableName(), executionContextVariableName(), getter(propertyName));
    }

    @Override
    public List<Parameter> inputDataParametersClosure(DRGElementReference<TDecision> reference) {
        List<DRGElementReference<TInputData>> allInputDataReferences = inputDataClosure(reference);

        List<Parameter> parameters = new ArrayList<>();
        for (DRGElementReference<TInputData> inputDataReference : allInputDataReferences) {
            TInputData element = inputDataReference.getElement();
            Type parameterType = toFEELType(element);
            parameters.add(new FEELParameter(inputDataReference, parameterType));
        }
        return parameters;
    }

    @Override
    public List<DRGElementReference<TInputData>> inputDataClosure(DRGElementReference<TDecision> reference) {
        List<DRGElementReference<TInputData>> allInputDataReferences = this.dmnModelRepository.inputDataClosure(reference, this.drgElementFilter);
        this.dmnModelRepository.sortNamedElementReferences(allInputDataReferences);
        return allInputDataReferences;
    }

    @Override
    public String parameterNativeType(TDefinitions model, TInformationItem element) {
        return parameterType(model, element);
    }

    @Override
    public String parameterNativeType(TDRGElement element) {
        String parameterNativeType;
        if (element instanceof TInputData) {
            parameterNativeType = inputDataNativeType((TInputData) element);
        } else if (element instanceof TDecision) {
            parameterNativeType = drgElementOutputType(element);
        } else {
            throw new UnsupportedOperationException(String.format("'%s' is not supported", element.getClass().getSimpleName()));
        }
        return parameterNativeType;
    }

    @Override
    public String extractParameterFromArgs(NativeParameter parameter, int index) {
        String type = parameter.getType();
        String name = parameter.getName();
        return String.format("%s %s = %s < %s.length ? (%s) %s[%s] : null;",
                type, name, index, lambdaArgsVariableName(), type, lambdaArgsVariableName(), index);
    }

    private String parameterType(TDefinitions model, TInformationItem element) {
        TypeReference typeRef = this.dmnModelRepository.variableTypeRef(model, element);
        if (this.dmnModelRepository.isNull(typeRef)) {
            throw new IllegalArgumentException(String.format("Cannot resolve typeRef for element '%s'", element.getName()));
        }
        Type type = toFEELType(model, typeRef);
        return toNativeType(type);
    }

    @Override
    public boolean isLazyEvaluated(DRGElementReference<? extends TDRGElement> reference, TDRGElement parent) {
        return this.isLazyEvaluated(reference.getElement(), parent);
    }

    @Override
    public boolean isLazyEvaluated(TDRGElement child, TDRGElement parent) {
        return this.isLazyEvaluated(this.dmnModelRepository.lazyEvaluationKey(child), parent);
    }

    @Override
    public boolean isLazyEvaluated(String lazyEvaluationKey, TDRGElement parent) {
        return this.lazyEvaluationOptimisation.isLazyEvaluated(lazyEvaluationKey) && this.dmnModelRepository.isDecisionTableExpression(parent);
    }

    @Override
    public String lazyEvaluationType(TDRGElement input, String inputNativeType, TDRGElement parent) {
        return isLazyEvaluated(input, parent) ? String.format("%s<%s>", lazyEvalClassName(), inputNativeType) : inputNativeType;
    }

    @Override
    public String lazyEvaluation(String lazyEvaluationKey, String nativeVariableName, TDRGElement parent) {
        return isLazyEvaluated(lazyEvaluationKey, parent) ? String.format("%s.getOrCompute()", nativeVariableName) : nativeVariableName;
    }

    @Override
    public String pairClassName() {
        return qualifiedNativeName(Pair.class);
    }

    @Override
    public String pairComparatorClassName() {
        return qualifiedNativeName(PairComparator.class);
    }

    @Override
    public String argumentsClassName() {
        return qualifiedNativeName(Arguments.class);
    }

    @Override
    public String argumentsVariableName(TDRGElement element) {
        return String.format("%sArguments_", nativeVariableName(element));
    }

    @Override
    public String dmnTypeClassName() {
        return qualifiedNativeName(DMNType.class);
    }

    @Override
    public String dmnRuntimeExceptionClassName() {
        return qualifiedNativeName(DMNRuntimeException.class);
    }

    @Override
    public String lazyEvalClassName() {
        return qualifiedNativeName(LazyEval.class);
    }

    @Override
    public String contextClassName() {
        return qualifiedNativeName(Context.class);
    }

    @Override
    public String inputVariableName() {
        return "input_";
    }

    @Override
    public String rangeClassName() {
        return qualifiedNativeName(Range.class);
    }

    @Override
    public String registryClassName() {
        return qualifiedNativeName(ModelElementRegistry.class);
    }

    @Override
    public String executableDRGElementClassName() {
        return qualifiedNativeName(ExecutableDRGElement.class);
    }

    protected String inputMapClassName() {
        return qualifiedNativeName(Map.class) + "<String, String>";
    }

    @Override
    public String executionContextClassName() {
        return qualifiedNativeName(ExecutionContext.class);
    }

    @Override
    public String executionContextVariableName() {
        return "context_";
    }

    @Override
    public String executionContextBuilderClassName() {
        return qualifiedNativeName(ExecutionContextBuilder.class);
    }

    @Override
    public String annotationSetClassName() {
        return qualifiedNativeName(AnnotationSet.class);
    }

    @Override
    public String annotationSetVariableName() {
        return "annotationSet_";
    }

    @Override
    public String eventListenerClassName() {
        return qualifiedNativeName(EventListener.class);
    }

    @Override
    public String eventListenerVariableName() {
        return "eventListener_";
    }

    @Override
    public String defaultEventListenerClassName() {
        return qualifiedNativeName(NopEventListener.class);
    }

    @Override
    public String loggingEventListenerClassName() {
        return qualifiedNativeName(LoggingEventListener.class);
    }

    @Override
    public String treeTraceEventListenerClassName() {
        return qualifiedNativeName(TreeTraceEventListener.class);
    }

    @Override
    public String externalExecutorClassName() {
        return qualifiedNativeName(ExternalFunctionExecutor.class);
    }

    @Override
    public String externalExecutorVariableName() {
        return "externalExecutor_";
    }

    @Override
    public String defaultExternalExecutorClassName() {
        return qualifiedNativeName(DefaultExternalFunctionExecutor.class);
    }

    @Override
    public String cacheInterfaceName() {
        return qualifiedNativeName(Cache.class);
    }

    @Override
    public String cacheVariableName() {
        return "cache_";
    }

    @Override
    public String defaultCacheClassName() {
        return qualifiedNativeName(DefaultCache.class);
    }

    @Override
    public boolean isCaching() {
        return this.inputParameters.isCaching();
    }

    @Override
    public boolean isCached(String cacheKey) {
        if (!this.inputParameters.isCaching()) {
            return false;
        }
        return this.cachedElements.contains(cacheKey);
    }

    @Override
    public boolean isParallelStream() {
        return this.inputParameters.isParallelStream();
    }

    @Override
    public String getStream() {
        return this.isParallelStream() ? "parallelStream()" : "stream()";
    }

    @Override
    public String drgElementAnnotationClassName() {
        return qualifiedNativeName(com.gs.dmn.runtime.annotation.DRGElement.class);
    }

    @Override
    public String elementKindAnnotationClassName() {
        return qualifiedNativeName(DRGElementKind.class);
    }

    @Override
    public String expressionKindAnnotationClassName() {
        return qualifiedNativeName(ExpressionKind.class);
    }

    @Override
    public String drgElementMetadataClassName() {
        return qualifiedNativeName(com.gs.dmn.runtime.listener.DRGElement.class);
    }

    @Override
    public String drgElementMetadataFieldName() {
        return "DRG_ELEMENT_METADATA";
    }

    @Override
    public String drgRuleMetadataClassName() {
        return qualifiedNativeName(com.gs.dmn.runtime.listener.Rule.class);
    }

    @Override
    public String drgRuleMetadataFieldName() {
        return "drgRuleMetadata";
    }

    @Override
    public String assertClassName() {
        return qualifiedNativeName(Assert.class);
    }

    @Override
    public String javaExternalFunctionClassName() {
        return qualifiedNativeName(JavaExternalFunction.class);
    }

    @Override
    public String lambdaExpressionClassName() {
        return qualifiedNativeName(LambdaExpression.class);
    }

    @Override
    public String javaFunctionInfoClassName() {
        return qualifiedNativeName(JavaFunctionInfo.class);
    }

    //
    // Decision Table related functions
    //
    @Override
    public String expressionDefaultValue(TDRGElement element) {
        return this.expressionToNativeTransformer.expressionDefaultValue(element);
    }

    @Override
    public String condition(TDRGElement element, TDecisionRule rule, int ruleIndex) {
        return this.expressionToNativeTransformer.condition(element, rule, ruleIndex);
    }

    @Override
    public String outputEntryToNative(TDRGElement element, TLiteralExpression outputEntryExpression, int outputIndex) {
        return this.expressionToNativeTransformer.outputEntryToNative(element, outputEntryExpression, outputIndex);
    }

    @Override
    public String outputClauseClassName(TDRGElement element, TOutputClause outputClause, int index) {
        return this.expressionToNativeTransformer.outputClauseClassName(element, outputClause, index);
    }

    @Override
    public String outputClauseVariableName(TDRGElement element, TOutputClause outputClause) {
        return this.expressionToNativeTransformer.outputClauseVariableName(element, outputClause);
    }

    @Override
    public String outputClausePriorityVariableName(TDRGElement element, TOutputClause outputClause) {
        return this.expressionToNativeTransformer.outputClausePriorityVariableName(element, outputClause);
    }

    @Override
    public String outputClauseGetter(TDRGElement element, TOutputClause output) {
        return this.expressionToNativeTransformer.outputClauseGetter(element, output);
    }

    @Override
    public String drgElementOutputGetter(TDRGElement element, TOutputClause output) {
        return this.expressionToNativeTransformer.drgElementOutputGetter(element, output);
    }

    @Override
    public String outputClauseSetter(TDRGElement element, TOutputClause output, String args) {
        return this.expressionToNativeTransformer.outputClauseSetter(element, output, args);
    }

    @Override
    public String drgElementOutputSetter(TDRGElement element, TOutputClause output, String args) {
        return this.expressionToNativeTransformer.drgElementOutputSetter(element, output, args);
    }

    @Override
    public Integer outputClausePriority(TDRGElement element, TLiteralExpression literalExpression, int outputIndex) {
        return this.expressionToNativeTransformer.outputClausePriority(element, literalExpression, outputIndex);
    }

    @Override
    public String outputClausePriorityGetter(TDRGElement element, TOutputClause output) {
        return this.expressionToNativeTransformer.outputClausePriorityGetter(element, output);
    }

    @Override
    public String outputClausePrioritySetter(TDRGElement element, TOutputClause output, String args) {
        return this.expressionToNativeTransformer.prioritySetter(element, output, args);
    }

    @Override
    public HitPolicy hitPolicy(TDRGElement element) {
        return this.expressionToNativeTransformer.hitPolicy(element);
    }

    @Override
    public String aggregation(TDecisionTable decisionTable) {
        return this.expressionToNativeTransformer.aggregation(decisionTable);
    }

    @Override
    public String aggregator(TDRGElement element, TDecisionTable decisionTable, TOutputClause outputClause, String ruleOutputListVariable) {
        return this.expressionToNativeTransformer.aggregator(element, decisionTable, outputClause, ruleOutputListVariable);
    }

    @Override
    public List<Pair<String, String>> annotations(TDRGElement element, TDecisionTable decisionTable, TDecisionRule rule) {
        return this.expressionToNativeTransformer.annotations(element, decisionTable, rule);
    }

    @Override
    public String annotationEscapedText(TDecisionRule rule) {
        return this.expressionToNativeTransformer.annotationEscapedText(rule);
    }

    @Override
    public String escapeInString(String text) {
        return StringEscapeUtil.escapeInString(text);
    }

    //
    // Rule related functions
    //
    @Override
    public String ruleOutputClassName(TDRGElement element) {
        return this.expressionToNativeTransformer.ruleOutputClassName(element);
    }

    @Override
    public String qualifiedRuleOutputClassName(TDRGElement element) {
        return this.expressionToNativeTransformer.qualifiedRuleOutputClassName(element);
    }

    @Override
    public String ruleId(List<TDecisionRule> rules, TDecisionRule rule) {
        return this.expressionToNativeTransformer.ruleId(rules, rule);
    }

    @Override
    public String abstractRuleOutputClassName() {
        return this.expressionToNativeTransformer.abstractRuleOutputClassName();
    }

    @Override
    public String ruleOutputListClassName() {
        return this.expressionToNativeTransformer.ruleOutputListClassName();
    }

    @Override
    public String ruleSignature(TDecision decision) {
        return this.expressionToNativeTransformer.ruleSignature(decision);
    }

    @Override
    public String ruleArgumentList(TDecision decision) {
        return this.expressionToNativeTransformer.ruleArgumentList(decision);
    }

    @Override
    public String ruleSignature(TBusinessKnowledgeModel bkm) {
        return this.expressionToNativeTransformer.ruleSignature(bkm);
    }

    @Override
    public String ruleArgumentList(TBusinessKnowledgeModel bkm) {
        return this.expressionToNativeTransformer.ruleArgumentList(bkm);
    }

    @Override
    public String hitPolicyAnnotationClassName() {
        return this.expressionToNativeTransformer.hitPolicyAnnotationClassName();
    }

    @Override
    public String ruleAnnotationClassName() {
        return this.expressionToNativeTransformer.ruleAnnotationClassName();
    }

    //
    // Expression related functions
    //
    @Override
    public Type expressionType(TDRGElement element, TExpression expression, DMNContext context) {
        return this.dmnEnvironmentFactory.expressionType(element, expression, context);
    }

    @Override
    public Type convertType(Type type, boolean convertToContext) {
        return this.dmnEnvironmentFactory.convertType(type, convertToContext);
    }

    @Override
    public Statement serviceToNative(TDecisionService element) {
        List<DRGElementReference<TDecision>> outputDecisions = this.dmnModelRepository.directSubDecisions(element);
        int size = outputDecisions.size();
        if (size == 0) {
            return this.nativeFactory.makeExpressionStatement(this.nativeFactory.nullLiteral(), NullType.NULL);
        } else if (size == 1) {
            TDecision decision = outputDecisions.get(0).getElement();
            String text = lazyEvaluation(this.dmnModelRepository.lazyEvaluationKey(decision), nativeVariableName(decision), element);
            Statement statement = this.nativeFactory.makeExpressionStatement(text, drgElementOutputFEELType(decision));

            // Implicit conversions
            Type expectedType = drgElementOutputFEELType(element);
            statement = this.expressionToNativeTransformer.convertExpression(statement, expectedType);

            return statement;
        } else {
            // Make statements
            CompoundStatement statement = new CompoundStatement();
            // Create an empty context
            String outputVar = "output_";
            String init = this.nativeFactory.makeVariableAssignment(contextClassName(), outputVar, defaultConstructor(contextClassName()));
            statement.add(this.nativeFactory.makeExpressionStatement(init, null));
            // Add members
            for (DRGElementReference<TDecision> ref : outputDecisions) {
                TDecision od = ref.getElement();
                String nativeVariableName = nativeVariableName(ref);
                String text = lazyEvaluation(this.dmnModelRepository.lazyEvaluationKey(od), nativeVariableName, element);
                String memberName = this.dmnModelRepository.dsChildQName(ref);
                String add = this.nativeFactory.makeContextMemberAssignment(outputVar, memberName, text);
                statement.add(this.nativeFactory.makeExpressionStatement(add, null));
            }
            // Return output
            String return_ = this.nativeFactory.makeReturn(outputVar);
            statement.add(this.nativeFactory.makeExpressionStatement(return_, null));
            return statement;
        }
    }

    @Override
    public List<String> missingInputDecisionsArguments(TDecisionService service) {
        // DecisionService.inputData are already added
        Set<String> added = new LinkedHashSet<>();
        for (DRGElementReference<TInputData> idRef : this.dmnModelRepository.directInputDatas(service)) {
            added.add(nativeVariableName(idRef));
        }

        // Collect unique InputDatas for DecisionService.inputDecision
        List<DRGElementReference<TInputData>> arguments = new ArrayList<>();
        List<DRGElementReference<TDecision>> inputDecisionRefs = this.dmnModelRepository.directInputDecisions(service);
        for (DRGElementReference<TDecision> inputDecisionRef : inputDecisionRefs) {
            List<DRGElementReference<TInputData>> inputDataReferences = this.dmnModelRepository.inputDataClosure(inputDecisionRef, new DRGElementFilter());
            for (DRGElementReference<TInputData> inputDataReference : inputDataReferences) {
                String key = nativeVariableName(inputDataReference);
                if (!added.contains(key)) {
                    arguments.add(inputDataReference);
                    added.add(key);
                }
            }
        }

        // Make statements for null assignment
        List<String> result = new ArrayList<>();
        for (DRGElementReference<TInputData> inputDataRef : arguments) {
            TInputData inputData = inputDataRef.getElement();
            String nativeType = this.drgElementOutputType(inputData);
            String variableName = nativeVariableName(inputDataRef);
            String statement = this.nativeFactory.makeVariableAssignment(nativeType, variableName, this.nativeFactory.nullLiteral());
            result.add(statement);
        }

        return result;
    }

    @Override
    public Statement expressionToNative(TDRGElement element) {
        try {
            TExpression expression = this.dmnModelRepository.expression(element);
            Statement statement;
            if (expression instanceof TContext) {
                statement = this.expressionToNativeTransformer.contextExpressionToNative(element, (TContext) expression);
            } else if (expression instanceof TFunctionDefinition) {
                statement = this.expressionToNativeTransformer.functionDefinitionToNative(element, (TFunctionDefinition) expression);
            } else if (expression instanceof TInvocation) {
                statement = this.expressionToNativeTransformer.invocationExpressionToNative(element, (TInvocation) expression);
            } else if (expression instanceof TLiteralExpression) {
                statement = this.expressionToNativeTransformer.literalExpressionToNative(element, ((TLiteralExpression) expression).getText());
            } else if (expression instanceof TList) {
                statement = this.expressionToNativeTransformer.listExpressionToNative(element, (TList) expression);
            } else if (expression instanceof TRelation) {
                statement = this.expressionToNativeTransformer.relationExpressionToNative(element, (TRelation) expression);
            } else if (expression instanceof TConditional) {
                statement = this.expressionToNativeTransformer.conditionalExpressionToNative(element, (TConditional) expression);
            } else if (expression instanceof TFilter) {
                statement = this.expressionToNativeTransformer.filterExpressionToNative(element, (TFilter) expression);
            } else if (expression instanceof TFor) {
                statement = this.expressionToNativeTransformer.forExpressionToNative(element, (TFor) expression);
            } else if (expression instanceof TSome) {
                statement = this.expressionToNativeTransformer.someExpressionToNative(element, (TSome) expression);
            } else if (expression instanceof TEvery) {
                statement = this.expressionToNativeTransformer.everyExpressionToNative(element, (TEvery) expression);
            } else {
                throw new UnsupportedOperationException(String.format("Not supported '%s'", expression.getClass().getSimpleName()));
            }

            // Implicit conversions
            Type expectedType = drgElementOutputFEELType(element);
            return this.expressionToNativeTransformer.convertExpression(statement, expectedType);
        } catch (Exception e) {
            TDefinitions definitions = this.dmnModelRepository.getModel(element);
            TExpression expression = this.dmnModelRepository.expression(element);
            String errorMessage = "Error translating expression to native platform";
            ModelCoordinates coordinates = new ModelCoordinates(definitions, element, expression);
            SemanticError error = ErrorFactory.makeExpressionError(coordinates, errorMessage);
            throw new SemanticErrorException(error.toText(), e);
        }
    }

    @Override
    public Statement expressionToNative(TDRGElement element, TExpression expression, DMNContext context) {
        if (expression instanceof TContext) {
            return this.expressionToNativeTransformer.contextExpressionToNative(element, (TContext) expression, context);
        } else if (expression instanceof TFunctionDefinition) {
            return this.expressionToNativeTransformer.functionDefinitionToNative(element, (TFunctionDefinition) expression, context);
        } else if (expression instanceof TInvocation) {
            return this.expressionToNativeTransformer.invocationExpressionToNative(element, (TInvocation) expression, context);
        } else if (expression instanceof TLiteralExpression) {
            return this.expressionToNativeTransformer.literalExpressionToNative(element, ((TLiteralExpression) expression).getText(), context);
        } else if (expression instanceof TRelation) {
            return this.expressionToNativeTransformer.relationExpressionToNative(element, (TRelation) expression, context);
        } else if (expression instanceof TConditional) {
            return this.expressionToNativeTransformer.conditionalExpressionToNative(element, (TConditional) expression, context);
        } else if (expression instanceof TFilter) {
            return this.expressionToNativeTransformer.filterExpressionToNative(element, (TFilter) expression, context);
        } else if (expression instanceof TFor) {
            return this.expressionToNativeTransformer.forExpressionToNative(element, (TFor) expression, context);
        } else if (expression instanceof TSome) {
            return this.expressionToNativeTransformer.someExpressionToNative(element, (TSome) expression, context);
        } else if (expression instanceof TEvery) {
            return this.expressionToNativeTransformer.everyExpressionToNative(element, (TEvery) expression, context);
        } else {
            throw new UnsupportedOperationException(String.format("Not supported '%s'", expression.getClass().getSimpleName()));
        }
    }

    @Override
    public String literalExpressionToNative(TDRGElement element, String expressionText) {
        Statement statement = this.expressionToNativeTransformer.literalExpressionToNative(element, expressionText);
        return statement.getText();
    }

    @Override
    public String functionDefinitionToNative(TDRGElement element, FunctionDefinition functionDefinition, boolean convertTypeToContext, String body) {
        return this.expressionToNativeTransformer.functionDefinitionToNative(element, functionDefinition, body, convertTypeToContext);
    }

    @Override
    public boolean isCompoundStatement(Statement stm) {
        return stm instanceof CompoundStatement;
    }

    //
    // Type related functions
    //
    @Override
    public boolean isComplexType(Type type) {
        return type instanceof ItemDefinitionType;
    }

    @Override
    public boolean isListType(Type type) {
        return type instanceof ListType;
    }

    @Override
    public boolean isListOfComplexType(Type type) {
        return isListType(type) && isComplexType(((ListType) type).getElementType());
    }

    @Override
    public Type toFEELType(TDefinitions model, String typeName) {
        return this.dmnEnvironmentFactory.toFEELType(model, typeName);
    }

    @Override
    public Type toFEELType(TDefinitions model, TypeReference typeRef) {
        return this.dmnEnvironmentFactory.toFEELType(model, typeRef);
    }

    @Override
    public Type toFEELType(TItemDefinition itemDefinition) {
        return this.dmnEnvironmentFactory.toFEELType(itemDefinition);
    }

    //
    // Common functions
    //
    @Override
    public String toNativeType(TDecision decision) {
        String javaType = this.nativeTypeMemoizer.get(decision);
        if (javaType == null) {
            javaType = toNativeTypeNoCache(decision);
            this.nativeTypeMemoizer.put(decision, javaType);
        }
        return javaType;
    }

    private String toNativeTypeNoCache(TDecision decision) {
        Type type = this.drgElementOutputFEELType(decision);
        return toNativeType(type);
    }

    @Override
    public String toStringNativeType(Type type) {
        return toNativeType(StringType.STRING);
    }

    @Override
    public String toNativeType(Type type) {
        String javaType = this.nativeTypeMemoizer.get(type);
        if (javaType == null) {
            javaType = toNativeTypeNoCache(type);
            this.nativeTypeMemoizer.put(type, javaType);
        }
        return javaType;
    }

    private String toNativeTypeNoCache(Type type) {
        type = Type.extractTypeFromConstraint(type);
        if (com.gs.dmn.el.analysis.semantics.type.Type.isNull(type)) {
            return this.nativeTypeFactory.toNativeType(ANY.getName());
        }

        if (type instanceof com.gs.dmn.el.analysis.semantics.type.NamedType) {
            String typeName = ((com.gs.dmn.el.analysis.semantics.type.NamedType) type).getName();
            if (StringUtils.isBlank(typeName)) {
                throw new SemanticErrorException(String.format("Missing type name in '%s'", type));
            }
            if (type instanceof ItemDefinitionType) {
                String modelName = ((ItemDefinitionType) type).getModelName();
                return qualifiedNativeName(nativeTypePackageName(modelName), upperCaseFirst(typeName));
            } else {
                String primitiveType = this.nativeTypeFactory.toNativeType(typeName);
                if (!StringUtils.isBlank(primitiveType)) {
                    return primitiveType;
                } else {
                    throw new SemanticErrorException(String.format("Cannot infer native type for '%s' type", type));
                }
            }
        } else if (type instanceof ContextType) {
            return contextClassName();
        } else if (type instanceof ListType) {
            if (((ListType) type).getElementType() instanceof AnyType) {
                return makeListType(DMNToJavaTransformer.LIST_TYPE);
            } else {
                String elementType = toNativeType(((ListType) type).getElementType());
                return makeListType(DMNToJavaTransformer.LIST_TYPE, elementType);
            }
        } else if (type instanceof RangeType) {
            if (((RangeType) type).getRangeType() instanceof AnyType) {
                return makeRangeType(rangeClassName());
            } else {
                String elementType = toNativeType(((RangeType) type).getRangeType());
                return makeRangeType(rangeClassName(), elementType);
            }
        } else if (type instanceof FunctionType) {
            if (type instanceof FEELFunctionType) {
                String returnType = toNativeType(((FunctionType) type).getReturnType());
                if (((FEELFunctionType) type).isExternal()) {
                    return makeFunctionType(javaExternalFunctionClassName(), returnType);
                } else {
                    return makeFunctionType(lambdaExpressionClassName(), returnType);
                }
            } else if (type instanceof DMNFunctionType) {
                TFunctionKind kind = ((DMNFunctionType) type).getKind();
                if (this.dmnModelRepository.isFEELFunction(kind)) {
                    String returnType = toNativeType(((FunctionType) type).getReturnType());
                    return makeFunctionType(lambdaExpressionClassName(), returnType);
                } else if (this.dmnModelRepository.isJavaFunction(kind)) {
                    String returnType = toNativeType(((FunctionType) type).getReturnType());
                    return makeFunctionType(javaExternalFunctionClassName(), returnType);
                }
                throw new SemanticErrorException(String.format("Type %s is not supported yet", type));
            }
            throw new SemanticErrorException(String.format("Type %s is not supported yet", type));
        }
        throw new IllegalArgumentException(String.format("Type '%s' is not supported yet", type));
    }

    @Override
    public String makeListType(String listType, String elementType) {
        return String.format("%s<%s>", listType, elementType);
    }

    @Override
    public String makeListType(String listType) {
        return makeListType(listType, "?");
    }

    @Override
    public String makeRangeType(String rangeClassName, String endpointType) {
        return String.format("%s<%s>", rangeClassName, endpointType);
    }

    @Override
    public String makeRangeType(String rangeClassName) {
        return makeRangeType(rangeClassName, "?");
    }

    @Override
    public String nullableType(String type) {
        return this.nativeTypeFactory.nullableType(type);
    }

    protected String makeFunctionType(String name, String returnType) {
        return String.format("%s<%s>", name, returnType);
    }

    @Override
    public String jdmnRootPackage() {
        return "com.gs.dmn";
    }

    @Override
    public String getterName(String name) {
        return String.format("get%s", this.upperCaseFirst(name));
    }

    @Override
    public String getter(String name) {
        return String.format("%s()", getterName(name));
    }

    @Override
    public String setter(String name, String args) {
        return String.format("set%s(%s)", this.upperCaseFirst(name), args);
    }

    @Override
    public String contextGetter(String name) {
        return String.format("get(\"%s\")", name);
    }

    @Override
    public String contextSetter(String name) {
        return String.format("add(\"%s\", ", name);
    }

    @Override
    public String nativeFriendlyVariableName(String name) {
        if (StringUtils.isBlank(name)) {
            throw new SemanticErrorException("Cannot build variable name from empty string");
        }
        name = NameUtils.removeSingleQuotes(name);
        String[] parts = name.split("\\.");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            String firstChar = Character.toString(Character.toLowerCase(part.charAt(0)));
            String partName = nativeFriendlyName(part.length() == 1 ? firstChar : firstChar + part.substring(1));
            if (i != 0) {
                result.append(".");
            }
            result.append(partName);
        }
        return result.toString();
    }

    @Override
    public String nativeFriendlyName(String name) {
        name = NameUtils.removeSingleQuotes(name);
        StringBuilder result = new StringBuilder();
        boolean skippedPrevious = false;
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            if (Character.isAlphabetic(ch) || Character.isDigit(ch) || ch == '_') {
                if (skippedPrevious) {
                    ch = Character.toUpperCase(ch);
                }
                result.append(ch);
                skippedPrevious = false;
            } else {
                skippedPrevious = true;
            }
        }
        return this.nativeFactory.handleNativeKeywords(result.toString());
    }

    @Override
    public String upperCaseFirst(String name) {
        name = NameUtils.removeSingleQuotes(name);
        String firstChar = Character.toString(Character.toUpperCase(name.charAt(0)));
        return nativeFriendlyName(name.length() == 1 ? firstChar : firstChar + name.substring(1));
    }

    @Override
    public String lowerCaseFirst(String name) {
        name = NameUtils.removeSingleQuotes(name);
        String firstChar = Character.toString(Character.toLowerCase(name.charAt(0)));
        return nativeFriendlyName(name.length() == 1 ? firstChar : firstChar + name.substring(1));
    }

    @Override
    public String nativeModelPackageName(String modelName) {
        if (modelName != null && modelName.endsWith(this.inputParameters.getDmnFileExtension())) {
            modelName = modelName.substring(0, modelName.length() - 4);
        }
        if (isOnePackage()) {
            modelName = "";
        }

        String modelPackageName = nativePackageName(modelName);
        String elementPackageName = this.inputParameters.getJavaRootPackage();
        if (StringUtils.isBlank(elementPackageName)) {
            return modelPackageName;
        } else if (!StringUtils.isBlank(modelPackageName)) {
            return elementPackageName + "." + modelPackageName;
        } else {
            return elementPackageName;
        }
    }

    protected String nativePackageName(String name) {
        if (StringUtils.isEmpty(name)) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        boolean skippedPrevious = false;
        boolean first = true;
        for (int ch : name.codePoints().toArray()) {
            if (Character.isJavaIdentifierPart(ch)) {
                if (skippedPrevious && !first) {
                    result.append('_');
                }
                result.append((char) ch);
                skippedPrevious = false;
                first = false;
            } else {
                skippedPrevious = true;
            }
        }
        String newName = result.toString().toLowerCase();
        if (newName.isEmpty()) {
            return newName;
        } else {
            if (!Character.isJavaIdentifierStart(newName.codePointAt(0))) {
                return "p_" + newName;
            } else {
                return newName;
            }
        }
    }

    @Override
    public String nativeRootPackageName() {
        String javaRootPackage = this.inputParameters.getJavaRootPackage();
        return Objects.requireNonNullElse(javaRootPackage, "");
    }

    @Override
    public String nativeTypePackageName(String modelName) {
        String modelPackageName = nativeModelPackageName(modelName);
        if (StringUtils.isBlank(modelPackageName)) {
            return DMNToJavaTransformer.DATA_PACKAGE;
        } else {
            return modelPackageName + "." + DMNToJavaTransformer.DATA_PACKAGE;
        }
    }

    @Override
    public DRGElementKind elementKind(TDRGElement element) {
        return DRGElementKind.kindByClass(element.getClass());
    }

    @Override
    public ExpressionKind expressionKind(TDRGElement element) {
        TExpression expression = this.dmnModelRepository.expression(element);
        if (expression != null) {
            return ExpressionKind.kindByClass(expression.getClass());
        }
        return ExpressionKind.OTHER;
    }

    @Override
    public String asEmptyList(TDRGElement element) {
        Type type = drgElementOutputFEELType(element);
        if (type instanceof ListType) {
            return this.nativeFactory.asList(((ListType) type).getElementType(), "");
        }
        throw new SemanticErrorException(String.format("Expected List Type found '%s' instead", type));
    }

    @Override
    public String asList(Type elementType, String exp) {
        return this.nativeFactory.asList(elementType, exp);
    }

    //
    // Environment related functions
    //
    @Override
    public Environment makeEnvironment(TDRGElement element) {
        return this.dmnEnvironmentFactory.makeEnvironment(element);
    }

    @Override
    public Pair<DMNContext, Map<TContextEntry, Expression>> makeContextEnvironment(TDRGElement element, TContext context, DMNContext parentContext) {
        return this.dmnEnvironmentFactory.makeContextEnvironment(element, context, parentContext);
    }

    @Override
    public Environment makeRelationEnvironment(TNamedElement element, TRelation relation) {
        return this.dmnEnvironmentFactory.makeRelationEnvironment(element, relation);
    }

    @Override
    public Environment makeFunctionDefinitionEnvironment(TNamedElement element, TFunctionDefinition functionDefinition) {
        return this.dmnEnvironmentFactory.makeFunctionDefinitionEnvironment(element, functionDefinition);
    }

    @Override
    public boolean isRecursiveCalls() {
        return this.inputParameters.isRecursiveCalls();
    }

    //
    // Mock testing related methods
    //
    @Override
    public boolean isMockTesting() {
        return this.inputParameters.isMockTesting();
    }

    @Override
    public boolean isGenerateExtra() {
        return this.inputParameters.isGenerateExtra();
    }

    @Override
    public String getNativeNumberType() {
        return this.nativeTypeFactory.getNativeNumberType();
    }

    @Override
    public String getNativeDateType() {
        return this.nativeTypeFactory.getNativeDateType();
    }

    @Override
    public String getNativeTimeType() {
        return this.nativeTypeFactory.getNativeTimeType();
    }

    @Override
    public String getNativeDateAndTimeType() {
        return this.nativeTypeFactory.getNativeDateAndTimeType();
    }

    @Override
    public String getNativeDurationType() {
        return this.nativeTypeFactory.getNativeDurationType();
    }

    @Override
    public String getDefaultIntegerValue() {
        return this.nativeFactory.constructor(this.nativeTypeFactory.getNativeNumberConcreteType(), "\"0\"", false);
    }

    @Override
    public String getDefaultDecimalValue() {
        return this.nativeFactory.constructor(this.nativeTypeFactory.getNativeNumberConcreteType(), "\"0.0\"", false);
    }

    @Override
    public String getDefaultStringValue() {
        return this.nativeFactory.nullLiteral();
    }

    @Override
    public String getDefaultBooleanValue() {
        return this.nativeFactory.falseConstant();
    }

    @Override
    public String getDefaultDateValue() {
        return this.nativeFactory.nullLiteral();
    }

    @Override
    public String getDefaultTimeValue() {
        return this.nativeFactory.nullLiteral();
    }

    @Override
    public String getDefaultDateAndTimeValue() {
        return this.nativeFactory.nullLiteral();
    }

    @Override
    public String getDefaultDurationValue() {
        return this.nativeFactory.nullLiteral();
    }

    @Override
    public boolean isInteger(TItemDefinition element) {
        if (element != null) {
            TDMNElement.ExtensionElements extensionElements = element.getExtensionElements();
            if (extensionElements != null) {
                for (Object any : extensionElements.getAny()) {
                    if ("non_decimal_number".equals(any)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public String makeIntegerForInput(String text) {
        return this.nativeFactory.constructor(this.nativeTypeFactory.getNativeNumberConcreteType(), String.format("java.lang.Integer.toString(%s)", text), false);
    }

    @Override
    public String makeDecimalForInput(String text) {
        return this.nativeFactory.constructor(this.nativeTypeFactory.getNativeNumberConcreteType(), String.format("java.lang.Double.toString(%s)", text), false);
    }

    @Override
    public String makeDecimalForDecision(String text) {
        if (StringUtils.isBlank(text)) {
            return this.nativeFactory.nullLiteral();
        } else {
            return this.nativeFactory.constructor(this.nativeTypeFactory.getNativeNumberConcreteType(), text, false);
        }
    }

    @Override
    public String makeDate(String text) {
        return makeDateTimeLiteral("date", text.trim());
    }

    @Override
    public String makeTime(String text) {
        return makeDateTimeLiteral("time", text.trim());
    }

    @Override
    public String makeDateTime(String text) {
        return makeDateTimeLiteral("dateAndTime", text.trim());
    }

    @Override
    public String makeDuration(String text) {
        return makeDateTimeLiteral("duration", text.trim());
    }

    @Override
    public String getDefaultValue(Type memberType, TItemDefinition memberItemDefinition) {
        String value = this.nativeFactory.nullLiteral();
        if (memberType == NumberType.NUMBER) {
            if (isInteger(memberItemDefinition)) {
                value = this.nativeFactory.prefixWithSelf("DEFAULT_INTEGER_NUMBER");
            } else {
                value = this.nativeFactory.prefixWithSelf("DEFAULT_DECIMAL_NUMBER");
            }
        } else if (memberType == StringType.STRING) {
            value = this.nativeFactory.prefixWithSelf("DEFAULT_STRING");
        } else if (memberType == BooleanType.BOOLEAN) {
            value = this.nativeFactory.prefixWithSelf("DEFAULT_BOOLEAN");
        } else if (memberType == DateType.DATE) {
            value = this.nativeFactory.prefixWithSelf("DEFAULT_DATE");
        } else if (memberType == TimeType.TIME) {
            value = this.nativeFactory.prefixWithSelf("DEFAULT_TIME");
        } else if (memberType == DateTimeType.DATE_AND_TIME) {
            value = this.nativeFactory.prefixWithSelf("DEFAULT_DATE_TIME");
        } else if (memberType instanceof DurationType) {
            value = this.nativeFactory.prefixWithSelf("DEFAULT_DURATION");
        }
        return value;
    }

    @Override
    public boolean isCheckConstraints() {
        return this.inputParameters.isCheckConstraints();
    }

    private String makeDateTimeLiteral(String constructor, String text) {
        if (!text.startsWith(constructor)) {
            text = String.format("%s(\"%s\")", constructor, text);
        }
        return this.nativeFactory.prefixWithSelf(text);
    }
}