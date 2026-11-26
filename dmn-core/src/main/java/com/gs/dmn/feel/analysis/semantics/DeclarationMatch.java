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
package com.gs.dmn.feel.analysis.semantics;

import com.gs.dmn.context.environment.Declaration;
import com.gs.dmn.feel.analysis.syntax.ast.expression.function.ArgumentConversions;
import com.gs.dmn.feel.analysis.syntax.ast.expression.function.ArgumentTypes;

public class DeclarationMatch {
    private final Declaration declaration;
    private final ArgumentTypes argumentTypes;
    private final ArgumentConversions argumentConversions;

    public DeclarationMatch(Declaration declaration, ArgumentTypes argumentTypes, ArgumentConversions argumentConversions) {
        this.declaration = declaration;
        this.argumentTypes = argumentTypes;
        this.argumentConversions = argumentConversions;
    }

    public Declaration getDeclaration() {
        return this.declaration;
    }

    public ArgumentTypes getParameterTypes() {
        return this.argumentTypes;
    }

    public ArgumentConversions getParameterConversions() {
        return this.argumentConversions;
    }

    public String toString() {
        return String.format("%s(%s, %s, %s)", getClass().getSimpleName(), this.declaration, this.argumentTypes, this.argumentConversions);
    }
}
