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
package com.gs.dmn.feel.analysis.semantics;

import com.gs.dmn.context.DMNContext;
import com.gs.dmn.context.environment.Declaration;
import com.gs.dmn.el.analysis.semantics.type.Type;
import com.gs.dmn.feel.analysis.semantics.environment.StandardEnvironmentFactory;
import com.gs.dmn.feel.analysis.semantics.type.*;
import com.gs.dmn.feel.analysis.syntax.ast.expression.Expression;
import com.gs.dmn.feel.analysis.syntax.ast.expression.function.*;
import com.gs.dmn.feel.analysis.syntax.ast.expression.literal.ListLiteral;
import com.gs.dmn.feel.analysis.syntax.ast.expression.literal.StringLiteral;
import com.gs.dmn.runtime.DMNRuntimeException;
import com.gs.dmn.runtime.Pair;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;

import static com.gs.dmn.el.analysis.semantics.type.AnyType.ANY;
import static com.gs.dmn.feel.analysis.semantics.type.ListType.ANY_LIST;
import static com.gs.dmn.feel.lib.type.range.DefaultRangeLib.*;

public class FunctionInvocationUtils {
    static void deriveType(FunctionInvocation<Type> element, DMNContext context, String functionName) {
        DeclarationMatch declarationMatch = functionResolution(element, context, functionName);
        Declaration functionDeclaration = declarationMatch.getDeclaration();
        Type functionType = refineFunctionType(element, functionDeclaration);
        element.getFunction().setType(functionType);

        setInvocationType(element, functionType);
        element.getArguments().setArgumentConversions(declarationMatch.getParameterConversions());
        element.getArguments().setConvertedArgumentTypes(declarationMatch.getParameterTypes());
    }

    static void derivePathType(FunctionInvocation<Type> element, String functionName, Arguments<Type> arguments, Type originalFunctionType) {
        FunctionType functionType = (FunctionType) refineFunctionType(functionName, ((FunctionType) originalFunctionType).getParameters(), arguments, originalFunctionType);
        element.getFunction().setType(functionType);

        setInvocationType(element, functionType);
        ArgumentConversions<Type> argumentConversions;
        if (arguments instanceof NamedArguments) {
            argumentConversions = new NamedArgumentConversions<>(functionType.getParameters());
        } else {
            argumentConversions = new PositionalArgumentConversions<>(functionType.getParameterTypes());
        }
        arguments.setArgumentConversions(argumentConversions);
        arguments.setConvertedArgumentTypes(arguments.getSignature());
    }

    static Type refineFunctionType(FunctionInvocation<Type> element, Declaration functionDeclaration) {
        // Refine type for built-in functions
        Type originalFunctionType = functionDeclaration.getType();
        if (!(originalFunctionType instanceof BuiltinFunctionType)) {
            return originalFunctionType;
        }

        String functionName = functionDeclaration.getName();
        Arguments<Type> arguments = element.getArguments();
        List<FormalParameter<Type>> formalParameters = ((FunctionType) originalFunctionType).getParameters();
        return refineFunctionType(functionName, formalParameters, arguments, originalFunctionType);
    }

