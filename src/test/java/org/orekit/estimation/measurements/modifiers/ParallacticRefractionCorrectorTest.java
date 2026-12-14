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

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.MathUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.orekit.bodies.GeodeticPoint;
import org.orekit.frames.TopocentricFrame;
import org.orekit.utils.Constants;
import org.orekit.utils.TrackingCoordinates;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ParallacticRefractionCorrectorTest {

    @Test
    void testConstructor() {
        // GIVEN
        final TopocentricFrame topocentricFrame = mockTopocentric();
        // WHEN
        final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector(topocentricFrame);
        // THEN
        assertEquals(ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX,  corrector.getRefractionIndex());
        assertEquals(ParallacticRefractionCorrector.DEFAULT_ATMOSPHERIC_SCALE_HEIGHT, corrector.getTroposphericScaleHeight());
    }

    @Test
    void testStationAltitude() {
        // GIVEN
        final TopocentricFrame hithTopocentricFrame = mockTopocentric(1000.);
        final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector(hithTopocentricFrame);
        final double elevation = FastMath.toRadians(10.);
        final double range = 100e3;
        final TrackingCoordinates coordinates = new TrackingCoordinates(0., elevation, range);
        // WHEN
        final double correction = corrector.computeCorrection(coordinates);
        // THEN
        final TopocentricFrame sealLevelTopocentricFrame = mockTopocentric(0.);
        final double expectedValue = new ParallacticRefractionCorrector(sealLevelTopocentricFrame).computeCorrection(coordinates);
        assertNotEquals(expectedValue, correction);
    }

    @ParameterizedTest
    @ValueSource(doubles = {1e10, Double.POSITIVE_INFINITY})
    void testValueInfiniteDistance(final double range) {
        // GIVEN
        final TopocentricFrame topocentricFrame = mockTopocentric();
        final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector(topocentricFrame, ParallacticRefractionCorrector.DEFAULT_ATMOSPHERIC_SCALE_HEIGHT,
                ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX);
        final TrackingCoordinates coordinates = new TrackingCoordinates(0., 0.01, range);
        // WHEN
        final double correction = corrector.computeCorrection(coordinates);
        // THEN
        assertEquals(0., FastMath.toDegrees(correction), 0.1 / 3600.);
    }

    @ParameterizedTest
    @ValueSource(doubles = {100e3, 1000e3, 100000e3})
    void testValueZenith(final double range) {
        // GIVEN
        final TopocentricFrame topocentricFrame = mockTopocentric();
        final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector(topocentricFrame, ParallacticRefractionCorrector.DEFAULT_ATMOSPHERIC_SCALE_HEIGHT,
                ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX);
        final TrackingCoordinates coordinates = new TrackingCoordinates(0., MathUtils.SEMI_PI, range);
        // WHEN
        final double correction = corrector.computeCorrection(coordinates);
        // THEN
        assertEquals(0., FastMath.toDegrees(correction));
    }

    @ParameterizedTest
    @ValueSource(doubles = {20., 30., 40., 50., 70., 80., 89.})
    void testValueCloseRangeKaplan(final double elevationInDegrees) {
        // GIVEN
        final double range = 300e3;
        final TopocentricFrame topocentricFrame = mockTopocentric();
        final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector(topocentricFrame, ParallacticRefractionCorrector.DEFAULT_ATMOSPHERIC_SCALE_HEIGHT,
                ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX);
        final double elevation = FastMath.toRadians(elevationInDegrees);
        final TrackingCoordinates coordinates = new TrackingCoordinates(0., elevation, range);
        // WHEN
        final double correction = corrector.computeCorrection(coordinates);
        // THEN
        final double expectedDifference = computeKaplan(elevation, range);
        assertEquals(FastMath.toDegrees(expectedDifference), FastMath.toDegrees(correction), 1.0 / 3600.);
    }

    @ParameterizedTest
    @ValueSource(doubles = {300e3, 400e3, 500e3, 800e3, 1000e3, 1500e3, 2000e3, 10000e3, 40000e3})
    void testValueMediumElevationKaplan(final double range) {
        // GIVEN
        final TopocentricFrame topocentricFrame = mockTopocentric();
        final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector(topocentricFrame, ParallacticRefractionCorrector.DEFAULT_ATMOSPHERIC_SCALE_HEIGHT,
                ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX);
        final double elevation = FastMath.toRadians(20.);
        final TrackingCoordinates coordinates = new TrackingCoordinates(0., elevation, range);
        // WHEN
        final double correction = corrector.computeCorrection(coordinates);
        // THEN
        final double expectedDifference = computeKaplan(elevation, range);
        assertEquals(FastMath.toDegrees(expectedDifference), FastMath.toDegrees(correction), 1.0 / 3600.);
    }

    @ParameterizedTest
    @ValueSource(doubles = {100e3, 200e3, 300e3, 400e3, 500e3, 1000e3, 2000e3, 10000e3, 40000e3})
    void testValueHighElevationKaplan(final double range) {
        // GIVEN
        final TopocentricFrame topocentricFrame = mockTopocentric();
        final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector(topocentricFrame, ParallacticRefractionCorrector.DEFAULT_ATMOSPHERIC_SCALE_HEIGHT,
                ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX);
        final double elevation = FastMath.toRadians(70.);
        final TrackingCoordinates coordinates = new TrackingCoordinates(0., elevation, range);
        // WHEN
        final double correction = corrector.computeCorrection(coordinates);
        // THEN
        final double expectedDifference = computeKaplan(elevation, range);
        assertEquals(FastMath.toDegrees(expectedDifference), FastMath.toDegrees(correction), 0.1 / 3600.);
    }

    private static double computeKaplan(final double elevation, final double distance) {
        // Kaplan's formula: Eq. (3) in Kaplan, Atmospheric Refraction of Light from Nearby Objects in Space, 2014
        final double s = ParallacticRefractionCorrector.DEFAULT_ATMOSPHERIC_SCALE_HEIGHT;
        final double altitude = distance * FastMath.sin(elevation);  // flat Earth
        final double z = MathUtils.SEMI_PI - elevation;
        final double zPrime = FastMath.asin(FastMath.sin(z) / ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX);
        final double correctedElevation = MathUtils.SEMI_PI - FastMath.atan((s / altitude) * FastMath.tan(zPrime) + (1. - s / altitude) * FastMath.tan(z));
        return correctedElevation - elevation;
    }

    private TopocentricFrame mockTopocentric() {
        return mockTopocentric(0.);
    }

    private TopocentricFrame mockTopocentric(final double altitude) {
        final TopocentricFrame topocentricFrame = mock();
        when(topocentricFrame.getCartesianPoint()).thenReturn(new Vector3D(Constants.WGS84_EARTH_EQUATORIAL_RADIUS, 0., 0.));
        final GeodeticPoint point = mock();
        when(point.getAltitude()).thenReturn(altitude);
        when(topocentricFrame.getPoint()).thenReturn(point);
        return topocentricFrame;
    }
}
