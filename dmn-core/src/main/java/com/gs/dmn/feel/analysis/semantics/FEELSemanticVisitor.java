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

import com.gs.dmn.ErrorFactory;
import com.gs.dmn.ModelCoordinates;
import com.gs.dmn.TypeReference;
import com.gs.dmn.ast.TDRGElement;
import com.gs.dmn.ast.TDefinitions;
import com.gs.dmn.context.DMNContext;
import com.gs.dmn.context.environment.Declaration;
import com.gs.dmn.context.environment.VariableDeclaration;
import com.gs.dmn.el.analysis.semantics.type.AnyType;
import com.gs.dmn.el.analysis.semantics.type.NullType;
import com.gs.dmn.el.analysis.semantics.type.Parameter;
import com.gs.dmn.el.analysis.semantics.type.Type;
import com.gs.dmn.error.LogAndThrowErrorHandler;
import com.gs.dmn.error.SemanticError;
import com.gs.dmn.feel.FEELConstants;
import com.gs.dmn.feel.OperatorDecisionTable;
import com.gs.dmn.feel.analysis.AbstractAnalysisVisitor;
import com.gs.dmn.feel.analysis.semantics.type.*;
import com.gs.dmn.feel.analysis.syntax.ast.Element;
import com.gs.dmn.feel.analysis.syntax.ast.expression.*;
import com.gs.dmn.feel.analysis.syntax.ast.expression.arithmetic.Addition;
import com.gs.dmn.feel.analysis.syntax.ast.expression.arithmetic.ArithmeticNegation;
import com.gs.dmn.feel.analysis.syntax.ast.expression.arithmetic.Exponentiation;
import com.gs.dmn.feel.analysis.syntax.ast.expression.arithmetic.Multiplication;
import com.gs.dmn.feel.analysis.syntax.ast.expression.comparison.BetweenExpression;
import com.gs.dmn.feel.analysis.syntax.ast.expression.comparison.InExpression;
import com.gs.dmn.feel.analysis.syntax.ast.expression.comparison.Relational;
import com.gs.dmn.feel.analysis.syntax.ast.expression.context.Context;
import com.gs.dmn.feel.analysis.syntax.ast.expression.context.ContextEntry;
import com.gs.dmn.feel.analysis.syntax.ast.expression.context.ContextEntryKey;
import com.gs.dmn.feel.analysis.syntax.ast.expression.function.*;
import com.gs.dmn.feel.analysis.syntax.ast.expression.literal.*;
import com.gs.dmn.feel.analysis.syntax.ast.expression.logic.Conjunction;
import com.gs.dmn.feel.analysis.syntax.ast.expression.logic.Disjunction;
import com.gs.dmn.feel.analysis.syntax.ast.expression.logic.LogicNegation;
import com.gs.dmn.feel.analysis.syntax.ast.expression.textual.*;
import com.gs.dmn.feel.analysis.syntax.ast.expression.type.*;
import com.gs.dmn.feel.analysis.syntax.ast.library.FunctionDeclaration;
import com.gs.dmn.feel.analysis.syntax.ast.library.Library;
import com.gs.dmn.feel.analysis.syntax.ast.test.*;
import com.gs.dmn.runtime.Pair;
import com.gs.dmn.transformation.basic.BasicDMNToNativeTransformer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static com.gs.dmn.feel.analysis.semantics.type.BooleanType.BOOLEAN;
import static com.gs.dmn.feel.analysis.semantics.type.NumberType.NUMBER;
import static com.gs.dmn.feel.analysis.syntax.ast.expression.textual.ForExpression.PARTIAL_PARAMETER_NAME;

public class FEELSemanticVisitor extends AbstractAnalysisVisitor<DMNContext, Element> {
    public FEELSemanticVisitor(BasicDMNToNativeTransformer<DMNContext> dmnTransformer) {
        super(dmnTransformer, new LogAndThrowErrorHandler(LOGGER));
    }

    //
    // Libraries
    //
    @Override
    public Element visit(Library element, DMNContext context) {
        // Visit children
        List<FunctionDeclaration> functions = element.getFunctions();
        functions.forEach(f -> f.accept(this, context));

        // Calculate declarations
        List<Declaration> decls = functions.stream().map(f -> makeLibraryFunctionDeclaration(f, context)).toList();
        element.getDeclarations().addAll(decls);

        return element;
    }

    private Declaration makeLibraryFunctionDeclaration(FunctionDeclaration decl, DMNContext context) {
        Type functionType = decl.getType();
        if (functionType instanceof LibraryFunctionType libraryFunctionType) {
            return this.environmentFactory.makeVariableDeclaration(decl.getName(), libraryFunctionType);
        } else {
            SemanticError error = makeDMNError(context, String.format("Expected library function type but found '%s' for '%s'", functionType, decl.getName()));
            handleError(error);
            return null;
        }
    }

    @Override
    public Element visit(FunctionDeclaration element, DMNContext context) {
        // Visit children
        element.getFormalParameters().forEach(fp -> fp.accept(this, context));
        element.getReturnTypeExpression().accept(this, context);

        // Set function type
        List<FormalParameter> formalParameters = element.getFormalParameters();
        Type returnType = element.getReturnTypeExpression().getType();
        Type type = new LibraryFunctionType(formalParameters, returnType);
        element.setType(type);

        return element;
    }