    static Type refineFunctionType(String functionName, List<FormalParameter<Type>> formalParameters, Arguments<Type> arguments, Type originalFunctionType) {
        if ("max".equals(functionName) || "min".equals(functionName)) {
            if (!formalParameters.isEmpty()) {
                FormalParameter<Type> formalParameter = formalParameters.get(0);
                String name = formalParameter.getName();
                if ("list".equals(name)) {
                    Type inputType = arguments.getArgumentType(0, "list");
                    if (inputType instanceof ListType) {
                        return StandardEnvironmentFactory.makeMaxMinBuiltInFunctionTypeForList(inputType);
                    }
                } else {
                    Type inputType = arguments.getArgumentType(0, "c1");
                    if (inputType instanceof ComparableDataType) {
                        return StandardEnvironmentFactory.makeMaxMinBuiltInFunctionTypeForSequence(inputType);
                    }
                }
            }
            return originalFunctionType;
        } else if("sublist".equals(functionName)) {
            Type listType = arguments.getArgumentType(0, "list");
            return StandardEnvironmentFactory.makeSublistBuiltInFunctionType(listType);
        } else if("append".equals(functionName)) {
            FormalParameter<Type> formalParameter = formalParameters.get(1);
            String name = formalParameter.getName();
            if ("item".equals(name)) {
                Type listType = arguments.getArgumentType(0, "list");
                Type itemType = arguments.getArgumentType(1, "item");
                return StandardEnvironmentFactory.makeAppendBuiltinFunctionType(listType, itemType);
            } else {
                Type listType = arguments.getArgumentType(0, "list");
                Type elementType = arguments.getArgumentType(1, "element");
                return StandardEnvironmentFactory.makeSignavioAppendBuiltinFunctionType(originalFunctionType, listType, elementType);
            }
        } else if("concatenate".equals(functionName)) {
            Type listType = arguments.getArgumentType(0, "list");
            return StandardEnvironmentFactory.makeConcatenateBuiltinFunctionType(listType);
        } else if("insert before".equals(functionName)) {
            Type listType = arguments.getArgumentType(0, "list");
            Type newItemType = arguments.getArgumentType(2, "newItem");
            return StandardEnvironmentFactory.makeInsertBeforeBuiltinFunctionType(listType, newItemType);
        } else if("remove".equals(functionName)) {
            FormalParameter<Type> formalParameter = formalParameters.get(1);
            String name = formalParameter.getName();
            Type listType = arguments.getArgumentType(0, "list");
            if ("position".equals(name)) {
                return StandardEnvironmentFactory.makeRemoveBuiltinFunctionType(listType);
            } else {
                Type elementType = arguments.getArgumentType(1, "element");
                return StandardEnvironmentFactory.makeSignavioRemoveBuiltinFunctionType(originalFunctionType, listType, elementType);
            }
        } else if("list replace".equals(functionName)) {
            Type listType = arguments.getArgumentType(0, "list");
            if (!(listType instanceof ListType)) {
                // Implicit conversion
                listType = new ListType(listType);
            }
            Expression<Type> secondParam = arguments.getArgument(1, "position");
            if (secondParam != null && arguments.getArgumentType(1, "position") instanceof NumberType) {
                return StandardEnvironmentFactory.makeListReplacePositionBuiltinFunctionType(listType);
            } else {
                Type functionType = arguments.getArgumentType(1, "match");
                return StandardEnvironmentFactory.makeListReplaceMatchBuiltinFunctionType(listType, functionType);
            }
        } else if("reverse".equals(functionName)) {
            Type listType = arguments.getArgumentType(0, "list");
            return StandardEnvironmentFactory.makeReverseBuiltinFunctionType(listType);
        } else if("index of".equals(functionName)) {
            Type listType = arguments.getArgumentType(0, "list");
            Type matchType = arguments.getArgumentType(1, "match");
            return StandardEnvironmentFactory.makeIndexOfBuiltinFunctionType(listType, matchType);
        } else if("distinct values".equals(functionName)) {
            Type listType = arguments.getArgumentType(0, "list");
            return StandardEnvironmentFactory.makeDistinctValuesBuiltinFunctionType(listType);
        } else if("union".equals(functionName)) {
            if (arguments.isEmpty()) {
                return StandardEnvironmentFactory.makeUnionBuiltinFunctionType(ANY_LIST);
            } else {
                Type listType = arguments.getArgumentType(0, "list");
                return StandardEnvironmentFactory.makeUnionBuiltinFunctionType(listType);
            }
        } else if("flatten".equals(functionName)) {
            Expression<Type> inputListParameter = arguments.getArgument(0, "list");
            Type elementType = nestedElementType(inputListParameter);
            return StandardEnvironmentFactory.makeFlattenBuiltinFunctionType(new ListType(elementType));
        } else if ("sort".equals(functionName)) {
            Type listType = arguments.getArgumentType(0, "list");
            Type functionType = arguments.getArgumentType(1, "function");
            return StandardEnvironmentFactory.makeSortBuiltinFunctionType(listType, functionType);
        } else if ("range".equals(functionName)) {
            Expression<Type> from = arguments.getArgument(0, "from");
            Type returnType = ANY;
            if (from instanceof StringLiteral) {
                String lexeme = ((StringLiteral<Type>) from).getLexeme();
                String fromStr = lexeme.substring(1, lexeme.length() - 1);
                returnType = inferEndpointType(fromStr);
            }
            return StandardEnvironmentFactory.makeRangeBuiltinFunctionType(returnType);
        } else if("appendAll".equals(functionName)) {
            Type list1Type = arguments.getArgumentType(0, "list1");
            return StandardEnvironmentFactory.makeSignavioAppendAllBuiltinFunctionType(originalFunctionType, list1Type);
        } else if("removeAll".equals(functionName)) {
            Type list1Type = arguments.getArgumentType(0, "list1");
            return StandardEnvironmentFactory.makeSignavioRemoveAllBuiltinFunctionType(originalFunctionType, list1Type);
        } else {
            return originalFunctionType;
        }
    }

