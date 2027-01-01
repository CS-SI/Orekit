/* Copyright 2022-2026 Romain Serra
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

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.orekit.estimation.measurements.Range;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.events.functions.EventFunction;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EventBasedMeasurementFilterTest {

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void testTest(final boolean filteringIn) {
        // GIVEN
        final SpacecraftState spacecraftState = mock();
        final EventFunction eventFunction = mock();
        when(eventFunction.value(spacecraftState)).thenReturn(filteringIn ? 1. : -1.);
        final EventBasedMeasurementFilter<Range> filter = new EventBasedMeasurementFilter<>(eventFunction);
        final Range range = mock();
        // WHEN
        final boolean actual = filter.test(range, new SpacecraftState[] {spacecraftState});
        // THEN
        assertEquals(filteringIn, actual);
    }
}
