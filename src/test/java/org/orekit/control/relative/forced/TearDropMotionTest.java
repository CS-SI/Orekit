/* Copyright 2002-2026 CS GROUP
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
package org.orekit.control.relative.forced;

import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.Utils;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.LOFType;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.List;

class TearDropMotionTest {

    private static final double MEAN_MOTION = 0.0011569;

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    /** Waypoints are located at the maneuver point and spaced by the teardrop duration. */
    @Test
    void testWaypoints() {
        final int numberOfOrbits = 5;
        final AbsoluteDate injectionDate = AbsoluteDate.J2000_EPOCH.shiftedBy(1000.);
        final TearDropMotion tearDrop = new TearDropMotion(MEAN_MOTION, 50, 100, numberOfOrbits, injectionDate);
        final double period = tearDrop.computeRelativeOrbitalPeriod();
        final List<TimeStampedPVCoordinates> waypoints = tearDrop.waypoints();

        Assertions.assertEquals(LOFType.QSW, tearDrop.getLOF());
        Assertions.assertEquals(numberOfOrbits + 1, waypoints.size());
        for (int i = 0; i < waypoints.size(); i++) {
            Assertions.assertEquals(0., waypoints.get(i).getDate().durationFrom(injectionDate.shiftedBy(i * period)),
                                    1e-9);
            TestUtils.validateVector3D(new Vector3D(100, 0, 0), waypoints.get(i).getPosition(), 0);
        }
    }

    /** The solution must cancel the equation to solve. */
    @Test
    void testPeriodIsRoot() {
        final double a = new TearDropMotion(MEAN_MOTION, 50, 100, 1, AbsoluteDate.J2000_EPOCH)
                                         .computeRelativeOrbitalPeriod() * MEAN_MOTION;
        final double value = 2 * (3 * a * FastMath.sin(a / 2) + 4 * FastMath.cos(a) - 4) /
                             (3 * a * FastMath.sin(a) + 8 * FastMath.cos(a) - 8) - 0.5;
        Assertions.assertEquals(0., value, 1e-10);
    }

    /** Same sign requires |turn-around| < |maneuver|; opposite sign is unbounded. */
    @Test
    void testInvalidTurnAroundDistance() {
        for (final double[] distances : new double[][] {{100, 100}, {150, 100}, {-150, -100}}) {
            final OrekitException exception = Assertions.assertThrows(OrekitException.class, () ->
                            new TearDropMotion(MEAN_MOTION, distances[0], distances[1], 1, AbsoluteDate.J2000_EPOCH));
            Assertions.assertEquals(OrekitMessages.INVALID_TEARDROP_TURN_AROUND_DISTANCE, exception.getSpecifier());
        }
        Assertions.assertDoesNotThrow(() -> new TearDropMotion(MEAN_MOTION, -1000, 100, 1, AbsoluteDate.J2000_EPOCH)
                        .computeRelativeOrbitalPeriod());
    }

    @Test
    void testTooFewIterations() {
        final TearDropMotion tearDrop = new TearDropMotion(MEAN_MOTION, 50, 100, 1, AbsoluteDate.J2000_EPOCH)
                        .withTolerance(0.).withMaxIterations(1);
        Assertions.assertThrows(MathIllegalStateException.class, tearDrop::computeRelativeOrbitalPeriod);
    }

    /** A null maneuver distance is rejected. */
    @Test
    void testZeroManeuverDistance() {
        final OrekitException exception = Assertions.assertThrows(OrekitException.class, () ->
                        new TearDropMotion(MEAN_MOTION, 50, 0, 1, AbsoluteDate.J2000_EPOCH));
        Assertions.assertEquals(OrekitMessages.NULL_TEARDROP_MANEUVER_DISTANCE, exception.getSpecifier());
    }

    /** At least one teardrop is required. */
    @Test
    void testInvalidNumberOfTearDrops() {
        for (final int numberOfTearDrops : new int[] {0, -1}) {
            final OrekitException exception = Assertions.assertThrows(OrekitException.class, () ->
                            new TearDropMotion(MEAN_MOTION, 50, 100, numberOfTearDrops, AbsoluteDate.J2000_EPOCH));
            Assertions.assertEquals(OrekitMessages.NOT_STRICTLY_POSITIVE, exception.getSpecifier());
        }
        Assertions.assertDoesNotThrow(() -> new TearDropMotion(MEAN_MOTION, 50, 100, 1, AbsoluteDate.J2000_EPOCH));
    }
}
