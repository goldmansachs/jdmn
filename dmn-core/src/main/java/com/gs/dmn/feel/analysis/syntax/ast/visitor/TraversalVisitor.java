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

public class TraversalVisitor<C> extends AbstractVisitor<C, Element> {
    public TraversalVisitor(ErrorHandler errorHandler) {
        super(errorHandler);
    }

    //
    // Libraries
    //
    @Override
    public Element visit(Library element, C context) {
        if (element == null) {
            return null;
        }

        element.getFunctions().forEach(function -> function.accept(this, context));
        return element;
    }

    @Override
    public Element visit(FunctionDeclaration element, C context) {
        if (element == null) {
            return null;
        }

        element.getFormalParameters().forEach(p -> p.accept(this, context));
        if (element.getReturnTypeExpression() != null) {
            element.getReturnTypeExpression().accept(this, context);
        }
        return element;
    }

    //
    // Tests
    //
    @Override
    public Element visit(PositiveUnaryTests element, C context) {
        if (element == null) {
            return null;
        }
        
        element.getPositiveUnaryTests().forEach(ut -> ut.accept(this, context));
        return element;
    }

    @Override
    public Element visit(NegatedPositiveUnaryTests element, C context) {
        if (element == null) {
            return null;
        }

        PositiveUnaryTests positiveUnaryTests = element.getPositiveUnaryTests();
        if (positiveUnaryTests != null) {
            positiveUnaryTests.accept(this, context);
        }
        return element;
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

        Expression expression = element.getExpression();
        if (expression != null) {
            expression.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(OperatorRange element, C context) {
        if (element == null) {
            return null;
        }

        Expression endpoint = element.getEndpoint();
        if (endpoint != null) {
            endpoint.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(EndpointsRange element, C context) {
        if (element == null) {
            return null;
        }

        Expression start = element.getStart();
        if (start != null) {
            start.accept(this, context);
        }
        Expression end = element.getEnd();
        if (end != null) {
            end.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(ListTest element, C context) {
        if (element == null) {
            return null;
        }

        ListLiteral listLiteral = element.getListLiteral();
        if (listLiteral != null) {
            listLiteral.accept(this, context);
        }
        return element;
    }

    //
    // Textual expressions
    //
    @Override
    public Element visit(FunctionDefinition element, C context) {
        if (element == null) {
            return null;
        }

        Expression body = element.getBody();
        if (body != null) {
            body.accept(this, context);
        }
        element.getFormalParameters().forEach(p -> ((FormalParameter)p).accept(this, context));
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

        element.getEntries().forEach(ce -> ce.accept(this, context));
        return element;
    }

    @Override
    public Element visit(ContextEntry element, C context) {
        if (element == null) {
            return null;
        }

        ContextEntryKey key = element.getKey();
        if (key != null) {
            key.accept(this, context);
        }
        Expression expression = element.getExpression();
        if (expression != null) {
            expression.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(ContextEntryKey element, C context) {
        return element;
    }

    @Override
    public Element visit(ForExpression element, C context) {
        if (element == null) {
            return null;
        }

        element.getIterators().forEach(it -> it.accept(this, context));
        Expression body = element.getBody();
        if (body != null) {
            body.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(Iterator element, C context) {
        if (element == null) {
            return null;
        }

        IteratorDomain domain = element.getDomain();
        if (domain != null) {
            domain.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(ExpressionIteratorDomain element, C context) {
        if (element == null) {
            return null;
        }

        Expression expression = element.getExpression();
        if (expression != null) {
            expression.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(RangeIteratorDomain element, C context) {
        if (element == null) {
            return null;
        }

        Expression start = element.getStart();
        if (start != null) {
            start.accept(this, context);
        }
        Expression end = element.getEnd();
        if (end != null) {
            end.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(IfExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression condition = element.getCondition();
        if (condition != null) {
            condition.accept(this, context);
        }
        Expression thenExpression = element.getThenExpression();
        if (thenExpression != null) {
            thenExpression.accept(this, context);
        }
        Expression elseExpression = element.getElseExpression();
        if (elseExpression != null) {
            elseExpression.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(QuantifiedExpression element, C context) {
        if (element == null) {
            return null;
        }

        element.getIterators().forEach(it -> it.accept(this, context));
        Expression body = element.getBody();
        if (body != null) {
            body.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(FilterExpression element, C context) {
        if (element == null) {
            return null;
        }


        Expression source = element.getSource();
        if (source != null) {
            source.accept(this, context);
        }
        Expression filter = element.getFilter();
        if (filter != null) {
            filter.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(InstanceOfExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOperand = element.getLeftOperand();
        if (leftOperand != null) {
            leftOperand.accept(this, context);
        }
        TypeExpression rightOperand = element.getRightOperand();
        if (rightOperand != null) {
            rightOperand.accept(this, context);
        }
        return element;
    }

    //
    // Expressions
    //
    @Override
    public Element visit(ExpressionList element, C context) {
        if (element == null) {
            return null;
        }

        element.getExpressionList().forEach(e -> e.accept(this, context));
        return element;
    }

    //
    // Logic expressions
    //
    @Override
    public Element visit(Conjunction element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOperand = element.getLeftOperand();
        if (leftOperand != null) {
            leftOperand.accept(this, context);
        }
        Expression rightOperand = element.getRightOperand();
        if (rightOperand != null) {
            rightOperand.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(Disjunction element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOperand = element.getLeftOperand();
        if (leftOperand != null) {
            leftOperand.accept(this, context);
        }
        Expression rightOperand = element.getRightOperand();
        if (rightOperand != null) {
            rightOperand.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(LogicNegation element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOperand = element.getLeftOperand();
        if (leftOperand != null) {
            leftOperand.accept(this, context);
        }
        return element;
    }

    //
    // Comparison expressions
    //
    @Override
    public Element visit(Relational element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOperand = element.getLeftOperand();
        if (leftOperand != null) {
            leftOperand.accept(this, context);
        }
        Expression rightOperand = element.getRightOperand();
        if (rightOperand != null) {
            rightOperand.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(BetweenExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression value = element.getValue();
        if (value != null) {
            value.accept(this, context);
        }
        Expression leftEndpoint = element.getLeftEndpoint();
        if (leftEndpoint != null) {
            leftEndpoint.accept(this, context);
        }
        Expression rightEndpoint = element.getRightEndpoint();
        if (rightEndpoint != null) {
            rightEndpoint.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(InExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression value = element.getValue();
        if (value != null) {
            value.accept(this, context);
        }
        element.getTests().forEach(t -> t.accept(this, context));
        return element;
    }

    //
    // Arithmetic expressions
    //
    @Override
    public Element visit(Addition element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOperand = element.getLeftOperand();
        if (leftOperand != null) {
            leftOperand.accept(this, context);
        }
        Expression rightOperand = element.getRightOperand();
        if (rightOperand != null) {
            rightOperand.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(Multiplication element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOperand = element.getLeftOperand();
        if (leftOperand != null) {
            leftOperand.accept(this, context);
        }
        Expression rightOperand = element.getRightOperand();
        if (rightOperand != null) {
            rightOperand.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(Exponentiation element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOperand = element.getLeftOperand();
        if (leftOperand != null) {
            leftOperand.accept(this, context);
        }
        Expression rightOperand = element.getRightOperand();
        if (rightOperand != null) {
            rightOperand.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(ArithmeticNegation element, C context) {
        if (element == null) {
            return null;
        }

        Expression leftOperand = element.getLeftOperand();
        if (leftOperand != null) {
            leftOperand.accept(this, context);
        }
        return element;
    }

    //
    // Postfix expressions
    //
    @Override
    public Element visit(PathExpression element, C context) {
        if (element == null) {
            return null;
        }

        Expression source = element.getSource();
        if (source != null) {
            source.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(FunctionInvocation element, C context) {
        if (element == null) {
            return null;
        }

        Expression function = element.getFunction();
        if (function != null) {
            function.accept(this, context);
        }
        Arguments arguments = element.getArguments();
        if (arguments != null) {
            arguments.accept(this, context);
        }
        return element;
    }

    @Override
    public Element visit(NamedArguments element, C context) {
        if (element == null) {
            return null;
        }

        element.getArguments().forEach((key, value1) -> value1.accept(this, context));
        return element;
    }

    @Override
    public Element visit(PositionalArguments element, C context) {
        if (element == null) {
            return null;
        }

        element.getArguments().forEach(p -> p.accept(this, context));
        return element;
    }

    //
    // Primary expressions
    //
    @Override
    public Element visit(BooleanLiteral element, C context) {
        return element;
    }

    @Override
    public Element visit(DateTimeLiteral element, C context) {
        return element;
    }

    @Override
    public Element visit(NullLiteral element, C context) {
        return element;
    }

    @Override
    public Element visit(NumericLiteral element, C context) {
        return element;
    }

    @Override
    public Element visit(StringLiteral element, C context) {
        return element;
    }

    @Override
    public Element visit(ListLiteral element, C context) {
        if (element == null) {
            return null;
        }

        element.getExpressionList().forEach(e -> e.accept(this, context));
        return element;
    }

    @Override
    public Element visit(QualifiedName element, C context) {
        return element;
    }

    @Override
    public Element visit(Name element, C context) {
        return element;
    }

    @Override
    public Element visit(NamedTypeExpression element, C context) {
        return element;
    }

    @Override
    public Element visit(ContextTypeExpression element, C context) {
        return element;
    }

    @Override
    public Element visit(RangeTypeExpression element, C context) {
        return element;
    }

    @Override
    public Element visit(FunctionTypeExpression element, C context) {
        return element;
    }

    @Override
    public Element visit(ListTypeExpression element, C context) {
        return element;
    }
}