    private static Type inferEndpointType(String fromStr) {
        Type returnType = ANY;
        String[] rangeParts = extractRangeParts(fromStr);
        String endpoint = rangeParts[1];
        if (StringUtils.isBlank(endpoint)) {
            endpoint = rangeParts[2];
        }
        endpoint = endpoint == null ? null : endpoint.trim().replace("\\\"", "\"");
        if (isStringRange(endpoint)) {
            returnType = StringType.STRING;
        } else if (isNumberRange(endpoint)) {
            returnType = NumberType.NUMBER;
        } else if (isDateRange(endpoint)) {
            returnType = DateType.DATE;
        } else if (isTimeRange(endpoint)) {
            returnType = TimeType.TIME;
        } else if (isDateTimeRange(endpoint)) {
            returnType = DateTimeType.DATE_AND_TIME;
        } else if (isYearsMonthsRange(endpoint)) {
            returnType = YearsAndMonthsDurationType.YEARS_AND_MONTHS_DURATION;
        } else if (isDaysTimeRange(endpoint)) {
            returnType = DaysAndTimeDurationType.DAYS_AND_TIME_DURATION;
        }
        return returnType;
    }


    private static Type nestedElementType(Expression<Type> expression) {
        List<Type> primitiveTypes = new ArrayList<>();
        collectPrimitiveTypes(expression, primitiveTypes);
        Type upperBound = null;
        for (Type type: primitiveTypes) {
            if (upperBound == null) {
                upperBound = type;
            } else {
                if (!com.gs.dmn.el.analysis.semantics.type.Type.conformsTo(type, upperBound)) {
                    if (com.gs.dmn.el.analysis.semantics.type.Type.conformsTo(upperBound, type)) {
                        upperBound = type;
                    } else {
                        upperBound = ANY;
                    }
                }
            }
        }
        if (upperBound == null) {
            upperBound = ANY;
        }
        return upperBound;
    }

    private static void collectPrimitiveTypes(Expression<Type> expression, List<Type> types) {
        if (expression instanceof ListLiteral) {
            List<Expression<Type>> expressionList = ((ListLiteral<Type>) expression).getExpressionList();
            for (Expression<Type> exp: expressionList) {
                collectPrimitiveTypes(exp, types);
            }
        } else {
            Type type = expression.getType();
            while (type instanceof ListType) {
                type = ((ListType) type).getElementType();
            }
            if (type != null) {
                types.add(type);
            }
        }
    }

