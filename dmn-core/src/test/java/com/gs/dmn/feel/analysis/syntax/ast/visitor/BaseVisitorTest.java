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

import com.gs.dmn.AbstractTest;
import com.gs.dmn.context.DMNContext;
import com.gs.dmn.feel.analysis.syntax.ast.ASTFactory;
import com.gs.dmn.feel.analysis.syntax.ast.Element;
import com.gs.dmn.feel.analysis.syntax.ast.Visitor;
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
import com.gs.dmn.feel.analysis.syntax.ast.expression.type.ContextTypeExpression;
import com.gs.dmn.feel.analysis.syntax.ast.expression.type.FunctionTypeExpression;
import com.gs.dmn.feel.analysis.syntax.ast.expression.type.ListTypeExpression;
import com.gs.dmn.feel.analysis.syntax.ast.expression.type.NamedTypeExpression;
import com.gs.dmn.feel.analysis.syntax.ast.library.FunctionDeclaration;
import com.gs.dmn.feel.analysis.syntax.ast.library.Library;
import com.gs.dmn.feel.analysis.syntax.ast.test.*;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public abstract class BaseVisitorTest extends AbstractTest {
    private final ASTFactory<?> factory = new ASTFactory<>();

    //
    // Libraries
    //
    @Test
    public void testVisitLibrary() {
        assertNull(getVisitor().visit((Library) null, null));
        assertNotNull(getVisitor().visit(factory.toLibrary(factory.toPathExpression(null, null), null, Collections.emptyList()), null));
    }

    @Test
    public void testVisitFunctionDeclaration() {
        assertNull(getVisitor().visit((FunctionDeclaration) null, null));
        assertNotNull(getVisitor().visit(factory.toFunctionDeclaration(null, null, null), null));
    }

    //
    // Tests
    //
    @Test
    public void testVisitPositiveUnaryTests() {
        assertNull(getVisitor().visit((PositiveUnaryTests) null, null));
        assertNotNull(getVisitor().visit(factory.toPositiveUnaryTests(null), null));
    }

    @Test
    public void testVisitNegatedPositiveUnaryTests() {
        assertNull(getVisitor().visit((NegatedPositiveUnaryTests) null, null));
        assertNotNull(getVisitor().visit((NegatedPositiveUnaryTests) factory.toNegatedUnaryTests(null), null));
    }

    @Test
    public void testVisitAny() {
        assertNull(getVisitor().visit((Any) null, null));
        assertNotNull(getVisitor().visit((Any) factory.toAny(), null));
    }

    @Test
    public void testVisitExpressionTest() {
        assertNull(getVisitor().visit((ExpressionTest) null, null));
        assertNotNull(getVisitor().visit(factory.toExpressionTest(null), null));
    }

    @Test
    public void testVisitOperatorRangeTest() {
        assertNull(getVisitor().visit((OperatorRange) null, null));
        assertNotNull(getVisitor().visit(factory.toOperatorRange(null, null), null));
    }

    @Test
    public void testVisitRangeTest() {
        assertNull(getVisitor().visit((EndpointsRange) null, null));
        assertNotNull(getVisitor().visit(factory.toEndpointsRange(null, null, null, null), null));
    }

    @Test
    public void testVisitListTest() {
        assertNull(getVisitor().visit((ListTest) null, null));
        assertNotNull(getVisitor().visit(factory.toListTest((ListLiteral) null), null));
    }

    //
    // Textual expressions
    //
    @Test
    public void testVisitFunctionDefinition() {
        assertNull(getVisitor().visit((FunctionDefinition) null, null));
        assertNotNull(getVisitor().visit((FunctionDefinition) factory.toFunctionDefinition(null, null, null, false), null));
    }

    @Test
    public void testVisitFormalParameter() {
        assertNull(getVisitor().visit((FormalParameter) null, null));
        assertNotNull(getVisitor().visit(factory.toFormalParameter(null, null, null), null));
    }

    @Test
    public void testVisitContext() {
        assertNull(getVisitor().visit((Context) null, null));
        assertNotNull(getVisitor().visit((Context) factory.toContext(null), null));
    }

    @Test
    public void testVisitContextEntry() {
        assertNull(getVisitor().visit((ContextEntry) null, null));
        assertNotNull(getVisitor().visit(factory.toContextEntry(null, null), null));
    }

    @Test
    public void testVisitContextEntryKey() {
        assertNull(getVisitor().visit((ContextEntryKey) null, null));
        assertNotNull(getVisitor().visit(factory.toContextEntryKey(null), null));
    }

    @Test
    public void testVisitForExpression() {
        assertNull(getVisitor().visit((ForExpression) null, null));
        assertNotNull(getVisitor().visit((ForExpression) factory.toForExpression(null, null), null));
    }

    @Test
    public void testVisitIterator() {
        assertNull(getVisitor().visit((Iterator) null, null));
        assertNotNull(getVisitor().visit(factory.toIterator(null, (IteratorDomain) null), null));
    }

    @Test
    public void testVisitExpressionIteratorDomain() {
        assertNull(getVisitor().visit((ExpressionIteratorDomain) null, null));
        assertNotNull(getVisitor().visit((ExpressionIteratorDomain)factory.toIteratorDomain(null, null), null));
    }

    @Test
    public void testVisitRangeIteratorDomain() {
        assertNull(getVisitor().visit((RangeIteratorDomain) null, null));
        assertNotNull(getVisitor().visit((RangeIteratorDomain) factory.toIteratorDomain(null, factory.toNumericLiteral("123")), null));
    }

    @Test
    public void testVisitIfExpression() {
        assertNull(getVisitor().visit((IfExpression) null, null));
        assertNotNull(getVisitor().visit(factory.toIfExpression(null, null, null), null));
    }

    @Test
    public void testVisitQuantifiedExpression() {
        assertNull(getVisitor().visit((QuantifiedExpression) null, null));
        assertNotNull(getVisitor().visit((QuantifiedExpression) factory.toQuantifiedExpression(null, null, null), null));
    }

    @Test
    public void testVisitFilterExpression() {
        assertNull(getVisitor().visit((FilterExpression) null, null));
        assertNotNull(getVisitor().visit((FilterExpression) factory.toFilterExpression(null, null), null));
    }

    @Test
    public void testVisitInstanceOfExpression() {
        assertNull(getVisitor().visit((InstanceOfExpression) null, null));
        assertNotNull(getVisitor().visit((InstanceOfExpression) factory.toInstanceOf(null, null), null));
    }

    //
    // Expressions
    //
    @Test
    public void testVisitExpressionList() {
        assertNull(getVisitor().visit((ExpressionList) null, null));
        assertNotNull(getVisitor().visit((ExpressionList) factory.toExpressionList(Collections.emptyList()), null));
    }

    //
    // Logic expressions
    //
    @Test
    public void testVisitConjunction() {
        assertNull(getVisitor().visit((Conjunction) null, null));
        assertNotNull(getVisitor().visit((Conjunction) factory.toConjunction(null, null), null));
    }

    @Test
    public void testVisitDisjunction() {
        assertNull(getVisitor().visit((Disjunction) null, null));
        assertNotNull(getVisitor().visit((Disjunction) factory.toDisjunction(null, null), null));
    }

    @Test
    public void testVisitLogicNegation() {
        assertNull(getVisitor().visit((LogicNegation) null, null));
        assertNotNull(getVisitor().visit((LogicNegation) factory.toNegation("not", null), null));
    }

    //
    // Comparison expressions
    //
    @Test
    public void testVisitRelational() {
        assertNull(getVisitor().visit((Relational) null, null));
        assertNotNull(getVisitor().visit((Relational) factory.toComparison(null, null, null), null));
    }

    @Test
    public void testVisitBetweenExpression() {
        assertNull(getVisitor().visit((BetweenExpression) null, null));
        assertNotNull(getVisitor().visit((BetweenExpression) factory.toBetweenExpression(null, null, null), null));
    }

    @Test
    public void testVisitInExpression() {
        assertNull(getVisitor().visit((InExpression) null, null));
        assertNotNull(getVisitor().visit((InExpression)factory.toInExpression(null, null), null));
    }

    //
    // Arithmetic expressions
    //
    @Test
    public void testVisitAddition() {
        assertNull(getVisitor().visit((Addition) null, null));
        assertNotNull(getVisitor().visit((Addition) factory.toAddition(null, null, null), null));
    }

    @Test
    public void testVisitMultiplication() {
        assertNull(getVisitor().visit((Multiplication) null, null));
        assertNotNull(getVisitor().visit((Multiplication) factory.toMultiplication(null, null, null), null));
    }

    @Test
    public void testVisitExponentiation() {
        assertNull(getVisitor().visit((Exponentiation) null, null));
        assertNotNull(getVisitor().visit((Exponentiation) factory.toExponentiation(null, null), null));
    }

    @Test
    public void testVisitArithmeticNegation() {
        assertNull(getVisitor().visit((ArithmeticNegation) null, null));
        assertNotNull(getVisitor().visit((ArithmeticNegation) factory.toNegation("-", null), null));
    }

    //
    // Postfix expressions
    //
    @Test
    public void testVisitPathExpression() {
        assertNull(getVisitor().visit((PathExpression) null, null));
        assertNotNull(getVisitor().visit((PathExpression) factory.toPathExpression(null, null), null));
    }

    @Test
    public void testVisitFunctionInvocation() {
        assertNull(getVisitor().visit((FunctionInvocation) null, null));
        assertNotNull(getVisitor().visit((FunctionInvocation) factory.toFunctionInvocation(null, null), null));
    }

    @Test
    public void testVisitNamedParameters() {
        assertNull(getVisitor().visit((NamedArguments) null, null));
        assertNotNull(getVisitor().visit(factory.toNamedArguments(null), null));
    }

    @Test
    public void testVisitPositionalParameters() {
        assertNull(getVisitor().visit((PositionalArguments) null, null));
        assertNotNull(getVisitor().visit(factory.toPositionalArguments(null), null));
    }

    //
    // Primary expressions
    //
    @Test
    public void testVisitBooleanLiteral() {
        assertNull(getVisitor().visit((BooleanLiteral) null, null));
        assertNotNull(getVisitor().visit(factory.toBooleanLiteral(null), null));
    }

    @Test
    public void testVisitDateTimeLiteral() {
        assertNull(getVisitor().visit((DateTimeLiteral) null, null));
        assertNotNull(getVisitor().visit((DateTimeLiteral)factory.toDateTimeLiteral(null), null));
    }

    @Test
    public void testVisitNullLiteral() {
        assertNull(getVisitor().visit((NullLiteral) null, null));
        assertNotNull(getVisitor().visit((NullLiteral) factory.toNullLiteral(), null));
    }

    @Test
    public void testVisitNumericLiteral() {
        assertNull(getVisitor().visit((NumericLiteral) null, null));
        assertNotNull(getVisitor().visit(factory.toNumericLiteral(null), null));
    }

    @Test
    public void testVisitStringLiteral() {
        assertNull(getVisitor().visit((StringLiteral) null, null));
        assertNotNull(getVisitor().visit(factory.toStringLiteral(null), null));
    }

    @Test
    public void testVisitListLiteral() {
        assertNull(getVisitor().visit((ListLiteral) null, null));
        assertNotNull(getVisitor().visit((ListLiteral) factory.toListLiteral(null), null));
    }

    @Test
    public void testVisitQualifiedName() {
        assertNull(getVisitor().visit((QualifiedName) null, null));
        assertNotNull(getVisitor().visit((PathExpression) factory.toQualifiedName(Arrays.asList("a", "b")), null));
    }

    @Test
    public void testVisitName() {
        assertNull(getVisitor().visit((Name) null, null));
        assertNotNull(getVisitor().visit((Name) factory.toName(null), null));
    }

    //
    // Type expressions
    //
    @Test
    public void testVisitNamedTypeExpression() {
        assertNull(getVisitor().visit((NamedTypeExpression) null, null));
        assertNotNull(getVisitor().visit((NamedTypeExpression) factory.toNamedTypeExpression((String) null), null));
    }

    @Test
    public void testVisitListTypeExpression() {
        assertNull(getVisitor().visit((ListTypeExpression) null, null));
        assertNotNull(getVisitor().visit((ListTypeExpression) factory.toListTypeExpression(null), null));
    }

    @Test
    public void testVisitContextTypeExpression() {
        assertNull(getVisitor().visit((ContextTypeExpression) null, null));
        assertNotNull(getVisitor().visit((ContextTypeExpression) factory.toContextTypeExpression(null), null));
    }

    @Test
    public void testVisitFunctionTypeExpression() {
        assertNull(getVisitor().visit((FunctionTypeExpression) null, null));
        assertNotNull(getVisitor().visit((FunctionTypeExpression) factory.toFunctionTypeExpression(null, null), null));
    }

    abstract protected Visitor<DMNContext, Element> getVisitor();
}