    //
    // Tests
    //
    @Override
    public Element visit(PositiveUnaryTests element, DMNContext context) {
        // Visit children
        List<PositiveUnaryTest> positiveUnaryTests = element.getPositiveUnaryTests();
        positiveUnaryTests.forEach(ut -> ut.accept(this, context));

        // Derive type
        List<Type> types = positiveUnaryTests.stream().map(Expression::getType).collect(Collectors.toList());
        element.setType(new TupleType(types));

        return element;
    }

    @Override
    public Element visit(NegatedPositiveUnaryTests element, DMNContext context) {
        // Visit children
        PositiveUnaryTests positiveUnaryTests = element.getPositiveUnaryTests();
        positiveUnaryTests.accept(this, context);

        // Derive type
        Type type = positiveUnaryTests.getType();
        element.setType(type);
        if (type instanceof TupleType) {
            for (Type child : ((TupleType) type).getTypes()) {
                if (child == BooleanType.BOOLEAN || child instanceof RangeType) {
                } else {
                    SemanticError error = makeELExpressionError(context, element, String.format("Operator '%s' cannot be applied to '%s'", "not", child));
                    handleError(error);
                    return null;
                }
            }
        }

        return element;
    }

    @Override
    public Element visit(Any element, DMNContext context) {
        // Derive type
        element.setType(BooleanType.BOOLEAN);

        return element;
    }

    @Override
    public Element visit(ExpressionTest element, DMNContext context) {
        // Visit children
        Expression expression = element.getExpression();
        expression.accept(this, context);

        // Derive type
        element.setType(BooleanType.BOOLEAN);

        return element;
    }

    @Override
    public Element visit(OperatorRange element, DMNContext context) {
        // Visit children
        Expression endpoint = element.getEndpoint();
        String operator = element.getOperator();
        endpoint.accept(this, context);

        // Derive type
        Type endpointType = endpoint.getType();
        if (context.isExpressionContext()) {
            element.setType(new RangeType(endpointType));
        } else {
            Type inputExpressionType = context.getInputExpressionType();
            element.setType(new RangeType(endpointType));
            // Check according to 7.3.2 UnaryTests Metamodel
            if (operator == null) {
                if (endpointType instanceof ListType && Type.sameSemanticDomain(inputExpressionType, ((ListType) endpointType).getElementType())) {
                    // Endpoint is a list - check contains
                    checkType(element, "=", inputExpressionType, ((ListType) endpointType).getElementType(), context);
                } else if (endpointType instanceof RangeType && Type.sameSemanticDomain(inputExpressionType, ((RangeType) endpointType).getRangeType())) {
                    // Endpoint is a range - check contains
                    checkType(element, "=", inputExpressionType, ((RangeType) endpointType).getRangeType(), context);
                } else {
                    // Endpoint is a value - check equality
                    checkType(element, "=", inputExpressionType, endpointType, context);
                }
            } else {
                // Endpoint has operator, unary test
                checkType(element, operator, inputExpressionType, endpointType, context);
            }
        }

        return element;
    }

    @Override
    public Element visit(EndpointsRange element, DMNContext context) {
        Expression start = element.getStart();
        Expression end = element.getEnd();
        if (start == null && end == null) {
            SemanticError error = makeELExpressionError(context, element, String.format("Illegal range, both endpoints are null in context of element '%s'", context.getElementName()));
            handleError(error);
            return null;
        }

        // Visit children
        if (start != null) {
            start.accept(this, context);
        }
        if (end != null) {
            end.accept(this, context);
        }

        // Derive type
        if (context.isExpressionContext()) {
            // Evaluate as expression
            Type endpointType = element.getEndpointType();
            element.setType(new RangeType(endpointType));
        } else {
            // Evaluate as test
            Type inputExpressionType = context.getInputExpressionType();
            Type endpointType = element.getEndpointType();
            element.setType(new RangeType(endpointType));
            // Involves relational operations
            checkType(element, "<", inputExpressionType, endpointType, context);
        }

        return element;
    }

    @Override
    public Element visit(ListTest element, DMNContext context) {
        // Visit children
        ListLiteral listLiteral = element.getListLiteral();

        // Calculate optimization
        if (listLiteral.allTestsAreEqualityTest()) {
            List<Expression> expressionList = listLiteral.getExpressionList();
            List<Expression> newListElements = expressionList.stream().map(e -> e instanceof OperatorRange ? ((OperatorRange) e).getEndpoint() : e).collect(Collectors.toList());
            ListLiteral newListLiteral = new ListLiteral(newListElements);
            newListLiteral.accept(this, context);

            element.setOptimizedListLiteral(newListLiteral);
        } else {
            listLiteral.accept(this, context);
        }

        // Derive type
        element.setType(BOOLEAN);
        Type inputExpressionType = context.getInputExpressionType();
        ListLiteral optimizedListLiteral = element.getOptimizedListLiteral();
        if (optimizedListLiteral != null) {
            // Optimisation
            Type optimizedListType = optimizedListLiteral.getType();
            Type optimizedListElementType = ((ListType) optimizedListType).getElementType();
            if (com.gs.dmn.el.analysis.semantics.type.Type.conformsTo(inputExpressionType, optimizedListType)) {
                // both are compatible lists
            } else if (com.gs.dmn.el.analysis.semantics.type.Type.conformsTo(inputExpressionType, optimizedListElementType)) {
                // input conforms to element in the list
            } else {
                SemanticError error = makeELExpressionError(context, element, String.format("Cannot compare '%s', '%s'", inputExpressionType, optimizedListType));
                handleError(error);
                return null;
            }
        } else {
            // test is list of ranges compatible with input
        }

        return element;
    }

