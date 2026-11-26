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
package com.gs.dmn.feel.analysis.syntax.ast.visitor;

import com.gs.dmn.error.ErrorHandler;
import com.gs.dmn.feel.analysis.syntax.ast.ASTFactory;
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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class CloneVisitor<C> extends AbstractVisitor<C, Element> {
    private final ASTFactory<C> astFactory;

    public CloneVisitor(ErrorHandler errorHandler) {
        super(errorHandler);
        this.astFactory = new ASTFactory<>();
    }

    //
    // Libraries
    //
    @Override
    public Element visit(Library element, C context) {
        if (element == null) {
            return null;
        }

        List<FunctionDeclaration> functions = element.getFunctions().stream().map(f -> (FunctionDeclaration) f.accept(this, context)).collect(Collectors.toList());
        return new Library(element.getNamespace(), element.getName(), functions);
    }

    @Override
    public Element visit(FunctionDeclaration element, C context) {
        if (element == null) {
            return null;
        }

        List<FormalParameter> parameters = element.getFormalParameters().stream().map(p -> (FormalParameter) p.accept(this, context)).collect(Collectors.toList());
        TypeExpression returnType = element.getReturnTypeExpression() == null ? null : (TypeExpression) element.getReturnTypeExpression().accept(this, context);
        return this.astFactory.toFunctionDeclaration(element.getName(), parameters, returnType);
    }

    //
    // Tests
    //
    @Override
    public Element visit(PositiveUnaryTests element, C context) {
        if (element == null) {
            return null;
        }

        List<Expression> putList = element.getPositiveUnaryTests().stream().map(ut -> (Expression) ut.accept(this, context)).collect(Collectors.toList());
        return this.astFactory.toPositiveUnaryTests(putList);
    }

    @Override
    public Element visit(NegatedPositiveUnaryTests element, C context) {
        if (element == null) {
            return null;
        }

        PositiveUnaryTests puts = element.getPositiveUnaryTests() == null ? null : (PositiveUnaryTests) element.getPositiveUnaryTests().accept(this, context);
        return this.astFactory.toNegatedUnaryTests(puts);
    }

    @Override
    public Element visit(Any element, C context) {
        return element;
    }

    @Override
    public Element visit(ExpressionTest element, C context) {
        if (element == null) {
            return null;
        }

        Expression expression = element.getExpression() == null ? null : (Expression) element.getExpression().accept(this, context);
        return this.astFactory.toExpressionTest(expression);
    }

    @Override
    public Element visit(OperatorRange element, C context) {
        if (element == null) {
            return null;
        }

        Expression endpoint = element.getEndpoint() == null ? null : (Expression) element.getEndpoint().accept(this, context);
        return this.astFactory.toOperatorRange(element.getOperator(), endpoint);
    }

    @Override
    public Element visit(EndpointsRange element, C context) {
        if (element == null) {
            return null;
        }

        Expression start = element.getStart() == null ? null : (Expression) element.getStart().accept(this, context);
        Expression end = element.getEnd() == null ? null : (Expression) element.getEnd().accept(this, context);
        return this.astFactory.toEndpointsRange(par(element.isOpenStart()), start, par(element.isOpenEnd()), end);
    }

    private String par(boolean isOpen) {
        return isOpen ? "(" : "]";
    }

    @Override
    public Element visit(ListTest element, C context) {
        if (element == null) {
            return null;
        }

        ListLiteral listLiteral = element.getListLiteral() == null ? null : (ListLiteral) element.getListLiteral().accept(this, context);
        return this.astFactory.toListTest(listLiteral == null ? null : listLiteral.getExpressionList());
    }

    //
    // Textual expressions
    //
    @Override
    public Element visit(FunctionDefinition element, C context) {
        return element;
    }

    @Override
    public Element visit(FormalParameter element, C context) {
        return element;
    }

    @Override
    public Element visit(Context element, C context) {
        if (element == null) {
            return null;
        }

        List<ContextEntry> entries = element.getEntries().stream().map(ce -> (ContextEntry) ce.accept(this, context)).collect(Collectors.toList());
        return this.astFactory.toContext(entries);
    }

    @Override
    public Element visit(ContextEntry element, C context) {
        if (element == null) {
            return null;
        }

        ContextEntryKey key = element.getKey() == null ? null : (ContextEntryKey) element.getKey().accept(this, context);
        Expression expression = element.getExpression() == null ? null : (Expression) element.getExpression().accept(this, context);
        return this.astFactory.toContextEntry(key, expression);
    }

    @Override
    public Element visit(ContextEntryKey element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toContextEntryKey(element.getKey());
    }

    @Override
    public Element visit(ForExpression element, C context) {
        if (element == null) {
            return null;
        }

        List<Iterator> iterators = element.getIterators().stream().map(it -> (Iterator) it.accept(this, context)).collect(Collectors.toList());
        Expression body = element.getBody() == null ? null : (Expression) element.getBody().accept(this, context);
        return this.astFactory.toForExpression(iterators, body);
    }

    @Override
    public Element visit(Iterator element, C context) {
        if (element == null) {
            return null;
        }

        IteratorDomain domain = element.getDomain() == null ? null : (IteratorDomain) element.getDomain().accept(this, context);
        return this.astFactory.toIterator(element.getName(), domain);
    }

    @Override
    public Element visit(ExpressionIteratorDomain element, C context) {
        if (element == null) {
            return null;
        }

        Expression expression = element.getExpression() == null ? null : (Expression) element.getExpression().accept(this, context);
        return this.astFactory.toIteratorDomain(expression, null);
    }

    @Override
    public Element visit(RangeIteratorDomain element, C context) {
        if (element == null) {
            return null;
        }

        Expression start = element.getStart() == null ? null : (Expression) element.getStart().accept(this, context);
        Expression end = (Expression) element.getEnd().accept(this, context);
        return this.astFactory.toIteratorDomain(start, end);
    }

    @Override
    public Element visit(IfExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression condition = element.getCondition() == null ? null : (Expression) element.getCondition().accept(this, context);
        Expression thenExpression = element.getThenExpression() == null ? null : (Expression) element.getThenExpression().accept(this, context);
        Expression elseExpression = element.getElseExpression() == null ? null : (Expression) element.getElseExpression().accept(this, context);
        return this.astFactory.toIfExpression(condition, thenExpression, elseExpression);
    }

    @Override
    public Element visit(QuantifiedExpression element, C context) {
        if (element == null) {
            return null;
        }

        List<Iterator> iterators = element.getIterators().stream().map(it -> (Iterator) it.accept(this, context)).collect(Collectors.toList());
        Expression body = element.getBody() == null ? null : (Expression) element.getBody().accept(this, context);
        return this.astFactory.toQuantifiedExpression(element.getPredicate(), iterators, body);
    }

    @Override
    public Element visit(FilterExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression source = element.getSource() == null ? null : (Expression) element.getSource().accept(this, context);
        Expression filter = element.getFilter() == null ? null : (Expression) element.getFilter().accept(this, context);
        return this.astFactory.toFilterExpression(source, filter);
    }

    @Override
    public Element visit(InstanceOfExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOperand = element.getLeftOperand() == null ? null : (Expression) element.getLeftOperand().accept(this, context);
        TypeExpression rightOperand = element.getRightOperand() == null ? null : (TypeExpression) element.getRightOperand().accept(this, context);
        return this.astFactory.toInstanceOf(leftOperand, rightOperand);
    }

    //
    // Expressions
    //
    @Override
    public Element visit(ExpressionList element, C context) {
        if (element == null) {
            return null;
        }

        List<Expression> expressionList = element.getExpressionList().stream().map(e -> (Expression) e.accept(this, context)).collect(Collectors.toList());
        return this.astFactory.toExpressionList(expressionList);
    }

    //
    // Logic expressions
    //
    @Override
    public Element visit(Conjunction element, C context) {
        if (element == null) {
            return null;
        }

        Expression left = element.getLeftOperand() == null ? null : (Expression) element.getLeftOperand().accept(this, context);
        Expression right = element.getRightOperand() == null ? null : (Expression) element.getRightOperand().accept(this, context);
        return this.astFactory.toConjunction(left, right);
    }

    @Override
    public Element visit(Disjunction element, C context) {
        if (element == null) {
            return null;
        }

        Expression left = element.getLeftOperand() == null ? null : (Expression) element.getLeftOperand().accept(this, context);
        Expression right = element.getRightOperand() == null ? null : (Expression) element.getRightOperand().accept(this, context);
        return this.astFactory.toDisjunction(left, right);
    }

    @Override
    public Element visit(LogicNegation element, C context) {
        if (element == null) {
            return null;
        }

        Expression left = element.getLeftOperand() == null ? null : (Expression) element.getLeftOperand().accept(this, context);
        return this.astFactory.toNegation("not", left);
    }

    //
    // Comparison expressions
    //
    @Override
    public Element visit(Relational element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOpd = element.getLeftOperand() == null ? null : (Expression) element.getLeftOperand().accept(this, context);
        Expression rightOpd = element.getRightOperand() == null ? null : (Expression) element.getRightOperand().accept(this, context);
        return this.astFactory.toComparison(element.getOperator(), leftOpd, rightOpd);
    }

    @Override
    public Element visit(BetweenExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression value = element.getValue() == null ? null : (Expression) element.getValue().accept(this, context);
        Expression left = element.getLeftEndpoint() == null ? null : (Expression) element.getLeftEndpoint().accept(this, context);
        Expression right = element.getRightEndpoint() == null ? null : (Expression) element.getRightEndpoint().accept(this, context);
        return this.astFactory.toBetweenExpression(value, left, right);
    }

    @Override
    public Element visit(InExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression value = element.getValue() == null ? null : (Expression) element.getValue().accept(this, context);
        List<Expression> putList = element.getTests().stream().map(t -> (Expression) t.accept(this, context)).collect(Collectors.toList());
        return this.astFactory.toInExpression(value, this.astFactory.toPositiveUnaryTests(putList));
    }

    //
    // Arithmetic expressions
    //
    @Override
    public Element visit(Addition element, C context) {
        if (element == null) {
            return null;
        }

        Expression left = element.getLeftOperand() == null ? null : (Expression) element.getLeftOperand().accept(this, context);
        Expression right = element.getRightOperand() == null ? null : (Expression) element.getRightOperand().accept(this, context);
        return this.astFactory.toAddition(element.getOperator(), left, right);
    }

    @Override
    public Element visit(Multiplication element, C context) {
        if (element == null) {
            return null;
        }

        Expression left = element.getLeftOperand() == null ? null : (Expression) element.getLeftOperand().accept(this, context);
        Expression right = element.getRightOperand() == null ? null : (Expression) element.getRightOperand().accept(this, context);
        return this.astFactory.toMultiplication(element.getOperator(), left, right);
    }

    @Override
    public Element visit(Exponentiation element, C context) {
        if (element == null) {
            return null;
        }

        Expression left = element.getLeftOperand() == null ? null : (Expression) element.getLeftOperand().accept(this, context);
        Expression right = element.getRightOperand() == null ? null : (Expression) element.getRightOperand().accept(this, context);
        return this.astFactory.toExponentiation(left, right);
    }

    @Override
    public Element visit(ArithmeticNegation element, C context) {
        if (element == null) {
            return null;
        }

        Expression left = element.getLeftOperand() == null ? null : (Expression) element.getLeftOperand().accept(this, context);
        return this.astFactory.toNegation("-", left);
    }

    //
    // Postfix expressions
    //
    @Override
    public Element visit(PathExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression source = element.getSource() == null ? null : (Expression) element.getSource().accept(this, context);
        return this.astFactory.toPathExpression(source, element.getMember());
    }

    @Override
    public Element visit(FunctionInvocation element, C context) {
        if (element == null) {
            return null;
        }

        Expression function = element.getFunction() == null ? null : (Expression) element.getFunction().accept(this, context);
        Arguments arguments = element.getArguments() == null ? null : (Arguments) element.getArguments().accept(this, context);
        return this.astFactory.toFunctionInvocation(function, arguments);
    }

    @Override
    public Element visit(NamedArguments element, C context) {
        if (element == null) {
            return null;
        }

        Map<String, Expression> newParameters = new LinkedHashMap<>();
        Map<String, Expression> parameters = element.getArguments();
        parameters.forEach((key, value1) -> {
            Expression value = (Expression) value1.accept(this, context);
            newParameters.put(key, value);
        });
        return this.astFactory.toNamedArguments(newParameters);
    }

    @Override
    public Element visit(PositionalArguments element, C context) {
        if (element == null) {
            return null;
        }

        List<Expression> expressionList = element.getArguments().stream().map(p -> (Expression) p.accept(this, context)).collect(Collectors.toList());
        return this.astFactory.toPositionalArguments(expressionList);
    }

    //
    // Primary expressions
    //
    @Override
    public Element visit(BooleanLiteral element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toBooleanLiteral(element.getLexeme());
    }

    @Override
    public Element visit(DateTimeLiteral element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toDateTimeLiteral(element.getConversionFunction(), element.getLexeme());
    }

    @Override
    public Element visit(NullLiteral element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toNullLiteral();
    }

    @Override
    public Element visit(NumericLiteral element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toNumericLiteral(element.getLexeme());
    }

    @Override
    public Element visit(StringLiteral element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toStringLiteral(element.getLexeme());
    }

    @Override
    public Element visit(ListLiteral element, C context) {
        if (element == null) {
            return null;
        }

        List<Expression> expressionList = element.getExpressionList().stream().map(e -> (Expression) e.accept(this, context)).collect(Collectors.toList());
        return this.astFactory.toListLiteral(expressionList);
    }

    @Override
    public Element visit(QualifiedName element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toQualifiedName(element.getNames());
    }

    @Override
    public Element visit(Name element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toName(element.getName());
    }

    @Override
    public Element visit(NamedTypeExpression element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toNamedTypeExpression(element.getQualifiedName());
    }

    @Override
    public Element visit(ContextTypeExpression element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toContextTypeExpression(element.getMembers());
    }

    @Override
    public Element visit(RangeTypeExpression element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toRangeTypeExpression(element.getElementTypeExpression());
    }

    @Override
    public Element visit(FunctionTypeExpression element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toFunctionTypeExpression(element.getParameters(), element.getReturnType());
    }

    @Override
    public Element visit(ListTypeExpression element, C context) {
        if (element == null) {
            return null;
        }

        return this.astFactory.toListTypeExpression(element.getElementTypeExpression());
    }
}
