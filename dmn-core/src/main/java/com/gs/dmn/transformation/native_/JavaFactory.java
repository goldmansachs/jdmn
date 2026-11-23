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
package com.gs.dmn.transformation.native_;

import com.gs.dmn.DMNModelRepository;
import com.gs.dmn.DRGElementReference;
import com.gs.dmn.ast.TDecision;
import com.gs.dmn.ast.TItemDefinition;
import com.gs.dmn.context.DMNContext;
import com.gs.dmn.el.analysis.semantics.type.FunctionType;
import com.gs.dmn.el.analysis.semantics.type.ItemDefinitionType;
import com.gs.dmn.el.analysis.semantics.type.ListType;
import com.gs.dmn.el.analysis.semantics.type.Type;
import com.gs.dmn.el.analysis.syntax.ast.expression.function.Conversion;
import com.gs.dmn.feel.analysis.semantics.type.BooleanType;
import com.gs.dmn.feel.analysis.semantics.type.ContextType;
import com.gs.dmn.feel.analysis.semantics.type.FEELType;
import com.gs.dmn.feel.analysis.semantics.type.StringType;
import com.gs.dmn.feel.analysis.syntax.ConversionKind;
import com.gs.dmn.feel.analysis.syntax.ast.expression.function.FormalParameter;
import com.gs.dmn.feel.analysis.syntax.ast.expression.literal.DateTimeLiteral;
import com.gs.dmn.feel.lib.StringEscapeUtil;
import com.gs.dmn.feel.lib.reference.TypeReference;
import com.gs.dmn.feel.synthesis.type.NativeTypeFactory;
import com.gs.dmn.runtime.DMNRuntimeException;
import com.gs.dmn.runtime.Pair;
import com.gs.dmn.serialization.JsonSerializer;
import com.gs.dmn.transformation.basic.BasicDMNToNativeTransformer;
import com.gs.dmn.transformation.native_.statement.AssignmentStatement;
import com.gs.dmn.transformation.native_.statement.CompoundStatement;
import com.gs.dmn.transformation.native_.statement.ExpressionStatement;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.gs.dmn.feel.analysis.semantics.type.DateTimeType.DATE_AND_TIME;
import static com.gs.dmn.feel.analysis.semantics.type.DateType.DATE;
import static com.gs.dmn.feel.analysis.semantics.type.DaysAndTimeDurationType.DAYS_AND_TIME_DURATION;
import static com.gs.dmn.feel.analysis.semantics.type.TimeType.TIME;
import static com.gs.dmn.feel.analysis.semantics.type.YearsAndMonthsDurationType.YEARS_AND_MONTHS_DURATION;

public class JavaFactory implements NativeFactory {
    private static final Set<String> JAVA_KEYWORDS = Set.of(
            "abstract", "assert", "boolean", "break", "byte",
            "case", "catch", "char", "class", "const",
            "continue", "default", "do", "double", "else",
            "enum", "extends", "final", "finally", "float",
            "for", "goto", "if", "implements", "import",
            "instanceof", "int", "interface", "long", "native",
            "new", "package", "private", "protected", "public",
            "return", "short", "static", "strictfp", "super",
            "switch", "synchronized", "this", "throw", "throws",
            "transient", "try", "void", "volatile", "while"
    );

    protected final BasicDMNToNativeTransformer<Type, DMNContext> transformer;
    protected final NativeTypeFactory typeFactory;
    protected final DMNModelRepository repository;

    public JavaFactory(BasicDMNToNativeTransformer<Type, DMNContext> transformer) {
        this.transformer = transformer;
        this.repository = transformer.getDMNModelRepository();
        this.typeFactory = transformer.getNativeTypeFactory();
    }

    //
    // Constructor
    //
    @Override
    public String constructor(String className, String arguments, boolean isGeneric) {
        if (isGeneric) {
            return String.format("new %s<>(%s)", className, arguments);
        } else {
            return String.format("new %s(%s)", className, arguments);
        }
    }