    //
    // Textual expressions
    //
    @Override
    public Element visit(FunctionDefinition element, DMNContext context) {
        // Analyze parameters
        element.getFormalParameters().forEach(p -> ((FormalParameter)p).accept(this, context));

        // Analyze return type
        Type returnType = null;
        TypeExpression returnTypeExpression = element.getReturnTypeExpression();
        if (returnTypeExpression != null) {
            returnTypeExpression.accept(this, context);
            returnType = returnTypeExpression.getType();
        }

        // Make body environment
        DMNContext bodyContext = this.dmnTransformer.makeFunctionContext(element, context);

        // Analyze body
        Expression body = element.getBody();
        if (element.isStaticTyped()) {
            // Analyze body
            body.accept(this, bodyContext);
        }

        // Derive element type
        if (returnType == null) {
            if (element.isExternal()) {
                returnType = AnyType.ANY;
            } else {
                returnType = body.getType();
            }
        }
        FEELFunctionType type = new FEELFunctionType(element.getFormalParameters(), returnType, element.isExternal(), element);
        element.setType(type);

        return element;
    }

    @Override
    public Element visit(FormalParameter element, DMNContext context) {
        if (element.getType() == null) {
            TypeExpression typeExpression = element.getTypeExpression();
            if (typeExpression != null) {
                typeExpression.accept(this, context);
                element.setType(typeExpression.getType());
            }
        }
        return element;
    }

    @Override
    public Element visit(Context element, DMNContext context) {
        // Visit children
        DMNContext localContext = this.dmnTransformer.makeLocalContext(context);
        List<ContextEntry> entries = element.getEntries();
        entries.forEach(ce -> ce.accept(this, localContext));

        // Derive type
        ContextType type = new ContextType();
        entries.forEach(e -> type.addMember(e.getKey().getKey(), Collections.emptyList(), e.getExpression().getType()));
        element.setType(type);

        return element;
    }

    @Override
    public Element visit(ContextEntry element, DMNContext context) {
        // Visit children
        ContextEntryKey key = (ContextEntryKey) element.getKey().accept(this, context);
        Expression expression = (Expression) element.getExpression().accept(this, context);

        // Add declaration
        context.addDeclaration(this.environmentFactory.makeVariableDeclaration(key.getKey(), expression.getType()));

        return element;
    }

    @Override
    public Element visit(ContextEntryKey element, DMNContext context) {
        return element;
    }

    @Override
    public Element visit(ForExpression element, DMNContext context) {
        // Visit iterators
        List<Iterator> iterators = element.getIterators();
        DMNContext qParamsContext = visitIterators(element, context, iterators);

        // Visit body
        Type partialType = ListType.ANY_LIST;
        qParamsContext.addDeclaration(this.environmentFactory.makeVariableDeclaration(PARTIAL_PARAMETER_NAME, partialType));
        Expression body = element.getBody();
        body.accept(this, qParamsContext);

        // Derive type
        element.setType(new ListType(body.getType()));

        // Visit body with new context
        qParamsContext.updateVariableDeclaration(PARTIAL_PARAMETER_NAME, element.getType());
        body.accept(new UpdatePartialVisitor<>(element.getType(), this.errorHandler), qParamsContext);

        return element;
    }

    @Override
    public Element visit(Iterator element, DMNContext context) {
        // Visit children
        element.getDomain().accept(this, context);

        return element;
    }

    @Override
    public Element visit(ExpressionIteratorDomain element, DMNContext context) {
        // Visit children
        Expression expression = element.getExpression();
        expression.accept(this, context);

        // Derive type
        element.setType(expression.getType());

        return element;
    }

    @Override
    public Element visit(RangeIteratorDomain element, DMNContext context) {
        // Visit children
        Expression start = element.getStart();
        start.accept(this, context);
        element.getEnd().accept(this, context);

        // Derive type
        element.setType(new RangeType(start.getType()));

        return element;
    }

    @Override
    public Element visit(IfExpression element, DMNContext context) {
        // Visit children
        Expression condition = element.getCondition();
        condition.accept(this, context);
        Expression thenExpression = element.getThenExpression();
        thenExpression.accept(this, context);
        Expression elseExpression = element.getElseExpression();
        elseExpression.accept(this, context);

        // Derive type
        Type conditionType = condition.getType();
        Type thenType = thenExpression.getType();
        Type elseType = elseExpression.getType();
        if (conditionType != BOOLEAN) {
            SemanticError error = makeELExpressionError(context, element, String.format("Condition type must be boolean, found '%s' instead,", conditionType));
            handleError(error);
            return null;
        } else if (com.gs.dmn.el.analysis.semantics.type.Type.isNullType(thenType) && com.gs.dmn.el.analysis.semantics.type.Type.isNullType(elseType)) {
            TDRGElement dmnElement = context.getElement();
            TDefinitions definitions = this.dmnModelRepository.getModel(dmnElement);
            SemanticError error = makeELExpressionError(context, element, ErrorFactory.makeIfError(new ModelCoordinates(definitions, dmnElement), thenType, elseType).getErrorMessage());
            handleError(error);
            return null;
        } else if (com.gs.dmn.el.analysis.semantics.type.Type.isNullType(thenType)) {
            element.setType(elseType);
        } else if (com.gs.dmn.el.analysis.semantics.type.Type.isNullType(elseType)) {
            element.setType(thenType);
        } else {
            if (com.gs.dmn.el.analysis.semantics.type.Type.conformsTo(thenType, elseType)) {
                element.setType(elseType);
            } else if (com.gs.dmn.el.analysis.semantics.type.Type.conformsTo(elseType, thenType)) {
                element.setType(thenType);
            } else {
                SemanticError error = makeELExpressionError(context, element, String.format("Types of then and else branches are incompatible, found '%s' and '%s',", thenType, elseType));
                handleError(error);
                return null;
            }
        }

        return element;
    }

