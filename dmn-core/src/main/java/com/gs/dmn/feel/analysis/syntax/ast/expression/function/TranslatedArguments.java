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

import java.util.List;

// Arguments is a list of values passed to a function after the evaluation of the expressions in the argument list.
public abstract class TranslatedArguments {
    // Order arguments based on the order of the formal parameters
    public abstract List<Object> argumentList(List<Parameter> formalParameters);
}
