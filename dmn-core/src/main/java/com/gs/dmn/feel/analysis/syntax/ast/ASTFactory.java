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

import com.gs.dmn.error.SemanticErrorException;
import com.gs.dmn.feel.analysis.syntax.ast.expression.*;
import com.gs.dmn.feel.analysis.syntax.ast.expression.Iterator;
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
import com.gs.dmn.feel.analysis.syntax.ast.visitor.ContainsNameVisitor;
import com.gs.dmn.runtime.Pair;
import org.apache.commons.lang3.StringUtils;

import java.util.*;

import static com.gs.dmn.feel.FEELConstants.DATE_TIME_LITERAL_NAMES;

public class ASTFactory<C> {
    //
    // Libraries
    //
    public Library toLibrary(Expression namespace, String name, List<FunctionDeclaration> functions) {
        if (namespace instanceof PathExpression) {
            return new Library(((PathExpression) namespace).getPath(), name, functions);
        } else {
            throw new SemanticErrorException("Not supported");
        }
    }

    public FunctionDeclaration toFunctionDeclaration(String name, List<FormalParameter> formalParameters, TypeExpression returnTypeExpression) {
        return new FunctionDeclaration(name, formalParameters, returnTypeExpression);
    }

    //
    // Expressions
    //
    public Expression toExpressionList(List<Expression> expressionList) {
        Objects.requireNonNull(expressionList, "Missing expression list");
        if (expressionList.size() == 1) {
            return expressionList.get(0);
        } else {
            return new ExpressionList(expressionList);
        }
    }

    public Expression toComparison(String operator, Expression leftOperand, Expression rightOperand) {
        return new Relational(operator, leftOperand, rightOperand);
    }

    public Expression toMultiplication(String operator, Expression leftOperand, Expression rightOperand) {
        return new Multiplication(operator, leftOperand, rightOperand);
    }

    public Expression toAddition(String operator, Expression leftOperand, Expression rightOperand) {
        return new Addition(operator, leftOperand, rightOperand);
    }

    public Expression toExponentiation(Expression leftOperand, Expression rightOperand) {
        return new Exponentiation(leftOperand, rightOperand);
    }

    public Expression toNegation(List<String> kindList, Expression operand) {
        kindList = optimizeDoubleNegation(kindList);
        Expression result = operand;
        for(int i = kindList.size() - 1; i >= 0; i--) {
            String kind = kindList.get(i);
            result = toNegation(kind, result);
        }
        return result;
    }

    private List<String> optimizeDoubleNegation(List<String> kindList) {
        if (kindList.size() >= 2) {
            String op = kindList.get(0);
            if (sameOperator(op, kindList)) {
                int size = kindList.size();
                if (size % 2 == 0) {
                    return new ArrayList<>();
                } else {
                    List<String> arrayList = new ArrayList<>();
                    arrayList.add(op);
                    return arrayList;
                }
            }
            return kindList;
        } else {
            return kindList;
        }
    }

    private boolean sameOperator(String op, List<String> kindList) {
        for(String kind: kindList) {
            if (!op.equals(kind)) {
                return false;
            }
        }
        return true;
    }

    public Expression toNegation(String kind, Expression operand) {
        if ("-".equals(kind)) {
            return new ArithmeticNegation(operand);
        } else if ("not".equals(kind)) {
            return new LogicNegation(operand);
        } else {
            throw new SemanticErrorException(String.format("Unknown unary operator '%s'", kind));
        }
    }

    public NumericLiteral toNumericLiteral(String lexeme) {
        return new NumericLiteral(lexeme);
    }

    public StringLiteral toStringLiteral(String lexeme) {
        return new StringLiteral(lexeme);
    }

    public BooleanLiteral toBooleanLiteral(String lexeme) {
        return new BooleanLiteral(lexeme);
    }

    public Expression toDateTimeLiteral(String lexeme) {
        String stringLiteral = temporalStringLiteral(lexeme);
        String kind = temporalLiteralKind(stringLiteral);
        return this.toDateTimeLiteral(kind, stringLiteral);
    }

    private String temporalStringLiteral(String lexeme) {
        if (StringUtils.isEmpty(lexeme)) {
            return lexeme;
        } else {
            return lexeme.substring(1).trim();
        }
    }

    private String temporalLiteralKind(String stringLiteral) {
        String kind;
        if (StringUtils.isEmpty(stringLiteral) || "\"\"".equals(stringLiteral)) {
            kind = "date and time";
        } else if (stringLiteral.contains("-") && stringLiteral.contains("T") && stringLiteral.contains(":")) {
            kind = "date and time";
        } else if (stringLiteral.contains(":")) {
            kind = "time";
        } else if (stringLiteral.startsWith("\"P") || stringLiteral.startsWith("\"-P") || stringLiteral.startsWith("\"+P")) {
            kind = "duration";
        } else {
            kind = "date";
        }
        return kind;
    }

