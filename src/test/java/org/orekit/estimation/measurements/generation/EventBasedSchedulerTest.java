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
package org.orekit.estimation.measurements.generation;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.orekit.propagation.Propagator;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.events.functions.EventFunction;
import org.orekit.time.DatesSelector;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

class EventBasedSchedulerTest {

    @Test
    void testConstructorEventFunction() {
        // GIVEN
        final RangeBuilder rangeBuilder = mock();
        final DatesSelector selector = mock();
        final EventFunction eventFunction = (state -> 0.);
        final List<EventDetector> detectors = new ArrayList<>();
        final Propagator propagator = mock();
        doAnswer(invocation -> detectors.add(invocation.getArgument(0)))
                .when(propagator).addEventDetector(any(EventDetector.class));
        // WHEN
        new EventBasedScheduler<>(rangeBuilder, selector, propagator, eventFunction);
        // THEN
        assertEquals(detectors.getFirst().getEventFunction(), eventFunction);
    }
}
