/* Copyright 2022-2026 Romain Serra
 * Licensed to CS GROUP (CS) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * Mark Rutten licenses this file to You under the Apache License, Version 2.0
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
package org.orekit.estimation.measurements.modifiers;

import org.hipparchus.util.FastMath;
import org.hipparchus.util.MathUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ParallacticRefractionCorrectorTest {

    @Test
    void testConstructor() {
        // GIVEN
        final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector();
        final double elevation = FastMath.toRadians(10.);
        final double range = 100e3;
        // WHEN
        final double correction = corrector.computeCorrection(elevation, range);
        // THEN
        final double expectedValue = new ParallacticRefractionCorrector(8e3, 1.000292).computeCorrection(elevation, range);
        assertEquals(expectedValue, correction, 1e-12);
    }

    @ParameterizedTest
    @ValueSource(doubles = {20., 30., 40., 50., 70., 80.})
    void testValueCloseRangeKaplan(final double elevationInDegrees) {
        // GIVEN
        final double range = 100e3;
        final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector(ParallacticRefractionCorrector.DEFAULT_TROPOSPHERE_ALTITUDE,
                ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX);
        final double elevation = FastMath.toRadians(elevationInDegrees);
        // WHEN
        final double correction = corrector.computeCorrection(elevation, range);
        // THEN
        final double expectedDifference = computeKaplan(elevation, range);
        assertEquals(FastMath.toDegrees(expectedDifference), FastMath.toDegrees(correction), 1. / 3600.);
    }

    @ParameterizedTest
    @ValueSource(doubles = {200e3, 400e3, 500e3, 1000e3, 2000e3})
    void testValueLowElevationKaplan(final double range) {
        // GIVEN
        final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector(ParallacticRefractionCorrector.DEFAULT_TROPOSPHERE_ALTITUDE,
                ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX);
        final double elevation = FastMath.toRadians(10.);
        // WHEN
        final double correction = corrector.computeCorrection(elevation, range);
        // THEN
        final double expectedDifference = computeKaplan(elevation, range);
        assertEquals(FastMath.toDegrees(expectedDifference), FastMath.toDegrees(correction), 1. / 3600.);
    }

    private static double computeKaplan(final double elevation, final double distance) {
        // Kaplan's formula: Eq. (3)
        final double s = ParallacticRefractionCorrector.DEFAULT_TROPOSPHERE_ALTITUDE;
        final double altitude = distance * FastMath.sin(elevation);
        final double z = MathUtils.SEMI_PI - elevation;
        final double zPrime = FastMath.asin(FastMath.sin(z) / ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX);
        final double correctedElevation = MathUtils.SEMI_PI - FastMath.atan((s / altitude) * FastMath.tan(zPrime) + (1. - s / altitude) * FastMath.tan(z));
        return correctedElevation - elevation;
    }
}