    @Override
    public Element visit(QuantifiedExpression element, DMNContext context) {
        // Visit iterators
        List<Iterator> iterators = element.getIterators();
        DMNContext qParamsContext = visitIterators(element, context, iterators);

        // Visit body
        Expression body = element.getBody();
        body.accept(this, qParamsContext);

        // Derive type
        element.setType(body.getType());

        return element;
    }

    @Override
    public Element visit(FilterExpression element, DMNContext context) {
        // analyse source
        Expression source = element.getSource();
        source.accept(this, context);

        // transform filter (add missing 'item' in front of members)
        Expression filter = transformFilter(source, element.getFilter(), FilterExpression.FILTER_PARAMETER_NAME, context);
        element.setFilter(filter);

        // analyse filter
        DMNContext filterContext = this.dmnTransformer.makeFilterContext(element, FilterExpression.FILTER_PARAMETER_NAME, context);
        element.getFilter().accept(this, filterContext);

        // derive type
        Type sourceType = source.getType();
        Type filterType = filter.getType();
        if (sourceType instanceof ListType) {
            if (filterType == NUMBER) {
                element.setType(((ListType) sourceType).getElementType());
            } else if (filterType == BOOLEAN) {
                element.setType(sourceType);
            } else {
                SemanticError error = makeELExpressionError(context, element, String.format("Cannot resolve type for '%s'", element));
                handleError(error);
            }
        } else {
            if (filterType == NUMBER) {
                element.setType(sourceType);
            } else if (filterType == BOOLEAN) {
                element.setType(new ListType(sourceType));
            } else {
                SemanticError error = makeELExpressionError(context, element, String.format("Cannot resolve type for '%s'", element));
                handleError(error);
            }
        }

        return element;
    }

    private Expression transformFilter(Expression source, Expression filter, String filterVariableName, DMNContext context) {
        Type elementType = source.getType();
        if (elementType instanceof ListType) {
            elementType = ((ListType) elementType).getElementType();
        }
        return (Expression) filter.accept(new AddItemFilterVisitor<>(filterVariableName, elementType, this.errorHandler), context);
    }

    @Override
    public Element visit(InstanceOfExpression element, DMNContext context) {
        // Visit children
        element.getLeftOperand().accept(this, context);
        element.getRightOperand().accept(this, context);

        // Derive type
        element.setType(BOOLEAN);

        return element;
    }

    //
    // Expressions
    //
    @Override
    public Element visit(ExpressionList element, DMNContext context) {
        // Visit children
        List<Expression> expressionList = element.getExpressionList();
        expressionList.forEach(e -> e.accept(this, context));

        // Derive type
        List<Type> types = expressionList.stream().map(Expression::getType).collect(Collectors.toList());
        element.setType(new TupleType(types));

        return element;
    }

    //
    // Logic expressions
    //
    @Override
    public Element visit(Conjunction element, DMNContext context) {
        // Visit children
        element.getLeftOperand().accept(this, context);
        element.getRightOperand().accept(this, context);

        // Derive type
        // Not need to check the operand types. or, and, not are total functions
        element.setType(BOOLEAN);

        return element;
    }

    @Override
    public Element visit(Disjunction element, DMNContext context) {
        // Visit children
        element.getLeftOperand().accept(this, context);
        element.getRightOperand().accept(this, context);

        // Derive type
        // Not need to check the operand types. or, and, not are total functions
        element.setType(BOOLEAN);

        return element;
    }

    @Override
    public Element visit(LogicNegation element, DMNContext context) {
        // Visit children
        element.getLeftOperand().accept(this, context);

        // Derive type
        // Not need to check the operand types. or, and, not are total functions
        element.setType(BOOLEAN);

        return element;
    }

    //
    // Comparison expressions
    //
    @Override
    public Element visit(Relational element, DMNContext context) {
        // Visit children
        Expression leftOperand = element.getLeftOperand();
        leftOperand.accept(this, context);
        Expression rightOperand = element.getRightOperand();
        rightOperand.accept(this, context);
        String operator = element.getOperator();

        // Derive type
        element.setType(BOOLEAN);
        checkType(element, operator, leftOperand.getType(), rightOperand.getType(), context);

        return element;
    }