    @Override
    public String fluentConstructor(String className, String addMethods) {
        return String.format("new %s()%s", className, addMethods);
    }

    @Override
    public String functionalInterfaceConstructor(String functionalInterface, String returnType, String applyMethod) {
        return String.format("new %s<%s>() {%s}", functionalInterface, returnType, applyMethod);
    }

    //
    // Selection
    //
    @Override
    public String makeItemDefinitionAccessor(String nativeType, String source, String memberName) {
        String accessorMethod = this.transformer.getter(memberName);
        return String.format("((%s)(%s != null ? %s.%s : null))", nativeType, source, source, accessorMethod);
    }

    @Override
    public String makeContextAccessor(String nativeType, String source, String memberName) {
        return String.format("((%s)((%s)%s).%s)", nativeType, this.transformer.contextClassName(), source, this.transformer.contextGetter(memberName));
    }

    @Override
    public String makeCollectionMap(String source, String filter) {
        return String.format("%s.stream().map(%s -> %s).collect(Collectors.toList())", source, MAP_ITERATOR, filter);
    }

    @Override
    public String makeContextSelectExpression(String contextClassName, String source, String memberName) {
        return String.format("((%s)(%s)).get(\"%s\", asList())", contextClassName, source, memberName);
    }

    @Override
    public String prefixWithSelf(String text) {
        return text;
    }

    //
    // Expressions
    //
    @Override
    public String makeCollectionLogicFilter(String source, String parameterName, String filter) {
        return String.format("%s.stream().filter(%s -> %s == Boolean.TRUE).collect(Collectors.toList())", source, parameterName, filter);
    }

    @Override
    public String makeCollectionNumericFilter(String nativeElementType, String source, String filter) {
        String args = String.format("%s, %s", source, filter);
        String call = this.makeBuiltinFunctionInvocation("elementAt", args);
        return String.format("(%s)(%s)", nativeElementType, call);
    }

    @Override
    public String makeIfExpression(String condition, String thenExp, String elseExp) {
        String args = String.format("%s, %s", condition, trueConstant());
        String call = this.makeBuiltinFunctionInvocation("booleanEqual", args);
        return String.format("(%s) ? %s : %s", call, thenExp, elseExp);
    }

    @Override
    public String makeNullCheck(String exp, String type) {
        return String.format("%s == null ? null : ((%s) %s)", exp, type, exp);
    }

