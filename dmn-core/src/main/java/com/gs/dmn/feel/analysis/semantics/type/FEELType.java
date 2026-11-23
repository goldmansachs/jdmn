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
package com.gs.dmn.feel.analysis.semantics.type;

import com.gs.dmn.el.analysis.semantics.type.ListType;
import com.gs.dmn.el.analysis.semantics.type.NamedType;
import com.gs.dmn.el.analysis.semantics.type.*;
import com.gs.dmn.feel.analysis.syntax.ConversionKind;
import com.gs.dmn.runtime.DMNRuntimeException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.gs.dmn.feel.analysis.syntax.ConversionKind.*;

public interface FEELType extends Type {
    static ConversionKind conversionKind(Type expectedType, Type actualType) {
        expectedType = Type.extractTypeFromConstraint(expectedType);
        actualType = Type.extractTypeFromConstraint(actualType);
        // Check when conversion is not needed
        if (Type.same(actualType, expectedType)) {
            // Same type, no conversion
            return NONE;
        }
        // Check upper and lower bounds
        if (Type.isAny(expectedType)) {
            // All types conform to Any type
            return NONE;
        }
        if (Type.isNullType(actualType)) {
            // Null type conforms to all types
            return NONE;
        }

        // Check data types
        if (expectedType instanceof DataType && actualType instanceof DataType) {
            if (Type.conformsTo(actualType, expectedType)) {
                return NONE;
            } else if (expectedType instanceof DurationType && actualType instanceof DurationType) {
                // Ignore duration variants
                return NONE;
            }
        } else if (expectedType instanceof EnumerationType && actualType instanceof EnumerationType) {
            if (Type.conformsTo(actualType, expectedType)) {
                return NONE;
            }
        } else if (expectedType instanceof RangeType && actualType instanceof RangeType) {
            if (Type.conformsTo(actualType, expectedType)) {
                return NONE;
            }
        } else if (expectedType instanceof CompositeDataType && actualType instanceof CompositeDataType) {
            ConversionKind kind = compositeConversionKind(actualType, expectedType, TO_ITEM_DEFINITION);
            if (kind != null) {
                return kind;
            }
        } else if (expectedType instanceof ListType && actualType instanceof ListType) {
            Type expectedElementType = ((ListType) expectedType).getElementType();
            Type actualElementType = ((ListType) actualType).getElementType();
            ConversionKind kind = compositeConversionKind(actualElementType, expectedElementType, TO_LIST_OF_ITEM_DEFINITION);
            if (kind != null) {
                return kind;
            }
        } else if (expectedType instanceof FunctionType && actualType instanceof FunctionType) {
            if (Type.conformsTo(actualType, expectedType)) {
                return NONE;
            }
        }

        // Check implicit conversions
        if (expectedType instanceof ListType && Type.conformsTo(actualType, ((ListType) expectedType).getElementType())) {
            // actual type conforms to expected list element, convert from element to singleton list
            return ELEMENT_TO_SINGLETON_LIST;
        } else if (actualType instanceof ListType && !Type.equivalentTo(actualType, com.gs.dmn.feel.analysis.semantics.type.ListType.EMPTY_LIST) && Type.conformsTo(((ListType) actualType).getElementType(), expectedType)) {
            // actual element conforms to expected type and not empty list, convert from singleton list to element
            return SINGLETON_LIST_TO_ELEMENT;
        } else if (actualType instanceof DateType && expectedType instanceof DateTimeType) {
            // actual type is Date and expected type is date and time, convert from date to date and time midnight
            return DATE_TO_UTC_MIDNIGHT;
        }

        return CONFORMS_TO;
    }

    private static ConversionKind compositeConversionKind(Type actualElementType, Type expectedElementType, ConversionKind applicableConversion) {
        if (Type.conformsTo(actualElementType, expectedElementType)) {
            // Not the same types, convert
            if (expectedElementType instanceof ItemDefinitionType) {
                if (actualElementType instanceof ItemDefinitionType && ((ItemDefinitionType) expectedElementType).getQName().equals(((ItemDefinitionType) actualElementType).getQName())) {
                    return NONE;
                }
                return applicableConversion;
            }
            return NONE;
        } else {
            // Actual type needs refinement, convert
            if (expectedElementType instanceof ItemDefinitionType && Type.isAny(actualElementType)) {
                return applicableConversion;
            }
        }
        return null;
    }

    static boolean isPrimitiveType(Type type) {
        return FEEL_PRIMITIVE_TYPES.contains(type);
    }

    static String typeName(Type type) {
        if (type instanceof NamedType) {
            return ((NamedType) type).getName();
        } else if (type == ContextType.CONTEXT) {
            return "context";
        } else {
            throw new DMNRuntimeException(String.format("Type '%s' does not have a name", type));
        }
    }

