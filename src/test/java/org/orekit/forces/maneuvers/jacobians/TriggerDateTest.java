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
package org.orekit.forces.maneuvers.jacobians;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class TriggerDateTest {

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void testGetter(final boolean isMassInStm) {
        // GIVEN
        final String stmName = "stm";
        final String triggerName = "trigger";
        // WHEN
        final TriggerDate triggerDate = new TriggerDate(stmName, triggerName, true, null, 1., isMassInStm);
        // THEN
        assertEquals(triggerName, triggerDate.getName());
        if (isMassInStm) {
            assertNull(triggerDate.getMassDepletionDelay());
        } else {
            assertNotNull(triggerDate.getMassDepletionDelay());
        }
    }

    @Test
    void testConstructor() {
        // GIVEN
        // WHEN
        final TriggerDate triggerDate = new TriggerDate("stmName", "triggerName", true, null, 1.);
        // THEN
        assertNotNull(triggerDate.getMassDepletionDelay());
    }
}
