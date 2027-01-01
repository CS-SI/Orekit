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
package org.orekit.forces.maneuvers.trigger;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.orekit.propagation.events.DetectorModifier;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.events.handlers.EventHandler;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class ManeuverTriggerDetectorTest {

    @Test
    void testGetHandler() {
        // GIVEN
        final EventDetector mockedDetector = Mockito.mock();
        final EventHandler mockedHandler = Mockito.mock();
        final ManeuverTriggerDetector<?> triggerDetector = new ManeuverTriggerDetector<>(mockedDetector, mockedHandler);
        // WHEN
        final EventHandler handler = triggerDetector.getHandler();
        // THEN
        assertEquals(mockedHandler, handler);
    }

    @Test
    void testGetDetector() {
        // GIVEN
        final EventDetector mockedDetector = Mockito.mock();
        final EventHandler mockedHandler = Mockito.mock();
        // WHEN
        final ManeuverTriggerDetector<?> triggerDetector = new ManeuverTriggerDetector<>(mockedDetector, mockedHandler);
        final EventDetector detector = triggerDetector.getDetector();
        // THEN
        assertInstanceOf(DetectorModifier.class, triggerDetector);
        assertEquals(mockedDetector, detector);
    }
}