    @Override
    public Element visit(BetweenExpression element, DMNContext context) {
        // Visit children
        Expression value = element.getValue();
        value.accept(this, context);
        Expression leftEndpoint = element.getLeftEndpoint();
        leftEndpoint.accept(this, context);
        Expression rightEndpoint = element.getRightEndpoint();
        rightEndpoint.accept(this, context);

        // Derive type
        element.setType(BOOLEAN);
        checkType(element, ">=", value.getType(), leftEndpoint.getType(), context);
        checkType(element, "<=", value.getType(), rightEndpoint.getType(), context);

        return element;
    }

    @Override
    public Element visit(InExpression element, DMNContext parentContext) {
        // Visit children
        Expression value = element.getValue();
        value.accept(this, parentContext);

        // Visit tests with value type injected in scope
        DMNContext testContext = parentContext.isTestContext() ? parentContext : this.dmnTransformer.makeUnaryTestContext(value, parentContext);
        element.getTests().forEach(t -> t.accept(this, testContext));

        // Derive type
        element.setType(BOOLEAN);

        return element;
    }

    //
    // Arithmetic expressions
    //
    @Override
    public Element visit(Addition element, DMNContext context) {
        // Visit children
        Expression leftOperand = element.getLeftOperand();
        leftOperand.accept(this, context);
        Expression rightOperand = element.getRightOperand();
        rightOperand.accept(this, context);

        // Derive type
        element.setType(NUMBER);
        checkType(element, element.getOperator(), leftOperand.getType(), rightOperand.getType(), context);

        return element;
    }

    @Override
    public Element visit(Multiplication element, DMNContext context) {
        // Visit children
        Expression leftOperand = element.getLeftOperand();
        leftOperand.accept(this, context);
        Expression rightOperand = element.getRightOperand();
        rightOperand.accept(this, context);

        // Derive type
        element.setType(NUMBER);
        checkType(element, element.getOperator(), leftOperand.getType(), rightOperand.getType(), context);

        return element;
    }

    @Override
    public Element visit(Exponentiation element, DMNContext context) {
        // Visit children
        Expression leftOperand = element.getLeftOperand();
        leftOperand.accept(this, context);
        Expression rightOperand = element.getRightOperand();
        rightOperand.accept(this, context);

        // Derive type
        element.setType(NUMBER);
        checkType(element, element.getOperator(), leftOperand.getType(), rightOperand.getType(), context);

        return element;
    }

    @Override
    public Element visit(ArithmeticNegation element, DMNContext context) {
        // Visit children
        element.getLeftOperand().accept(this, context);

        // Derive type
        Type type = element.getLeftOperand().getType();
        if (type != NUMBER && !(type instanceof DurationType)) {
            SemanticError error = makeELExpressionError(context, element, String.format("Operator '%s' cannot be applied to '%s'", element.getOperator(), type));
            handleError(error);
        }

        // Derive type
        element.setType(type);
        return element;
    }

    //
    // Postfix expressions
    //
    @Override
    public Element visit(PathExpression element, DMNContext context) {
        // Visit children
        Expression source = element.getSource();
        source.accept(this, context);

        // Derive type
        Type sourceType = source.getType();
        Type type = navigationType(sourceType, element.getMember());
        element.setType(type);

        return element;
    }

    @Override
    public Element visit(FunctionInvocation element, DMNContext context) {
        // Visit children
        Expression function = element.getFunction();
        Arguments arguments = element.getArguments();
        if (function instanceof Name && "sort".equals(((Name) function).getName())) {
            visitSortParameters(element, context, arguments);
        } else if (function instanceof Name && "list replace".equals(((Name) function).getName())) {
            visitListReplaceParameters(element, context, arguments);
        } else {
            arguments.accept(this, context);
        }
        function.accept(this, context);

        // Derive type
        inferMissingTypesInFEELFunction(element.getFunction(), element.getArguments(), context);
        if (function instanceof Name) {
            String functionName = ((Name) function).getName();
            FunctionInvocationUtils.deriveType(element, context, functionName);
        } else if (function instanceof QualifiedName && ((QualifiedName) function).getNames().size() == 1) {
            String functionName = ((QualifiedName) function).getQualifiedName();
            FunctionInvocationUtils.deriveType(element, context, functionName);
        } else if (function instanceof PathExpression) {
            String functionName = ((PathExpression) function).getMember();
            FunctionInvocationUtils.derivePathType(element, functionName, arguments, element.getFunction().getType());
        } else {
            FunctionType functionType = (FunctionType) function.getType();

            FunctionInvocationUtils.setInvocationType(element, functionType);
            ArgumentConversions argumentConversions;
            if (arguments instanceof NamedArguments) {
                argumentConversions = new NamedArgumentConversions(functionType.getParameters());
            } else {
                argumentConversions = new PositionalArgumentConversions(functionType.getParameterTypes());
            }
            arguments.setArgumentConversions(argumentConversions);
        }

        return element;
    }