    public Expression toDateTimeLiteral(String kind, Expression stringLiteral) {
        return toFunctionInvocation(toName(kind), new PositionalArguments(Collections.singletonList(stringLiteral)));
    }

    public Expression toDateTimeLiteral(String kind, String lexeme) {
        return new DateTimeLiteral(kind, lexeme);
    }

    public Expression toName(String name) {
        return new Name(name);
    }

    public Expression toQualifiedName(String... names) {
        return toQualifiedName(Arrays.asList(names));
    }

    public Expression toQualifiedName(List<String> names) {
        if (names != null && !names.isEmpty()) {
            return toPathExpression(names);
        } else {
            throw new SemanticErrorException(String.format("Illegal qualified name '%s'", names));
        }
    }

    //
    // Tests
    //
    public UnaryTests toAny() {
        return new Any();
    }

    public PositiveUnaryTest toPositiveUnaryTest(Expression expression) {
        if (expression instanceof PositiveUnaryTest) {
            // since DMN 1.1
            return (PositiveUnaryTest) expression;
        } else if (expression instanceof NullLiteral) {
            // since DMN 1.1
            return toOperatorRange(null, expression);
        } else if (expression instanceof SimpleLiteral) {
            // since DMN 1.1
            return toOperatorRange(null, expression);
        } else if (expression instanceof ListLiteral) {
            // Since DMN 1.1, semantics in DMN 1.2
            // Shallow conversion of list elements to Positive Unary Test
            List<Expression> puts = new ArrayList<>();
            for (Expression listElement: ((ListLiteral) expression).getExpressionList()) {
                if (listElement instanceof ListLiteral) {
                    puts.add(listElement);
                } else {
                    PositiveUnaryTest put = toPositiveUnaryTest(listElement);
                    puts.add(put);
                }
            }
            return toListTest((ListLiteral) toListLiteral(puts));
        } else {
            // Since DMN 1.2
            if (containsQuestionMark(expression)) {
                return toExpressionTest(expression);
            } else {
                return toOperatorRange(null, expression);
            }
        }
    }

    private boolean containsQuestionMark(Expression expression) {
        ContainsNameVisitor<C> visitor = new ContainsNameVisitor<>();
        expression.accept(visitor, null);
        return visitor.isFound();
    }

    public ExpressionTest toExpressionTest(Expression expression) {
        return new ExpressionTest(expression);
    }

    public OperatorRange toOperatorRange(String operator, Expression endpoint) {
        return new OperatorRange(operator, endpoint);
    }

    public EndpointsRange toEndpointsRange(String leftPar, Expression start, String rightPar, Expression end) {
        return new EndpointsRange(!"[".equals(leftPar), start, !"]".equals(rightPar), end);
    }

    public ListTest toListTest(ListLiteral expression) {
        return new ListTest(expression);
    }

    public ListTest toListTest(List<Expression> expressions) {
        return new ListTest((ListLiteral) toListLiteral(expressions));
    }

    public UnaryTests toNegatedUnaryTests(PositiveUnaryTests ast) {
        return new NegatedPositiveUnaryTests(ast);
    }

    public PositiveUnaryTests toPositiveUnaryTests(List<Expression> expressions) {
        List<PositiveUnaryTest> positiveUnaryTests = new ArrayList<>();
        if (expressions != null) {
            for (Expression e : expressions) {
                if (e instanceof PositiveUnaryTest) {
                    positiveUnaryTests.add((PositiveUnaryTest) e);
                } else {
                    positiveUnaryTests.add(toPositiveUnaryTest(e));
                }
            }
        }
        return new PositiveUnaryTests(positiveUnaryTests);
    }

    public FormalParameter toFormalParameter(String parameterName, TypeExpression typeExpression, String qualifier) {
        return new FormalParameter(parameterName, typeExpression, qualifier);
    }

    public Expression toFunctionDefinition(List<FormalParameter> formalParameters, TypeExpression returnTypeExpression, Expression body, boolean external) {
        return new FunctionDefinition(formalParameters, returnTypeExpression, body, external);
    }

    public Iterator toIterator(String name, Expression domain) {
        return new Iterator(name, toIteratorDomain(domain, null));
    }

    public Iterator toIterator(String name, IteratorDomain domain) {
        return new Iterator(name, domain);
    }

    public IteratorDomain toIteratorDomain(Expression start, Expression end) {
        if (end == null) {
            return new ExpressionIteratorDomain(start);
        } else {
            return new RangeIteratorDomain(start, end);
        }
    }

    public Expression toContext(List<ContextEntry> entries) {
        return new Context(entries);
    }

    public ContextEntryKey toContextEntryKey(String text) {
        return new ContextEntryKey(text);
    }

    public ContextEntry toContextEntry(ContextEntryKey key, Expression expression) {
        return new ContextEntry(key, expression);
    }

    public Expression toListLiteral(List<Expression> expressions) {
        return new ListLiteral(expressions);
    }

    public Expression toNullLiteral() {
        return new NullLiteral();
    }

