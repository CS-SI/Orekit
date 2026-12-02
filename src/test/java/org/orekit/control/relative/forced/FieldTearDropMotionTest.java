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
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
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
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.TimeStampedFieldPVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.List;

class FieldTearDropMotionTest {

    private static final double MEAN_MOTION = 0.0011569;

    private static final Binary64Field FIELD = Binary64Field.getInstance();

    private static final FieldAbsoluteDate<Binary64> EPOCH = new FieldAbsoluteDate<>(FIELD, AbsoluteDate.J2000_EPOCH);

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    private static FieldTearDropMotion<Binary64> field(final double turnAround, final double maneuver,
                                                       final int numberOfOrbits, final FieldAbsoluteDate<Binary64> date) {
        return new FieldTearDropMotion<>(new Binary64(MEAN_MOTION), new Binary64(turnAround), new Binary64(maneuver),
                                         numberOfOrbits, date);
    }

    /** Waypoints must be identical to the ones of the double variant. */
    @Test
    void testWaypoints() {
        final int numberOfOrbits = 5;
        final FieldAbsoluteDate<Binary64> injectionDate = EPOCH.shiftedBy(1000.);
        final FieldTearDropMotion<Binary64> tearDrop = field(50, 100, numberOfOrbits, injectionDate);
        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints = tearDrop.waypoints();
        final List<TimeStampedPVCoordinates> expected = new TearDropMotion(MEAN_MOTION, 50, 100, numberOfOrbits,
                                                                           injectionDate.toAbsoluteDate()).waypoints();

        Assertions.assertEquals(LOFType.QSW, tearDrop.getLOF());
        Assertions.assertEquals(numberOfOrbits + 1, waypoints.size());
        for (int i = 0; i < waypoints.size(); i++) {
            Assertions.assertEquals(0., waypoints.get(i).getDate().toAbsoluteDate()
                                                 .durationFrom(expected.get(i).getDate()), 1e-9);
            TestUtils.validateVector3D(new Vector3D(100, 0, 0), waypoints.get(i).getPosition().toVector3D(), 0);
            TestUtils.validateVector3D(Vector3D.ZERO, waypoints.get(i).getVelocity().toVector3D(), 0);
        }
    }

    /** The period must match the double variant over the whole admissible range. */
    @Test
    void testPeriodMatchesDoubleVariant() {
        for (final double turnAround : new double[] { 99, 50, 1e-3, 0, -100, -1000 }) {
            final double expected = new TearDropMotion(MEAN_MOTION, turnAround, 100, 1, AbsoluteDate.J2000_EPOCH)
                            .computeRelativeOrbitalPeriod();
            Assertions.assertEquals(expected, field(turnAround, 100, 1, EPOCH).computeRelativeOrbitalPeriod().getReal(),
                                    1e-12 * expected);
        }
    }

    /** The solution must cancel the equation to solve. */
    @Test
    void testPeriodIsRoot() {
        final double a = field(50, 100, 1, EPOCH).computeRelativeOrbitalPeriod().getReal() * MEAN_MOTION;
        final double value = 2 * (3 * a * FastMath.sin(a / 2) + 4 * FastMath.cos(a) - 4) /
                             (3 * a * FastMath.sin(a) + 8 * FastMath.cos(a) - 8) - 0.5;
        Assertions.assertEquals(0., value, 1e-10);
    }

    /** Same sign requires |turn-around| < |maneuver|; opposite sign is unbounded. */
    @Test
    void testInvalidTurnAroundDistance() {
        for (final double[] distances : new double[][] { { 100, 100 }, { 150, 100 }, { -150, -100 } }) {
            final OrekitException exception = Assertions.assertThrows(OrekitException.class,
                                                                      () -> field(distances[0], distances[1], 1, EPOCH));
            Assertions.assertEquals(OrekitMessages.INVALID_TEARDROP_TURN_AROUND_DISTANCE, exception.getSpecifier());
        }
        Assertions.assertDoesNotThrow(() -> field(-1000, 100, 1, EPOCH).computeRelativeOrbitalPeriod());
    }

    @Test
    void testTooFewIterations() {
        final FieldTearDropMotion<Binary64> tearDrop = field(50, 100, 1, EPOCH).withTolerance(0.).withMaxIterations(1);
        Assertions.assertThrows(MathIllegalStateException.class, tearDrop::computeRelativeOrbitalPeriod);
    }

    /** A null maneuver distance is rejected. */
    @Test
    void testZeroManeuverDistance() {
        final OrekitException exception = Assertions.assertThrows(OrekitException.class, () ->
                        field(50, 0, 1, new FieldAbsoluteDate<>(Binary64Field.getInstance(), AbsoluteDate.J2000_EPOCH)));
        Assertions.assertEquals(OrekitMessages.NULL_TEARDROP_MANEUVER_DISTANCE, exception.getSpecifier());
    }

    /** At least one teardrop is required. */
    @Test
    void testInvalidNumberOfTearDrops() {
        final FieldAbsoluteDate<Binary64> date = new FieldAbsoluteDate<>(Binary64Field.getInstance(), AbsoluteDate.J2000_EPOCH);
        for (final int numberOfTearDrops : new int[] { 0, -1 }) {
            final OrekitException exception = Assertions.assertThrows(OrekitException.class, () ->
                            field(50, 100, numberOfTearDrops, date));
            Assertions.assertEquals(OrekitMessages.NOT_STRICTLY_POSITIVE, exception.getSpecifier());
        }
        Assertions.assertDoesNotThrow(() -> field(50, 100, 1, date));
    }
}
