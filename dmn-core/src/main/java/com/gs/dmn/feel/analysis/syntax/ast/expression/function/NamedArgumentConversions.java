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

import com.gs.dmn.el.analysis.semantics.type.Parameter;
import com.gs.dmn.feel.analysis.syntax.ConversionKind;

import java.util.*;

public class NamedArgumentConversions extends ArgumentConversions {
    public static  NamedArgumentConversions toNamedParameterConversions(PositionalArgumentConversions candidateParameterConversions, List<Parameter> formalParameters) {
        NamedArgumentConversions matchParameterConversions = new NamedArgumentConversions(formalParameters);
        List<Conversion> conversions = candidateParameterConversions.getConversions(formalParameters);
        for (int i = 0; i< formalParameters.size(); i++) {
            Parameter p = formalParameters.get(i);
            matchParameterConversions.add(p.getName(), conversions.get(i));
        }
        return matchParameterConversions;
    }

    private final Map<String, Conversion> conversions;

    public NamedArgumentConversions() {
        this(new ArrayList<>());
    }

    public NamedArgumentConversions(List<Parameter> parameters) {
        this.conversions = new LinkedHashMap<>();
        for (Parameter parameter: parameters) {
            this.conversions.put(parameter.getName(), new Conversion(ConversionKind.NONE, parameter.getType()));
        }
    }

    public Map<String, Conversion> getConversions() {
        return this.conversions;
    }

    public void add(String key, Conversion conversion) {
        this.conversions.put(key, conversion);
    }

    @Override
    public List<Conversion> getConversions(List<Parameter> formalParameters) {
        List<Conversion> conversions = new ArrayList<>();
        for(Parameter parameter: formalParameters) {
            conversions.add(this.conversions.get(parameter.getName()));
        }
        return conversions;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        NamedArgumentConversions that = (NamedArgumentConversions) o;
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