    @Override
    public String makeForExpression(List<Pair<String, String>> domainIterators, String body) {
        // Add code for each iterator
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < domainIterators.size(); i++) {
            Pair<String, String> pair = domainIterators.get(i);
            if (i != domainIterators.size() - 1) {
                // Flatten nested streams
                result.append(String.format("%s.stream().flatMap(%s -> ", pair.getLeft(), pair.getRight()));
            } else {
                result.append(String.format("%s.stream().map(%s -> ", pair.getLeft(), pair.getRight()));
            }
        }
        // Add body
        result.append(body);
        // Close parenthesis
        result.append(")".repeat(domainIterators.size()));
        // Collect result
        result.append(".collect(Collectors.toList())");
        return result.toString();
    }

    @Override
    public String makeSomeExpression(String list) {
        String args = String.format("(List)%s", list);
        return makeBuiltinFunctionInvocation("booleanOr", args);
    }

    @Override
    public String makeEveryExpression(String list) {
        String args = String.format("(List)%s", list);
        return makeBuiltinFunctionInvocation("booleanAnd", args);
    }

    @Override
    public String makeInstanceOf(String value, Type type) {
        return String.format("isInstanceOf(%s, %s)", value, makeTypeReference(type));
    }

    @Override
    public String makeTypeReference(Type type) {
        return String.format("new %s(\"%s\")", TypeReference.class.getName(), type.typeExpression());
    }

    //
    // Decision Table aggregators
    //
    @Override
    public String makeMinAggregator(String ruleOutputListVariableName, String decisionRuleOutputClassName, String outputClauseVariableName) {
        return String.format("min(%s.stream().map(%s -> ((%s)%s).%s).collect(Collectors.toList()))",
                ruleOutputListVariableName, MAP_ITERATOR, decisionRuleOutputClassName, MAP_ITERATOR, this.transformer.getter(outputClauseVariableName)
        );
    }

    @Override
    public String makeMaxAggregator(String ruleOutputListVariableName, String decisionRuleOutputClassName, String outputClauseVariableName) {
        return String.format("max(%s.stream().map(%s -> ((%s)%s).%s).collect(Collectors.toList()))",
                ruleOutputListVariableName, MAP_ITERATOR, decisionRuleOutputClassName, MAP_ITERATOR, this.transformer.getter(outputClauseVariableName)
        );
    }

    @Override
    public String makeCountAggregator(String ruleOutputListVariableName) {
        return "number(String.format(\"%d\", " + ruleOutputListVariableName + ".size()))";
    }

    @Override
    public String makeSumAggregator(String ruleOutputListVariableName, String decisionRuleOutputClassName, String outputClauseVariableName) {
        return String.format("sum(%s.stream().map(%s -> ((%s)%s).%s).collect(Collectors.toList()))",
                ruleOutputListVariableName, MAP_ITERATOR, decisionRuleOutputClassName, MAP_ITERATOR, this.transformer.getter(outputClauseVariableName)
        );
    }

    //
    // Return
    //
    @Override
    public String makeReturn(String expression) {
        return String.format("return %s;", expression);
    }

    //
    // Assignment
    //
    @Override
    public String makeVariableAssignment(String type, String name, String expression) {
        return String.format("%s %s = %s;", type, name, expression);
    }

    @Override
    public String makeMemberAssignment(String complexTypeVariable, String memberName, String value) {
        return String.format("%s.%s;", complexTypeVariable, this.transformer.setter(memberName, value));
    }

    @Override
    public String makeContextMemberAssignment(String complexTypeVariable, String memberName, String value) {
        return String.format("%s.%s %s);", complexTypeVariable, this.transformer.contextSetter(memberName), value);
    }

    //
    // Equality
    //
    @Override
    public String isNull(String exp) {
        return String.format("%s == %s", exp, this.nullLiteral());
    }

    @Override
    public String isNotNull(String exp) {
        return String.format("%s != %s", exp, this.nullLiteral());
    }

    //
    // Functions
    //
    @Override
    public String makeBuiltinFunctionInvocation(String nativeFunctionCode, String argumentsText) {
        return String.format("%s(%s)", nativeFunctionCode, argumentsText);
    }

    @Override
    public String makeApplyInvocation(String nativeFunctionCode, String argumentsText) {
        return String.format("%s.apply(%s)", nativeFunctionCode, argumentsText);
    }

    @Override
    public String applyMethod(FunctionType functionType, String signature, boolean convertTypeToContext, String body) {
        String returnType = transformer.toNativeType(transformer.convertType(functionType.getReturnType(), convertTypeToContext));
        String parametersAssignment = parametersAssignment(((com.gs.dmn.feel.analysis.semantics.type.FunctionType) functionType).getParameters(), convertTypeToContext);
        return applyMethod(returnType, signature, parametersAssignment, body);
    }

    protected String applyMethod(String returnType, String signature, String parametersAssignment, String body) {
        return String.format(
                "public %s apply(%s) {" +
                        "%s" +
                        "return %s;" +
                        "}",
                returnType, signature, parametersAssignment, body);
    }

    protected String parametersAssignment(List<FormalParameter<Type>> formalParameters, boolean convertTypeToContext) {
        List<String> parameters = new ArrayList<>();
        for(int i=0; i<formalParameters.size(); i++) {
            FormalParameter<Type> p = formalParameters.get(i);
            String type = transformer.toNativeType(transformer.convertType(p.getType(), convertTypeToContext));
            String name = transformer.nativeFriendlyVariableName(p.getName());
            parameters.add(makeLambdaParameterAssignment(type, name, i));
        }
        return String.join(" ", parameters);
    }

    protected String makeLambdaParameterAssignment(String type, String name, int i) {
        return String.format("%s %s = (%s)%s[%s];", type, name, type, transformer.lambdaArgsVariableName(), i);
    }

    @Override
    public String makeExternalExecutorCall(String externalExecutorVariableName, String className, String methodName, String arguments, String returnNativeType) {
        return String.format("(%s)%s.execute(\"%s\", \"%s\", new Object[] {%s})", returnNativeType, externalExecutorVariableName, className, methodName, arguments);
    }

    //
    // Parameters
    //
    @Override
    public String nullableParameterType(String parameterType) {
        return String.format("%s", parameterType);
    }

    @Override
    public String nullableParameter(String parameterType, String parameterName) {
        return String.format("%s %s", parameterType, parameterName);
    }

    @Override
    public String parameterType(String parameterType) {
        return String.format("%s", parameterType);
    }

    @Override
    public String parameter(String parameterType, String parameterName) {
        return String.format("%s %s", parameterType, parameterName);
    }

    @Override
    public String decisionConstructorParameter(DRGElementReference<TDecision> d) {
        return String.format("%s %s", this.transformer.qualifiedNativeName(d), this.transformer.nativeVariableName(d));
    }

    //
    // Literal
    //
    @Override
    public String numericLiteral(String lexeme) {
        return String.format("number(\"%s\")", lexeme);
    }

    @Override
    public String stringLiteral(String lexeme) {
        return lexeme == null ? nullLiteral() : StringEscapeUtil.feelLiteralToJavaLiteral(lexeme);
    }

    @Override
    public String booleanLiteral(String lexeme) {
        lexeme = lexeme.trim();
        return "true".equals(lexeme) ? trueConstant() : falseConstant();
    }

    @Override
    public String trueConstant() {
        return "Boolean.TRUE";
    }

    @Override
    public String falseConstant() {
        return "Boolean.FALSE";
    }

    @Override
    public String booleanValueLiteral(String lexeme) {
        lexeme = lexeme.trim();
        return "true".equals(lexeme) ? trueValueConstant() : falseValueConstant();
    }

    @Override
    public String trueValueConstant() {
        return "true";
    }

    @Override
    public String falseValueConstant() {
        return "false";
    }

    @Override
    public String nullLiteral() {
        return "null";
    }

    @Override
    public String dateTimeLiteral(DateTimeLiteral<Type> element) {
        Type type = element.getType();
        String value = element.getLexeme();
        String functionName;
        if (type == DATE) {
            functionName = "date";
        } else if (type == TIME) {
            functionName = "time";
        } else if (type == DATE_AND_TIME) {
            functionName = "dateAndTime";
        } else if (type == DAYS_AND_TIME_DURATION || type == YEARS_AND_MONTHS_DURATION) {
            functionName = "duration";
        } else {
            throw new DMNRuntimeException("Illegal date literal kind '" + type + "'. Expected 'date', 'time', 'date and time' or 'duration'.");
        }
        return this.makeBuiltinFunctionInvocation(functionName, value);
    }

    //
    // Conversions
    //
    @Override
    public String convertExpression(String nativeExpression, Conversion<Type, ConversionKind> conversion) {
        ConversionKind kind = conversion.getKind();
        Type expectedType = conversion.getTargetType();

        if (kind == ConversionKind.NONE) {
            return nativeExpression;
        } else if (kind == ConversionKind.ELEMENT_TO_SINGLETON_LIST) {
            // To Singleton List conversion
            return convertElementToList(nativeExpression, expectedType);
        } else if (kind == ConversionKind.SINGLETON_LIST_TO_ELEMENT) {
            // From Singleton List conversion
            return convertListToElement(nativeExpression, expectedType);
        } else if (kind == ConversionKind.DATE_TO_UTC_MIDNIGHT) {
            // From Date to Date and Time conversion
            return convertDateToDateAndTimeMidnight(nativeExpression, expectedType);
        } else if (kind == ConversionKind.TO_ITEM_DEFINITION) {
            // To ItemDefinitionType
            return convertToItemDefinitionType(nativeExpression, (com.gs.dmn.feel.analysis.semantics.type.ItemDefinitionType) expectedType);
        } else if (kind == ConversionKind.TO_LIST_OF_ITEM_DEFINITION) {
            // To List of ItemDefinitionType
            Type expectedElementType = ((com.gs.dmn.feel.analysis.semantics.type.ListType) expectedType).getElementType();
            return convertToListOfItemDefinitionType(nativeExpression, (com.gs.dmn.feel.analysis.semantics.type.ItemDefinitionType) expectedElementType);
        } else if (kind == ConversionKind.CONFORMS_TO) {
            return toNull(nativeExpression);
        } else {
            throw new UnsupportedOperationException(String.format("Conversion kind '%s' is not supported yet", kind));
        }
    }

    @Override
    public String asList(Type elementType, String exp) {
        return this.makeBuiltinFunctionInvocation("asList", exp);
    }

    protected String asElement(String exp) {
        return this.makeBuiltinFunctionInvocation("asElement", exp);
    }

    protected String toNull(String exp) {
        return this.makeBuiltinFunctionInvocation("toNull", exp);
    }

    protected String convertListToElement(String expression, Type type) {
        String elementExp = asElement(expression);
        String nativeElementType = this.transformer.toNativeType(type);
        return cast(nativeElementType, elementExp);
    }

    protected String convertElementToList(String expression, Type type) {
        return asList(type, expression);
    }

    public String convertDateToDateAndTimeMidnight(String expression, Type type) {
        return this.makeBuiltinFunctionInvocation("toDateTime", expression);
    }

    protected String convertToItemDefinitionType(String expression, ItemDefinitionType type) {
        String convertMethodName = convertMethodName(type);
        String interfaceName = transformer.toNativeType(type);
        return String.format("%s.%s(%s)", interfaceName, convertMethodName, expression);
    }

    protected String convertToListOfItemDefinitionType(String nativeExpression, ItemDefinitionType elementType) {
        String elementConversion = convertToItemDefinitionType(MAP_ITERATOR, elementType);
        return String.format("%s.stream().map(%s -> %s).collect(java.util.stream.Collectors.toList())", nativeExpression, MAP_ITERATOR, elementConversion);
    }

    @Override
    public String convertMethodName(TItemDefinition itemDefinition) {
        String name = itemDefinition.getName();
        return convertMethodName(name);
    }

    protected String convertMethodName(ItemDefinitionType type) {
        String name = type.getName();
        return convertMethodName(name);
    }

    private String convertMethodName(String name) {
        String nativeInterfaceName = transformer.upperCaseFirst(name);
        return String.format("to%s", nativeInterfaceName);
    }

    @Override
    public boolean isSerializable(Type type) {
        type = Type.extractTypeFromConstraint(type);
        return FEELType.isPrimitiveType(type) ||
                (type instanceof ListType && isSerializable(((ListType) type).getElementType())) ||
                type instanceof ItemDefinitionType ||
                type instanceof ContextType;
    }

    @Override
    public String convertArgumentFromString(String paramName, Type type) {
        type = Type.extractTypeFromConstraint(type);
        if (com.gs.dmn.el.analysis.semantics.type.Type.isNull(type)) {
            if (transformer.isStrongTyping()) {
                throw new DMNRuntimeException(String.format("Cannot convert String to type '%s'", type));
            } else {
                return paramName;
            }
        }

        if (FEELType.isPrimitiveType(type)) {
            String conversionMethod = FEELType.FEEL_PRIMITIVE_TYPE_TO_NATIVE_CONVERSION_FUNCTION.get(type);
            if (conversionMethod != null) {
                return String.format("(%s != null ? %s(%s) : null)", paramName, conversionMethod, paramName);
            } else if (type == StringType.STRING) {
                return paramName;
            } else if (type == BooleanType.BOOLEAN) {
                return String.format("(%s != null ? Boolean.valueOf(%s) : null)", paramName, paramName);
            } else if (com.gs.dmn.el.analysis.semantics.type.Type.isAny(type)) {
                return paramName;
            } else {
                throw new DMNRuntimeException(String.format("Cannot convert String to type '%s'", type));
            }
        } else if (type instanceof ListType) {
            String nativeType = this.transformer.toNativeType(type);
            return String.format("(%s != null ? %s.readValue(%s, new com.fasterxml.jackson.core.type.TypeReference<%s>() {}) : null)", paramName, objectMapper(), paramName, nativeType);
        } else if (type instanceof ItemDefinitionType || type instanceof ContextType) {
            String nativeType = transformer.itemDefinitionNativeClassName(transformer.toNativeType(type));
            return String.format("(%s != null ? %s.readValue(%s, new com.fasterxml.jackson.core.type.TypeReference<%s>() {}) : null)", paramName, objectMapper(), paramName, nativeType);
        } else {
            throw new DMNRuntimeException(String.format("Conversion not supported for '%s' yet", type.getClass().getSimpleName()));
        }
    }

    @Override
    public String conversionFunction(Conversion<Type, ConversionKind> conversion, String nativeType) {
        if (conversion.getKind() == ConversionKind.NONE) {
            return null;
        } else if (conversion.getKind() == ConversionKind.ELEMENT_TO_SINGLETON_LIST) {
            return elementToListConversionFunction();
        } else if (conversion.getKind() == ConversionKind.SINGLETON_LIST_TO_ELEMENT) {
            return listToElementConversionFunction(nativeType);
        } else if (conversion.getKind() == ConversionKind.DATE_TO_UTC_MIDNIGHT) {
            return dateToUTCMidnight(nativeType);
        } else {
            return toNullFunction(nativeType);
        }
    }

    protected String elementToListConversionFunction() {
        return "asList";
    }

    protected String listToElementConversionFunction(String nativeType) {
        return "asElement";
    }

    protected String dateToUTCMidnight(String nativeType) {
        return "toDateTime";
    }

    protected String toNullFunction(String nativeType) {
        return "toNull";
    }

    protected String itemDefinitionConversionLambda(String qNativeType, String convertFunction) {
        return String.format("%s::%s", qNativeType, convertFunction);
    }

    protected String getConversionMethod(String conversionMethod, boolean staticContext) {
        if (staticContext) {
            String feelLibSingleton = this.transformer.getDialect().createFEELLib().getClass().getName();
            conversionMethod = String.format("%s.INSTANCE.%s", feelLibSingleton, conversionMethod);
        }
        return conversionMethod;
    }

    protected String cast(String type, String value) {
        return StringUtils.isBlank(type) ? value : String.format("((%s) %s)", type, value);
    }

    protected String objectMapper() {
        return JsonSerializer.class.getName() + ".OBJECT_MAPPER";
    }

    //
    // Simple statements
    //
    @Override
    public ExpressionStatement makeExpressionStatement(String text, Type type) {
        return new ExpressionStatement(text, type);
    }

    @Override
    public AssignmentStatement makeAssignmentStatement(String lhsNativeType, String lhs, String rhs, Type lhsType, String text) {
        return new AssignmentStatement(lhsNativeType, lhs, rhs, lhsType, text);
    }

    //
    // Compound statement
    //
    @Override
    public CompoundStatement makeCompoundStatement() {
        return new CompoundStatement();
    }

    @Override
    public String handleNativeKeywords(String name) {
        if (JAVA_KEYWORDS.contains(name)) {
            return name + "_";
        }
        return name;
    }
}
