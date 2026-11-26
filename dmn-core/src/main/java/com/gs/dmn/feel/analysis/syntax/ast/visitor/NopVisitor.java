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

import com.gs.dmn.error.NopErrorHandler;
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

public class NopVisitor<C> extends AbstractVisitor<C, Element> {
    public NopVisitor() {
        super(NopErrorHandler.INSTANCE);
    }

    //
    // Libraries
    //
    @Override
    public Element visit(Library element, C context) {
        return element;
    }

    @Override
    public Element visit(FunctionDeclaration element, C context) {
        return element;
    }

    //
    // Tests
    //
    @Override
    public Element visit(PositiveUnaryTests element, C context) {
        return element;
    }

    @Override
    public Element visit(NegatedPositiveUnaryTests element, C context) {
        return element;
    }

    @Override
    public Element visit(Any element, C context) {
        return element;
    }

    @Override
    public Element visit(ExpressionTest element, C context) {
        return element;
    }

    @Override
    public Element visit(OperatorRange element, C context) {
        return element;
    }

    @Override
    public Element visit(EndpointsRange element, C context) {
        return element;
    }

    @Override
    public Element visit(ListTest element, C context) {
        return element;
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
        return element;
    }

    @Override
    public Element visit(ContextEntry element, C context) {
        return element;
    }

    @Override
    public Element visit(ContextEntryKey element, C context) {
        return element;
    }

    @Override
    public Element visit(ForExpression element, C context) {
        return element;
    }

    @Override
    public Element visit(Iterator element, C context) {
        return element;
    }

    @Override
    public Element visit(ExpressionIteratorDomain element, C context) {
        return element;
    }

    @Override
    public Element visit(RangeIteratorDomain element, C context) {
        return element;
    }

    @Override
    public Element visit(IfExpression element, C context) {
        return element;
    }

    @Override
    public Element visit(QuantifiedExpression element, C context) {
        return element;
    }

    @Override
    public Element visit(FilterExpression element, C context) {
        return element;
    }

    @Override
    public Element visit(InstanceOfExpression element, C context) {
        return element;
    }

    //
    // Expressions
    //
    @Override
    public Element visit(ExpressionList element, C context) {
        return element;
    }

    //
    // Logic expressions
    //
    @Override
    public Element visit(Conjunction element, C context) {
        return element;
    }

    @Override
    public Element visit(Disjunction element, C context) {
        return element;
    }

    @Override
    public Element visit(LogicNegation element, C context) {
        return element;
    }

    //
    // Comparison expressions
    //
    @Override
    public Element visit(Relational element, C context) {
        return element;
    }

    @Override
    public Element visit(BetweenExpression element, C context) {
        return element;
    }

    @Override
    public Element visit(InExpression element, C context) {
        return element;
    }

    //
    // Arithmetic expressions
    //
    @Override
    public Element visit(Addition element, C context) {
        return element;
    }

    @Override
    public Element visit(Multiplication element, C context) {
        return element;
    }

    @Override
    public Element visit(Exponentiation element, C context) {
        return element;
    }

    @Override
    public Element visit(ArithmeticNegation element, C context) {
        return element;
    }

    //
    // Postfix expressions
    //
    @Override
    public Element visit(PathExpression element, C context) {
        return element;
    }

    @Override
    public Element visit(FunctionInvocation element, C context) {
        return element;
    }

    @Override
    public Element visit(NamedArguments element, C context) {
        return element;
    }

    @Override
    public Element visit(PositionalArguments element, C context) {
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

    //
    // Type expressions
    //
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
