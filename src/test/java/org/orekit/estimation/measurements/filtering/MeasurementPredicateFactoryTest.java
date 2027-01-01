/* Copyright 2022-2027 Romain Serra
 * Licensed to CS GROUP (CS) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * CS licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.orekit.estimation.measurements.filtering;

import java.util.function.Predicate;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.orekit.estimation.measurements.EstimatedMeasurementBase;
import org.orekit.estimation.measurements.Range;
import org.orekit.propagation.SpacecraftState;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MeasurementPredicateFactoryTest {

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void testToPredicate(final boolean expected) {
        // GIVEN
        final MeasurementPredicateFactory predicateFactory = mock();
        when(predicateFactory.toPredicate()).thenCallRealMethod();
        final EstimatedMeasurementBase<Range> estimatedMeasurementBase = mock();
        final SpacecraftState[] spacecraftStates = new SpacecraftState[0];
        when(estimatedMeasurementBase.getStates()).thenReturn(spacecraftStates);
        final Range range = mock();
        when(estimatedMeasurementBase.getObservedMeasurement()).thenReturn(range);
        when(predicateFactory.test(range, spacecraftStates)).thenReturn(expected);
        // WHEN
        final Predicate<EstimatedMeasurementBase<Range>> predicate = predicateFactory.toPredicate();
        // THEN
        final boolean actual = predicate.test(estimatedMeasurementBase);
        assertEquals(expected, actual);
    }
}