    private void visitSortParameters(FunctionInvocation element, DMNContext context, Arguments arguments) {
        boolean success = false;
        if (arguments.getSignature().size() == 2) {
            Expression listExpression = arguments.getArgument(0, "list");
            Expression lambdaExpression = arguments.getArgument(1, "function");
            listExpression.accept(this, context);
            Type listType = listExpression.getType();
            if (listType instanceof ListType) {
                Type elementType = ((ListType) listType).getElementType();
                if (lambdaExpression instanceof FunctionDefinition) {
                    List<Parameter> formalParameters = ((FunctionDefinition) lambdaExpression).getFormalParameters();
                    formalParameters.forEach(p -> p.setType(elementType));
                    success = true;
                } else if (lambdaExpression instanceof Name) {
                    Declaration declaration = context.lookupVariableDeclaration(((Name) lambdaExpression).getName());
                    Type type = declaration.getType();
                    if (type instanceof FunctionType && !(type instanceof BuiltinFunctionType)) {
                        List<Parameter> formalParameters = ((FunctionType) type).getParameters();
                        formalParameters.forEach(p -> p.setType(elementType));
                        success = true;
                    }
                }
            }
            lambdaExpression.accept(this, context);
        }
        if (!success) {
            SemanticError error = makeELExpressionError(context, element, String.format("Cannot infer parameter type for lambda in sort call '%s'", element));
            handleError(error);
        }
    }

    private void visitListReplaceParameters(FunctionInvocation element, DMNContext context, Arguments arguments) {
        ArgumentTypes signature = arguments.getSignature();
        if (signature.size() == 3) {
            Expression listExpression = arguments.getArgument(0, "list");
            Expression secondArgument;
            boolean hasMatch = false;
            if (arguments instanceof PositionalArguments) {
                secondArgument = arguments.getArgument(1, "position");
            } else {
                secondArgument = arguments.getArgument(1, "position");
                if (secondArgument == null) {
                    hasMatch = true;
                    secondArgument = arguments.getArgument(1, "match");
                }
            }
            Expression newItemExpression = arguments.getArgument(2, "newItem");
            listExpression.accept(this, context);
            Type listType = listExpression.getType();
            if (listType instanceof ListType) {
                Type elementType = ((ListType) listType).getElementType();
                if (secondArgument instanceof FunctionDefinition) {
                    List<Parameter> formalParameters = ((FunctionDefinition) secondArgument).getFormalParameters();
                    formalParameters.forEach(p -> p.setType(elementType));
                } else if (secondArgument instanceof Name) {
                    Declaration declaration = context.lookupVariableDeclaration(((Name) secondArgument).getName());
                    Type type = declaration.getType();
                    if (type instanceof FunctionType && !(type instanceof BuiltinFunctionType)) {
                        List<Parameter> formalParameters = ((FunctionType) type).getParameters();
                        formalParameters.forEach(p -> p.setType(elementType));
                    }
                }
            }
            secondArgument.accept(this, context);
            // Check type for named parameters invocation
            Type secondParameterType = secondArgument.getType();
            if (hasMatch && secondParameterType == NUMBER) {
                SemanticError error = makeELExpressionError(context, element, String.format("Argument 'match' must be a function, found '%s'", secondParameterType));
                handleError(error);
            }
            // Check cardinality and return type of 'match' parameter
            if (secondParameterType instanceof FunctionType) {
                List<Parameter> matchSignature = ((FunctionType) secondParameterType).getParameters();
                if (matchSignature.size() != 2) {
                    SemanticError error = makeELExpressionError(context, element, String.format("Argument 'match' should have 2 parameters, found '%s'", matchSignature.size()));
                    handleError(error);
                }
                Type returnType = ((FunctionType) secondParameterType).getReturnType();
                if (returnType != BOOLEAN) {
                    SemanticError error = makeELExpressionError(context, element, String.format("Argument 'match' should return boolean, found '%s'", returnType));
                    handleError(error);
                }
            }
            newItemExpression.accept(this, context);
        } else {
            SemanticError error = makeELExpressionError(context, element, String.format("Expecting 3 arguments found '%s'", signature.size()));
            handleError(error);
        }
    }

    private void inferMissingTypesInFEELFunction(Expression function, Arguments arguments, DMNContext context) {
        Type functionType = function.getType();
        if (functionType instanceof FEELFunctionType feelFunctionType) {
            if (!feelFunctionType.isFullySpecified()) {
                // Bind names to types in function type
                bindNameToTypes(feelFunctionType.getParameters(), arguments);

                // Process function definition
                FunctionDefinition functionDefinition = feelFunctionType.getFunctionDefinition();
                if (functionDefinition != null) {
                    // Bind names to types in function definition
                    bindNameToTypes(functionDefinition.getFormalParameters(), arguments);

                    // Set return type
                    functionDefinition.accept(this, context);
                    Type returnType = feelFunctionType.getReturnType();
                    if (com.gs.dmn.el.analysis.semantics.type.Type.isNullOrAny(returnType)) {
                        Type newReturnType = functionDefinition.getReturnType();
                        feelFunctionType.setReturnType(newReturnType);
                    }
                }
            }
        }
    }

    private void bindNameToTypes(List<Parameter> parameters, Arguments arguments) {
        if (arguments instanceof NamedArguments) {
            for (Parameter p : parameters) {
                Type type = p.getType();
                if (com.gs.dmn.el.analysis.semantics.type.Type.isNullOrAny(type)) {
                    Type newType = ((NamedArguments) arguments).getArguments().get(p.getName()).getType();
                    p.setType(newType);
                }
            }
        } else if (arguments instanceof PositionalArguments) {
            for (int i = 0; i < parameters.size(); i++) {
                Parameter p = parameters.get(i);
                Type type = p.getType();
                if (com.gs.dmn.el.analysis.semantics.type.Type.isNullOrAny(type)) {
                    Type newType = ((PositionalArguments) arguments).getArguments().get(i).getType();
                    p.setType(newType);
                }
            }
        }
    }