    private static DeclarationMatch functionResolution(FunctionInvocation<Type> element, DMNContext context, String name) {
        ArgumentTypes<Type> argumentTypes = element.getArguments().getSignature();
        List<DeclarationMatch> functionMatches = findFunctionMatches(element, context, name, argumentTypes);
        if (functionMatches.isEmpty()) {
            throw new DMNRuntimeException(String.format("Cannot resolve function '%s(%s)'. No match found in element '%s'", name, argumentTypes, context.getElementName()));
        } else if (functionMatches.size() == 1) {
            return functionMatches.get(0);
        } else {
            throw new DMNRuntimeException(String.format("Cannot resolve function '%s(%s)'. Found %d matches %s in element '%s'", name, argumentTypes, functionMatches.size(), functionMatches, context.getElementName()));
        }
    }

    static void setInvocationType(FunctionInvocation<Type> element, Type functionType) {
        if (functionType instanceof FunctionType) {
            element.setType(((FunctionType) functionType).getReturnType());
        } else {
            throw new DMNRuntimeException(String.format("Expected function type for '%s'. Found '%s'", element.getFunction(), functionType));
        }
    }

    private static List<DeclarationMatch> findFunctionMatches(FunctionInvocation<Type> element, DMNContext context, String name, ArgumentTypes<Type> argumentTypes) {
        List<Declaration> declarations = context.lookupFunctionDeclaration(name);
        // Phase 1: Look for candidates without conversions
        List<DeclarationMatch> matches = new ArrayList<>();
        for (Declaration declaration : declarations) {
            FunctionType functionType = (FunctionType) declaration.getType();
            if (functionType.match(argumentTypes)) {
                // Exact match. no conversion required
                DeclarationMatch declarationMatch = makeDeclarationMatch(element, declaration);
                matches.add(declarationMatch);
                return matches;
            }
        }
        // Phase 2: Check for candidates after applying implicit conversions when types do not conform
        for (Declaration declaration : declarations) {
            FunctionType functionType = (FunctionType) declaration.getType();
            List<Pair<ArgumentTypes<Type>, ArgumentConversions<Type>>> candidates = functionType.matchCandidates(argumentTypes);
            for (Pair<ArgumentTypes<Type>, ArgumentConversions<Type>> candidate: candidates) {
                ArgumentTypes<Type> candidateArgumentTypes = candidate.getLeft();
                ArgumentConversions<Type> candidateArgumentConversions = candidate.getRight();
                if (element.getArguments() instanceof NamedArguments) {
                    // candidates are always positional
                    List<FormalParameter<Type>> formalParameters = functionType.getParameters();
                    ArgumentTypes<Type> matchArgumentTypes = NamedArgumentTypes.toNamedParameterTypes((PositionalArgumentTypes<Type>) candidateArgumentTypes, formalParameters);
                    NamedArgumentConversions<Type> matchParameterConversions = NamedArgumentConversions.toNamedParameterConversions((PositionalArgumentConversions<Type>) candidateArgumentConversions, formalParameters);
                    matches.add(makeDeclarationMatch(declaration, matchArgumentTypes, matchParameterConversions));
                } else {
                    matches.add(makeDeclarationMatch(declaration, candidateArgumentTypes, candidateArgumentConversions));
                }
            }
        }
        return matches;
    }

    private static DeclarationMatch makeDeclarationMatch(FunctionInvocation<Type> element, Declaration functionDeclaration) {
        FunctionType functionType = (FunctionType) functionDeclaration.getType();
        Arguments<Type> arguments = element.getArguments();
        ArgumentTypes<Type> newArgumentTypes = arguments.getSignature();
        if (arguments instanceof NamedArguments) {
            NamedArgumentConversions<Type> parameterConversions = new NamedArgumentConversions<>(functionType.getParameters());
            return makeDeclarationMatch(functionDeclaration, newArgumentTypes, parameterConversions);
        } else {
            PositionalArgumentConversions<Type> parameterConversions = new PositionalArgumentConversions<>(functionType.getParameterTypes());
            return makeDeclarationMatch(functionDeclaration, newArgumentTypes, parameterConversions);
        }
    }

    private static DeclarationMatch makeDeclarationMatch(Declaration declaration, ArgumentTypes<Type> newArgumentTypes, ArgumentConversions<Type> argumentConversions) {
        return new DeclarationMatch(declaration, newArgumentTypes, argumentConversions);
    }
}