    Set<Type> FEEL_PRIMITIVE_TYPES = Set.of(
            NumberType.NUMBER,
            BooleanType.BOOLEAN,
            StringType.STRING,
            DateType.DATE,
            TimeType.TIME,
            DateTimeType.DATE_AND_TIME, DateTimeType.DATE_TIME_CAMEL, DateTimeType.DATE_TIME,
            DaysAndTimeDurationType.DAYS_AND_TIME_DURATION, DaysAndTimeDurationType.DAY_TIME_DURATION,
            YearsAndMonthsDurationType.YEARS_AND_MONTHS_DURATION, YearsAndMonthsDurationType.YEAR_MONTH_DURATION,
            EnumerationType.ENUMERATION,

            // Abstract types
            AnyType.ANY,
            NullType.NULL,
            ComparableDataType.COMPARABLE,
            TemporalType.TEMPORAL,
            DurationType.DURATION,
            ContextType.CONTEXT
    );

    Set<String> FEEL_TYPE_NAMES = FEEL_PRIMITIVE_TYPES.stream().map(FEELType::typeName).collect(Collectors.toSet());

    Map<String, Type> FEEL_NAME_TO_FEEL_TYPE = new LinkedHashMap<>() {{
        // Primitive types
        put(NumberType.NUMBER.getName(), NumberType.NUMBER);
        put(BooleanType.BOOLEAN.getName(), BooleanType.BOOLEAN);
        put(StringType.STRING.getName(), StringType.STRING);
        put(DateType.DATE.getName(), DateType.DATE);
        put(TimeType.TIME.getName(), TimeType.TIME);
        put(DateTimeType.DATE_TIME_CAMEL.getName(), DateTimeType.DATE_AND_TIME);
        put(DateTimeType.DATE_TIME.getName(), DateTimeType.DATE_AND_TIME);
        put(DateTimeType.DATE_AND_TIME.getName(), DateTimeType.DATE_AND_TIME);
        put(DaysAndTimeDurationType.DAYS_AND_TIME_DURATION.getName(), DaysAndTimeDurationType.DAYS_AND_TIME_DURATION);
        put(DaysAndTimeDurationType.DAY_TIME_DURATION.getName(), DaysAndTimeDurationType.DAYS_AND_TIME_DURATION);
        put(YearsAndMonthsDurationType.YEARS_AND_MONTHS_DURATION.getName(), YearsAndMonthsDurationType.YEARS_AND_MONTHS_DURATION);
        put(YearsAndMonthsDurationType.YEAR_MONTH_DURATION.getName(), YearsAndMonthsDurationType.YEARS_AND_MONTHS_DURATION);
        put(EnumerationType.ENUMERATION.getName(), StringType.STRING);

        // Abstract types
        put(AnyType.ANY.getName(), AnyType.ANY);
        put(NullType.NULL.getName(), NullType.NULL);
        put(TemporalType.TEMPORAL.getName(), TemporalType.TEMPORAL);
        put(DurationType.DURATION.getName(), DurationType.DURATION);
        put(ComparableDataType.COMPARABLE.getName(), ComparableDataType.COMPARABLE);
        // context is equivalent to context<>
        put(typeName(ContextType.CONTEXT), ContextType.CONTEXT);
    }};

    Map<Type, String> FEEL_PRIMITIVE_TYPE_TO_NATIVE_CONVERSION_FUNCTION = new LinkedHashMap<>() {{
        put(NumberType.NUMBER, "number");
        put(BooleanType.BOOLEAN, null);
        put(StringType.STRING, null);
        put(DateType.DATE, "date");
        put(TimeType.TIME, "time");
        put(DateTimeType.DATE_AND_TIME, "dateAndTime");
        put(DateTimeType.DATE_TIME_CAMEL, "dateAndTime");
        put(DateTimeType.DATE_TIME, "dateAndTime");
        put(DaysAndTimeDurationType.DAYS_AND_TIME_DURATION, "duration");
        put(DaysAndTimeDurationType.DAY_TIME_DURATION, "duration");
        put(YearsAndMonthsDurationType.YEARS_AND_MONTHS_DURATION, "duration");
        put(YearsAndMonthsDurationType.YEAR_MONTH_DURATION, "duration");
        put(EnumerationType.ENUMERATION, null);

        put(AnyType.ANY, null);
        put(NullType.NULL, null);
        put(TemporalType.TEMPORAL, null);
        put(DurationType.DURATION, null);
        put(ComparableDataType.COMPARABLE, null);
        put(ContextType.CONTEXT, null);
    }};
}
