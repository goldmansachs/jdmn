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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

public class NamedArguments<T> extends Arguments<T> {
    private final Map<String, Expression<T>> arguments;
    private NamedTranslatedArguments<T> originalArguments;
    private NamedArgumentConversions<T> parameterConversions;
    private NamedArgumentTypes<T> argumentTypes;
    private NamedTranslatedArguments<T> convertedArguments;

    public NamedArguments(Map<String, Expression<T>> params) {
        if (params == null) {
            params = new LinkedHashMap<>();
        }
        this.arguments = params;
    }

    public Map<String, Expression<T>> getArguments() {
        return this.arguments;
    }

    @Override
    public boolean isEmpty() {
        return this.arguments.isEmpty();
    }

    @Override
    public ArgumentTypes<T> getSignature() {
        Map<String, T> signature = new LinkedHashMap<>();
        this.arguments.forEach((key, value) -> signature.put(key, value.getType()));
        return new NamedArgumentTypes<>(signature);
    }

    @Override
    public void setOriginalArguments(TranslatedArguments<T> originalTranslatedArguments) {
        this.originalArguments = (NamedTranslatedArguments<T>) originalTranslatedArguments;
    }

    @Override
    public void setArgumentConversions(ArgumentConversions<T> argumentConversions) {
        this.parameterConversions = (NamedArgumentConversions<T>) argumentConversions;
    }

    @Override
    public void setConvertedArgumentTypes(ArgumentTypes<T> argumentTypes) {
        this.argumentTypes = (NamedArgumentTypes<T>) argumentTypes;
    }

    @Override
    public TranslatedArguments<T> convertArguments(TriFunction<Object, Conversion<T>, ModelCoordinates, Object> convertArgument, ModelCoordinates coordinates) {
        if (requiresConversion()) {
            this.convertedArguments = new NamedTranslatedArguments<>();
            for (Map.Entry<String, Conversion<T>> entry : this.parameterConversions.getConversions().entrySet()) {
                String key = entry.getKey();
                Object arg = this.originalArguments.getArguments().get(key);
                Conversion<T> conversion = entry.getValue();
                Object convertedArg = convertArgument.apply(arg, conversion, coordinates);
                this.convertedArguments.add(key, convertedArg);
            }
        } else {
            this.convertedArguments = this.originalArguments;
        }
        return this.convertedArguments;
    }

    @Override
    public Expression<T> getArgument(int position, String name) {
        return this.arguments.get(name);
    }

    @Override
    public T getArgumentType(int position, String name) {
        Expression<T> expression = this.getArguments().get(name);
        if (expression == null) {
            throw new DMNRuntimeException(String.format("Cannot find parameter '%s'", name));
        }
        return expression.getType();
    }

    private boolean requiresConversion() {
        if (this.parameterConversions == null) {
            return false;
        }
        return this.parameterConversions.getConversions().values().stream().anyMatch(c -> c.getKind() != ConversionKind.NONE);
    }

    @Override
    public <C, R> R accept(Visitor<T, C, R> visitor, C context) {
        return visitor.visit(this, context);
    }

    @Override
    public String toString() {
        String opd = this.arguments.entrySet().stream().map(e -> String.format("%s : %s", e.getKey(), e.getValue().toString())).collect(Collectors.joining(", "));
        return String.format("%s(%s)", getClass().getSimpleName(), opd);
    }

}
