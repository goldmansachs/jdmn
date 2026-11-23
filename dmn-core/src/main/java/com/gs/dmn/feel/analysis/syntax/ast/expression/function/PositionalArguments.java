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
package com.gs.dmn.feel.analysis.syntax.ast.expression.function;

import com.gs.dmn.ModelCoordinates;
import com.gs.dmn.feel.analysis.syntax.ConversionKind;
import com.gs.dmn.feel.analysis.syntax.ast.Visitor;
import com.gs.dmn.feel.analysis.syntax.ast.expression.Expression;
import com.gs.dmn.runtime.DMNRuntimeException;
import org.apache.commons.lang3.function.TriFunction;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class PositionalArguments<T> extends Arguments<T> {
    private final List<Expression<T>> arguments;
    private PositionalTranslatedArguments<T> originalArguments;
    private PositionalArgumentConversions<T> parameterConversions;
    private PositionalArgumentTypes<T> argumentTypes;
    private PositionalTranslatedArguments<T> convertedArguments;

    public PositionalArguments(List<Expression<T>> params) {
        if (params == null) {
            params = new ArrayList<>();
        }
        this.arguments = params;
    }

    public List<Expression<T>> getArguments() {
        return this.arguments;
    }

    @Override
    public boolean isEmpty() {
        return this.arguments.isEmpty();
    }

    @Override
    public ArgumentTypes<T> getSignature() {
        return new PositionalArgumentTypes<>(this.arguments.stream().map(Expression::getType).collect(Collectors.toList()));
    }

    @Override
    public void setOriginalArguments(TranslatedArguments<T> originalTranslatedArguments) {
        this.originalArguments = (PositionalTranslatedArguments<T>) originalTranslatedArguments;
    }

    @Override
    public void setArgumentConversions(ArgumentConversions<T> argumentConversions) {
        this.parameterConversions = (PositionalArgumentConversions<T>) argumentConversions;
    }

    @Override
    public void setConvertedArgumentTypes(ArgumentTypes<T> argumentTypes) {
        this.argumentTypes = (PositionalArgumentTypes<T>) argumentTypes;
    }

    @Override
    public TranslatedArguments<T> convertArguments(TriFunction<Object, Conversion<T>, ModelCoordinates, Object> convertArgument, ModelCoordinates coordinates) {
        if (requiresConversion()) {
            this.convertedArguments = new PositionalTranslatedArguments<>();
            for (int i = 0; i < this.parameterConversions.getConversions().size(); i++) {
                Object arg = this.originalArguments.getArguments().get(i);
                Conversion<T> conversion = this.parameterConversions.getConversions().get(i);
                Object convertedArg = convertArgument.apply(arg, conversion, coordinates);
                this.convertedArguments.add(convertedArg);
            }
        } else {
            this.convertedArguments = this.originalArguments;
        }
        return this.convertedArguments;
    }

    @Override
    public Expression<T> getArgument(int position, String name) {
        if (0 > position || position > this.arguments.size()) {
            return null;
        } else {
            return this.arguments.get(position);
        }
    }

    @Override
    public T getArgumentType(int position, String name) {
        if (0 > position || position > this.arguments.size()) {
            return null;
        } else {
            Expression<T> expression = this.arguments.get(position);
            if (expression == null) {
                throw new DMNRuntimeException(String.format("Cannot find parameter '%s'", name));
            }
            return expression.getType();
        }
    }

    private boolean requiresConversion() {
        if (this.parameterConversions == null) {
            return false;
        }
        return this.parameterConversions.getConversions().stream().anyMatch(c -> c.getKind() != ConversionKind.NONE);
    }

    @Override
    public <C, R> R accept(Visitor<T, C, R> visitor, C context) {
        return visitor.visit(this, context);
    }

    @Override
    public String toString() {
        String opd = this.arguments.stream().map(Object::toString).collect(Collectors.joining(", "));
        return String.format("%s(%s)", getClass().getSimpleName(), opd);
    }
}
