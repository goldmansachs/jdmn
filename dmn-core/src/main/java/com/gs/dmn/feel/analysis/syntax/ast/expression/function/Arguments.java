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
import com.gs.dmn.feel.analysis.syntax.ast.Element;
import com.gs.dmn.feel.analysis.syntax.ast.expression.Expression;
import org.apache.commons.lang3.function.TriFunction;

public abstract class Arguments<T> extends Element<T> {
    // API for initial status
    public abstract boolean isEmpty();

    public abstract ArgumentTypes<T> getSignature();

    public abstract void setOriginalArguments(TranslatedArguments<T> originalTranslatedArguments);

    // API during and after conversion
    public abstract void setArgumentConversions(ArgumentConversions<T> argumentConversions);

    public abstract void setConvertedArgumentTypes(ArgumentTypes<T> argumentTypes);

    public abstract TranslatedArguments<T> convertArguments(TriFunction<Object, Conversion<T>, ModelCoordinates, Object> convertArgument, ModelCoordinates coordinates);

    public abstract T getArgumentType(int position, String name);

    public abstract Expression<T> getArgument(int position, String name);
}
