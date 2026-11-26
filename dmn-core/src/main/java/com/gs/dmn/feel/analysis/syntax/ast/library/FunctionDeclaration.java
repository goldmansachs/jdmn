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
package com.gs.dmn.feel.analysis.syntax.ast.library;

import com.gs.dmn.el.analysis.semantics.type.Type;
import com.gs.dmn.feel.analysis.syntax.ast.Element;
import com.gs.dmn.feel.analysis.syntax.ast.Visitor;
import com.gs.dmn.feel.analysis.syntax.ast.expression.function.FormalParameter;
import com.gs.dmn.feel.analysis.syntax.ast.expression.type.TypeExpression;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public class FunctionDeclaration extends Element {
    private final String name;
    private final List<FormalParameter> formalParameters = new ArrayList<>();
    private final TypeExpression returnTypeExpression;
    private Type type;

    public FunctionDeclaration(String name, List<FormalParameter> formalParameters, TypeExpression returnTypeExpression) {
        this.name = name;
        if (formalParameters != null) {
            this.formalParameters.addAll(formalParameters);
        }
        this.returnTypeExpression = returnTypeExpression;
    }

    public String getName() {
        return name;
    }

    public List<FormalParameter> getFormalParameters() {
        return this.formalParameters;
    }

    public TypeExpression getReturnTypeExpression() {
        return this.returnTypeExpression;
    }

    public Type getType() {
        return type;
    }

    public void setType(Type type) {
        this.type = type;
    }

    @Override
    public <C, R> R accept(Visitor<C, R> visitor, C context) {
        return visitor.visit(this, context);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        FunctionDeclaration that = (FunctionDeclaration) o;
        return Objects.equals(name, that.name) && Objects.equals(formalParameters, that.formalParameters) && Objects.equals(returnTypeExpression, that.returnTypeExpression);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name, formalParameters, returnTypeExpression);
    }

    @Override
    public String toString() {
        String parameters = this.formalParameters.stream().map(FormalParameter::toString).collect(Collectors.joining(","));
        return String.format("%s(%s, %s)", name, parameters, returnTypeExpression);
    }
}