    @Override
    public Element visit(NamedArguments element, DMNContext context) {
        // Visit children
        element.getArguments().values().forEach(p -> p.accept(this, context));

        return element;
    }

    @Override
    public Element visit(PositionalArguments element, DMNContext context) {
        // Visit children
        element.getArguments().forEach(p -> p.accept(this, context));

        return element;
    }

    //
    // Primary expressions
    //
    @Override
    public Element visit(BooleanLiteral element, DMNContext context) {
        // Derive type
        element.setType(BOOLEAN);

        return element;
    }

    @Override
    public Element visit(DateTimeLiteral element, DMNContext context) {
        String conversionFunction = element.getConversionFunction();
        // Derive type
        if (DateType.DATE.hasConversionFunction(conversionFunction)) {
            element.setType(DateType.DATE);
        } else if (TimeType.TIME.hasConversionFunction(conversionFunction)) {
            element.setType(TimeType.TIME);
        } else if (DateTimeType.DATE_AND_TIME.hasConversionFunction(conversionFunction)) {
            element.setType(DateTimeType.DATE_AND_TIME);
        } else if (FEELConstants.DURATION_LITERAL_FUNCTION_NAME.equals(conversionFunction)) {
            if (element.isYearsAndMonthsDuration(element.getLexeme())) {
                element.setType(YearsAndMonthsDurationType.YEARS_AND_MONTHS_DURATION);
            } else if (element.isDaysAndTimeDuration(element.getLexeme())) {
                element.setType(DaysAndTimeDurationType.DAYS_AND_TIME_DURATION);
            } else {
                SemanticError error = makeELExpressionError(context, element, String.format("Date time literal '%s(%s) is not supported", conversionFunction, element.getLexeme()));
                handleError(error);
                return null;
            }
        } else {
            SemanticError error = makeELExpressionError(context, element, String.format("Date time literal '%s(%s)' is not supported", conversionFunction, element.getLexeme()));
            handleError(error);
            return null;
        }

        return element;
    }

    @Override
    public Element visit(NullLiteral element, DMNContext context) {
        // Derive type
        element.setType(NullType.NULL);

        return element;
    }

    @Override
    public Element visit(NumericLiteral element, DMNContext context) {
        // Derive type
        element.setType(NUMBER);

        return element;
    }

    @Override
    public Element visit(StringLiteral element, DMNContext context) {
        // Derive type
        element.setType(StringType.STRING);

        return element;
    }

    @Override
    public Element visit(ListLiteral element, DMNContext context) {
        // Visit children
        List<Expression> expressionList = element.getExpressionList();
        expressionList.forEach(e -> e.accept(this, context));

        // Derive type
        if (expressionList.isEmpty()) {
            // conforms to any other list
            element.setType(ListType.EMPTY_LIST);
        } else {
            checkListElementTypes(element);
        }

        return element;
    }

    private void checkListElementTypes(ListLiteral element) {
        List<Type> types = element.getExpressionList().stream().map(Expression::getType).toList();
        // Find root type if possible
        if (types.isEmpty()) {
            element.setType(ListType.ANY_LIST);
        } else {
            Type rooType = types.get(0);
            for (int i = 1; i < types.size(); i++) {
                Type type = types.get(i);
                if (com.gs.dmn.el.analysis.semantics.type.Type.conformsTo(type, rooType)) {
                } else if (com.gs.dmn.el.analysis.semantics.type.Type.conformsTo(rooType, type)) {
                    rooType = type;
                } else {
                    rooType = null;
                    break;
                }
            }
            if (rooType == null) {
                element.setType(ListType.ANY_LIST);
            } else {
                element.setType(new ListType(rooType));
            }
        }
    }

    @Override
    public Element visit(QualifiedName element, DMNContext context) {
        // Derive type
        List<String> names = element.getNames();
        if (names == null || names.isEmpty()) {
            SemanticError error = makeELExpressionError(context, element, "Illegal qualified name.");
            handleError(error);
            return null;
        } else if (names.size() == 1) {
            deriveType(element, context);
            return element;
        } else {
            VariableDeclaration source = (VariableDeclaration) context.lookupVariableDeclaration(names.get(0));
            Type sourceType = source.getType();
            for (int i = 1; i < names.size(); i++) {
                String member = names.get(i);
                sourceType = navigationType(sourceType, member);
            }
            element.setType(sourceType);
        }

        return element;
    }

    private void deriveType(QualifiedName element, DMNContext context) {
        deriveType(element, context, element.getName());
    }

    @Override
    public Element visit(Name element, DMNContext context) {
        deriveType(element, context, element.getName());
        return element;
    }

    private void deriveType(NamedExpression element, DMNContext context, String name) {
        // Lookup for variables
        Declaration declaration = context.lookupVariableDeclaration(name);
        if (declaration instanceof VariableDeclaration) {
            Type type = declaration.getType();
            element.setType(type);
            return;
        }
        // Lookup for functions
        List<Declaration> declarations = context.lookupFunctionDeclaration(name);
        if (declarations != null && !declarations.isEmpty()) {
            Type type;
            if (declarations.size() == 1) {
                declaration = declarations.get(0);
                type = declaration.getType();
            } else {
                type = new BuiltinOverloadedFunctionType(declarations);
            }
            element.setType(type);
            return;
        }
        if (this.dmnTransformer.isStrongTyping()) {
            SemanticError error = makeELExpressionError(context, element, String.format("Cannot find declaration for '%s'", name));
            handleError(error);
        }
    }

