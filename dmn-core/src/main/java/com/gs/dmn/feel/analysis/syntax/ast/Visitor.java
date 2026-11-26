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
package com.gs.dmn.feel.analysis.syntax.ast;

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

public interface Visitor<C, R> {
    //
    // Libraries
    //
    R visit(Library element, C context);

    R visit(FunctionDeclaration element, C context);

    //
    // Tests
    //
    R visit(PositiveUnaryTests element, C context);

    R visit(NegatedPositiveUnaryTests element, C context);

    R visit(Any element, C context);

    R visit(ExpressionTest element, C context);

    R visit(OperatorRange element, C context);

    R visit(EndpointsRange element, C context);

    R visit(ListTest element, C context);

    //
    // Textual expressions
    //
    R visit(FormalParameter element, C context);

    R visit(FunctionDefinition element, C context);

    R visit(Context element, C context);

    R visit(ContextEntry element, C context);

    R visit(ContextEntryKey element, C context);

    R visit(ForExpression element, C context);

    R visit(Iterator element, C context);

    R visit(ExpressionIteratorDomain element, C context);

    R visit(RangeIteratorDomain element, C context);

    R visit(IfExpression element, C context);

    R visit(QuantifiedExpression element, C context);

    R visit(FilterExpression element, C context);

    R visit(InstanceOfExpression element, C context);

    //
    // Expressions
    //
    R visit(ExpressionList element, C context);

    //
    // Logic expressions
    //
    R visit(Disjunction element, C context);

    R visit(Conjunction element, C context);

    R visit(LogicNegation element, C context);

    //
    // Comparison expressions
    //
    R visit(Relational element, C context);

    R visit(BetweenExpression element, C context);

    R visit(InExpression element, C context);

    //
    // Arithmetic expressions
    //
    R visit(Addition element, C context);

    R visit(Multiplication element, C context);

    R visit(Exponentiation element, C context);

    R visit(ArithmeticNegation element, C context);

    //
    // Postfix expressions
    //
    R visit(FunctionInvocation element, C context);

    R visit(NamedArguments element, C context);

    R visit(PositionalArguments element, C context);

    R visit(PathExpression element, C context);

    //
    // Primary expressions
    //
    R visit(NumericLiteral element, C context);

    R visit(StringLiteral element, C context);

    R visit(BooleanLiteral element, C context);

    R visit(DateTimeLiteral element, C context);

    R visit(NullLiteral element, C context);

    R visit(ListLiteral element, C context);

    R visit(Name element, C context);

    R visit(QualifiedName element, C context);

    //
    // Type expressions
    //
    R visit(NamedTypeExpression element, C context);

    R visit(ListTypeExpression element, C context);

    R visit(RangeTypeExpression element, C context);

    R visit(ContextTypeExpression element, C context);

    R visit(FunctionTypeExpression element, C context);
}
