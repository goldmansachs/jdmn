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
package com.gs.dmn.tck;

import com.gs.dmn.el.analysis.semantics.type.Parameter;
import com.gs.dmn.tck.ast.ValueType;

public class ParameterInputNodeInfo extends InputNodeInfo {
    private final Parameter parameter;

    public ParameterInputNodeInfo(String nodeName, Parameter parameter, ValueType value) {
        super(InputNodeInfo.PARAMETER_TYPE, nodeName, value);
        this.parameter = parameter;
    }

    public Parameter getParameter() {
        return parameter;
    }
}