    //
    // Type expressions
    //

    @Override
    public Element visit(NamedTypeExpression element, DMNContext context) {
        // Derive type
        TDefinitions model = null;
        if (context != null && context.getElement() != null) {
            model = this.dmnModelRepository.getModel(context.getElement());
        }
        TypeReference typeRef = TypeReference.toTypeReference(model, element.getQualifiedName());
        element.setType(this.dmnTransformer.toFEELType(model, typeRef));
        return element;
    }

    @Override
    public Element visit(ContextTypeExpression element, DMNContext context) {
        // Derive type
        ContextType contextType = new ContextType();
        for (Pair<String, TypeExpression> member : element.getMembers()) {
            member.getRight().accept(this, context);
            contextType.addMember(member.getLeft(), new ArrayList<>(), member.getRight().getType());
        }
        element.setType(contextType);
        return element;
    }

    @Override
    public Element visit(RangeTypeExpression element, DMNContext context) {
        // Visit children
        element.getElementTypeExpression().accept(this, context);

        // Derive type
        element.setType(new RangeType(element.getElementTypeExpression().getType()));

        return element;
    }

    @Override
    public Element visit(FunctionTypeExpression element, DMNContext context) {
        // Visit children
        element.getParameters().forEach(e -> e.accept(this, context));
        element.getReturnType().accept(this, context);

        // Derive type
        List<Parameter> parameters = element.getParameters().stream().map(e -> new FormalParameter(null, e.getType())).collect(Collectors.toList());
        Type returnType = element.getReturnType().getType();
        FunctionType functionType = new FEELFunctionType(parameters, returnType, false);
        element.setType(functionType);
        return element;
    }

    @Override
    public Element visit(ListTypeExpression element, DMNContext context) {
        // Visit children
        element.getElementTypeExpression().accept(this, context);

        // Derive type
        element.setType(new ListType(element.getElementTypeExpression().getType()));

        return element;
    }

    private DMNContext visitIterators(final Expression element, DMNContext context, List<Iterator> iterators) {
        FEELSemanticVisitor visitor = this;
        DMNContext qContext = this.dmnTransformer.makeIteratorContext(context);
        iterators.forEach(it -> {
            it.accept(visitor, qContext);
            String itName = it.getName();
            IteratorDomain domain = it.getDomain();
            Type domainType = domain.getType();
            Type itType = null;
            SemanticError error = makeELExpressionError(context, element, String.format("Type '%s' is not supported for iteration domains", domainType));
            if (element instanceof QuantifiedExpression) {
                if (domain instanceof ExpressionIteratorDomain && domainType instanceof ListType) {
                    itType = ((ListType) domainType).getElementType();
                } else {
                    handleError(error);
                }
            } else if (element instanceof ForExpression) {
                if (domain instanceof ExpressionIteratorDomain && domainType instanceof ListType) {
                    itType = ((ListType) domainType).getElementType();
                } else if (domain instanceof RangeIteratorDomain && domainType instanceof RangeType && isValidForIterationDomainType(((RangeType) domainType).getRangeType())) {
                    itType = ((RangeType) domainType).getRangeType();
                } else {
                    handleError(error);
                }
            } else {
                handleError(error);
            }
            qContext.addDeclaration(this.environmentFactory.makeVariableDeclaration(itName, itType));
        });
        return qContext;
    }

    protected void checkType(Expression element, String operator, Type leftOperandType, Type rightOperandType, DMNContext context) {
        SemanticError error = makeELExpressionError(context, element, String.format("Operator '%s' cannot be applied to '%s', '%s'", operator, leftOperandType, rightOperandType));
        try {
            Type resultType = OperatorDecisionTable.resultType(operator, normalize(leftOperandType), normalize(rightOperandType));
            if (resultType != null) {
                element.setType(resultType);
            } else {
                handleError(error);
            }
        } catch (Exception e) {
            handleError(error, e);
        }
    }

    private Type normalize(Type type) {
        return type;
    }

    public Type memberType(Type sourceType, String member) {
        Type memberType = AnyType.ANY;
        if (sourceType instanceof ItemDefinitionType) {
            memberType = ((ItemDefinitionType) sourceType).getMemberType(member);
        } else if (sourceType instanceof ContextType) {
            memberType = ((ContextType) sourceType).getMemberType(member);
        } else if (sourceType instanceof DateType) {
            memberType = DateType.getMemberType(member);
        } else if (sourceType instanceof TimeType) {
            memberType = TimeType.getMemberType(member);
        } else if (sourceType instanceof DateTimeType) {
            memberType = DateTimeType.getMemberType(member);
        } else if (sourceType instanceof DurationType) {
            memberType = DurationType.getMemberType(sourceType, member);
        } else if (sourceType instanceof RangeType) {
            memberType = ((RangeType) sourceType).getMemberType(member);
        }
        return memberType;
    }

    public Type navigationType(Type sourceType, String member) {
        Type type;
        if (sourceType instanceof ListType) {
            Type memberType = memberType(((ListType) sourceType).getElementType(), member);
            type = new ListType(memberType);
        } else {
            type = memberType(sourceType, member);
        }
        return type;
    }
}
