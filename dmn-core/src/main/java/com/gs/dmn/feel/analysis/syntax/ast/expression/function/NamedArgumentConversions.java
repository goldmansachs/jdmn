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

import com.gs.dmn.feel.analysis.syntax.ConversionKind;

import java.util.*;

public class NamedArgumentConversions<T> extends ArgumentConversions<T> {
    public static <T> NamedArgumentConversions<T> toNamedParameterConversions(PositionalArgumentConversions<T> candidateParameterConversions, List<FormalParameter<T>> formalParameters) {
        NamedArgumentConversions<T> matchParameterConversions = new NamedArgumentConversions<>(formalParameters);
        List<Conversion<T>> conversions = candidateParameterConversions.getConversions(formalParameters);
        for (int i = 0; i< formalParameters.size(); i++) {
            FormalParameter<T> p = formalParameters.get(i);
            matchParameterConversions.add(p.getName(), conversions.get(i));
        }
        return matchParameterConversions;
    }

    private final Map<String, Conversion<T>> conversions;

    public NamedArgumentConversions() {
        this(new LinkedHashMap<>());
    }

    public NamedArgumentConversions(Map<String, Conversion<T>> conversions) {
        if (conversions == null) {
            conversions = new LinkedHashMap<>();
        }
        this.conversions = conversions;
    }

    public NamedArgumentConversions(List<FormalParameter<T>> parameters) {
        this.conversions = new LinkedHashMap<>();
        for (FormalParameter<T> parameter: parameters) {
            this.conversions.put(parameter.getName(), new Conversion<>(ConversionKind.NONE, parameter.getType()));
        }
    }

    public Map<String, Conversion<T>> getConversions() {
        return this.conversions;
    }

    public void add(String key, Conversion<T> conversion) {
        this.conversions.put(key, conversion);
    }

    @Override
    public List<Conversion<T>> getConversions(List<FormalParameter<T>> formalParameters) {
        List<Conversion<T>> conversions = new ArrayList<>();
        for(FormalParameter<T> parameter: formalParameters) {
            conversions.add(this.conversions.get(parameter.getName()));
        }
        return conversions;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        NamedArgumentConversions<?> that = (NamedArgumentConversions<?>) o;
        return Objects.equals(this.conversions, that.conversions);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.conversions);
    }

    @Override
    public String toString() {
        return String.format("%s(%s)", getClass().getSimpleName(), this.conversions);
    }
}