    public Expression toForExpression(List<Iterator> iterators, Expression body) {
        return new ForExpression(iterators, body);
    }

    public IfExpression toIfExpression(Expression condition, Expression thenExpression, Expression elseExpression) {
        return new IfExpression(condition, thenExpression, elseExpression);
    }

    public Expression toQuantifiedExpression(String predicate, List<Iterator> iterators, Expression body) {
        return new QuantifiedExpression(predicate, iterators, body);
    }

    public Expression toDisjunction(Expression left, Expression right) {
        return new Disjunction(left, right);
    }

    public Expression toConjunction(Expression left, Expression right) {
        return new Conjunction(left, right);
    }

    public Expression toBetweenExpression(Expression value, Expression leftEndpoint, Expression rightEndpoint) {
        return new BetweenExpression(value, leftEndpoint, rightEndpoint);
    }

    public Expression toInExpression(Expression value, Expression expression) {
        if (expression instanceof PositiveUnaryTest) {
            return new InExpression(value, (PositiveUnaryTest) expression);
        } else if (expression instanceof PositiveUnaryTests) {
            return new InExpression(value, (PositiveUnaryTests) expression);
        } else {
            return new InExpression(value, toOperatorRange(null, expression));
        }
    }

    public Expression toInstanceOf(Expression expression, TypeExpression typeExpresion) {
        return new InstanceOfExpression(expression, typeExpresion);
    }

    public Expression toPathExpression(Expression source, String member) {
        return new PathExpression(source, member);
    }

    public Expression toPathExpression(List<String> names) {
        if (names == null || names.isEmpty()) {
            throw new SemanticErrorException("Expected at least 2 names, found " + names);
        }

        Expression source = toName(names.get(0));
        for(int i = 1; i < names.size(); i++) {
            source = toPathExpression(source, names.get(i));
        }
        return source;
    }

    public Expression toFilterExpression(Expression value, Expression filter) {
        return new FilterExpression(value, filter);
    }

    public Expression toFunctionInvocation(Expression function, Arguments arguments) {
        if (isDateTimeLiteral(function, arguments)) {
            String functionName;
            if (function instanceof Name) {
                functionName = ((Name) function).getName();
            } else {
                functionName = ((QualifiedName) function).getQualifiedName();
            }
            StringLiteral stringLiteral = (StringLiteral) ((PositionalArguments) arguments).getArguments().get(0);
            return new DateTimeLiteral(functionName, stringLiteral.getLexeme());
        } else {
            return new FunctionInvocation(function, arguments);
        }
    }

    private boolean isDateTimeLiteral(Expression function, Arguments arguments) {
        return (
                function instanceof Name && DATE_TIME_LITERAL_NAMES.contains(((Name) function).getName())
                ||
                function instanceof QualifiedName && DATE_TIME_LITERAL_NAMES.contains(((QualifiedName) function).getQualifiedName())
               )
               && arguments instanceof PositionalArguments
               && ((PositionalArguments) arguments).getArguments().size() == 1
               && ((PositionalArguments) arguments).getArguments().get(0) instanceof StringLiteral;
    }

    public NamedArguments toNamedArguments(Map<String, Expression> arguments) {
        return new NamedArguments(arguments);
    }

    public PositionalArguments toPositionalArguments(List<Expression> arguments) {
        return new PositionalArguments(arguments);
    }

    public TypeExpression toNamedTypeExpression(String qualifiedName) {
        return new NamedTypeExpression(qualifiedName);
    }

    public TypeExpression toNamedTypeExpression(Expression exp) {
        if (exp instanceof Name) {
            return toNamedTypeExpression(((Name) exp).getName());
        } else if (exp instanceof QualifiedName) {
            return toNamedTypeExpression(((QualifiedName) exp).getQualifiedName());
        } else if (exp instanceof PathExpression) {
            return toNamedTypeExpression(((PathExpression) exp).getPath());
        } else {
            throw new SemanticErrorException("Not supported" + exp.toString());
        }
    }

    public TypeExpression toContextTypeExpression(List<Pair<String, TypeExpression>> members) {
        return new ContextTypeExpression(members);
    }

    public TypeExpression toRangeTypeExpression(TypeExpression elementType) {
        return new RangeTypeExpression(elementType);
    }

    public TypeExpression toFunctionTypeExpression(List<TypeExpression> parameters, TypeExpression returnType) {
        return new FunctionTypeExpression(parameters, returnType);
    }

    public TypeExpression toListTypeExpression(TypeExpression elementType) {
        return new ListTypeExpression(elementType);
    }

    public TypeExpression toTypeExpression(String typeName, TypeExpression elementType) {
        if ("range".equals(typeName)) {
            return new RangeTypeExpression(elementType);
        } else if ("list".equals(typeName)) {
            return new ListTypeExpression(elementType);
        } else {
            throw new SemanticErrorException(String.format("Not supported type '%s'", typeName));
        }
    }
}
