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

import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.LOFType;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.TimeStampedFieldPVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.List;

class FieldCircularMotionTest {

    private static final Binary64Field FIELD = Binary64Field.getInstance();

    private static final FieldAbsoluteDate<Binary64> EPOCH = new FieldAbsoluteDate<>(FIELD, AbsoluteDate.J2000_EPOCH);

    private static FieldCircularMotion<Binary64> circle(final Vector3D offset,
                                                        final double radius,
                                                        final double inclination,
                                                        final double raan,
                                                        final double duration,
                                                        final int points,
                                                        final int revolutions,
                                                        final double startAngle,
                                                        final boolean retrograde) {
        return new FieldCircularMotion<>(EPOCH, new FieldVector3D<>(FIELD, offset), new Binary64(radius),
                                         new Binary64(inclination), new Binary64(raan), new Binary64(duration),
                                         points, revolutions, new Binary64(startAngle), retrograde);
    }

    private static double offsetFromEpoch(final TimeStampedFieldPVCoordinates<Binary64> pvt) {
        return pvt.getDate().toAbsoluteDate().durationFrom(AbsoluteDate.J2000_EPOCH);
    }

    /** Assess that a retrograde circle reverses the order of the prograde waypoints. */
    @Test
    void testComputeWayPointsRetrograde() {
        final List<TimeStampedFieldPVCoordinates<Binary64>> prograde =
                        circle(Vector3D.ZERO, 100, 0, 0, 1000, 10, 1, 0, false).waypoints();
        final List<TimeStampedFieldPVCoordinates<Binary64>> retrograde =
                        circle(Vector3D.ZERO, 100, 0, 0, 1000, 10, 1, 0, true).waypoints();
        for (int i = 0; i < prograde.size(); i++) {
            Assertions.assertEquals(offsetFromEpoch(prograde.get(i)), offsetFromEpoch(retrograde.get(i)), 0);
            TestUtils.validateVector3D(prograde.get(prograde.size() - (i + 1)).getPosition().toVector3D(),
                                       retrograde.get(i).getPosition().toVector3D(), 0);
        }
    }

    /** Assess the computation of the forced circular waypoints, simplest case. */
    @Test
    void testComputeWayPoints() {
        final FieldCircularMotion<Binary64> motion = circle(Vector3D.ZERO, 100, 0, 0, 1000, 10, 1, 0, false);
        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints = motion.waypoints();
        Assertions.assertEquals(LOFType.QSW, motion.getLOF());
        for (int i = 0; i < waypoints.size(); i++) {
            Assertions.assertEquals(1000. / 10 * i, offsetFromEpoch(waypoints.get(i)), 1e-9);
            TestUtils.validateVector3D(new Vector3D(100 * FastMath.sin(i * 2 * FastMath.PI / 10),
                                                    -100 * FastMath.cos(i * 2 * FastMath.PI / 10), 0),
                                       waypoints.get(i).getPosition().toVector3D(), 2.45e-14);
            TestUtils.validateVector3D(Vector3D.ZERO, waypoints.get(i).getVelocity().toVector3D(), 0);
        }
    }

    /** Assess that waypoints repeat identically, one period apart, across multiple revolutions. */
    @Test
    void testComputeWayPointsMultiRevolution() {
        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints =
                        circle(Vector3D.ZERO, 100, 0, 0, 1000, 10, 2, 0, false).waypoints();
        for (int i = 1; i < 11; i++) {
            Assertions.assertEquals(offsetFromEpoch(waypoints.get(i)) + 1000,
                                    offsetFromEpoch(waypoints.get(10 + i)), 1e-9);
            TestUtils.validateVector3D(waypoints.get(i).getPosition().toVector3D(),
                                       waypoints.get(10 + i).getPosition().toVector3D(), 0);
        }
    }

    /** Assess the center offset is simply added to every waypoint position. */
    @Test
    void testComputeWayPointsCenterOffset() {
        final Vector3D offset = new Vector3D(0, 10, 0);
        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints =
                        circle(Vector3D.ZERO, 100, 0, 0, 1000, 10, 1, 0, false).waypoints();
        final List<TimeStampedFieldPVCoordinates<Binary64>> offsetWaypoints =
                        circle(offset, 100, 0, 0, 1000, 10, 1, 0, false).waypoints();
        for (int i = 0; i < waypoints.size(); i++) {
            TestUtils.validateVector3D(waypoints.get(i).getPosition().toVector3D().add(offset),
                                       offsetWaypoints.get(i).getPosition().toVector3D(), 0);
        }
    }

    /** Assess a start angle shifts the sequence of waypoints along the circle. */
    @Test
    void testComputeWayPointsStartAngle() {
        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints =
                        circle(Vector3D.ZERO, 100, 0, 0, 1000, 4, 1, 0, false).waypoints();
        final List<TimeStampedFieldPVCoordinates<Binary64>> shifted =
                        circle(Vector3D.ZERO, 100, 0, 0, 1000, 4, 1, FastMath.PI / 2, false).waypoints();
        for (int i = 0; i < waypoints.size() - 1; i++) {
            TestUtils.validateVector3D(waypoints.get(i + 1).getPosition().toVector3D(),
                                       shifted.get(i).getPosition().toVector3D(), 2.45e-14);
        }
    }

    /** Assess the waypoints match the ones of the double variant, with inclination and RAAN. */
    @Test
    void testMatchesDoubleVariant() {
        final Vector3D offset = new Vector3D(1, -2, 3);
        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints =
                        circle(offset, 100, 0.3, 0.7, 1000, 8, 2, 0.4, true).waypoints();
        final List<TimeStampedPVCoordinates> expected =
                        new CircularMotion(AbsoluteDate.J2000_EPOCH, offset, 100, 0.3, 0.7, 1000, 8, 2, 0.4,
                                           true).waypoints();
        Assertions.assertEquals(expected.size(), waypoints.size());
        for (int i = 0; i < expected.size(); i++) {
            Assertions.assertEquals(0.,
                                    waypoints.get(i).getDate().toAbsoluteDate().durationFrom(expected.get(i).getDate()),
                                    1e-9);
            TestUtils.validateVector3D(expected.get(i).getPosition(), waypoints.get(i).getPosition().toVector3D(),
                                       1e-12);
            TestUtils.validateVector3D(expected.get(i).getVelocity(), waypoints.get(i).getVelocity().toVector3D(),
                                       1e-12);
        }
    }

    /** Radius, orbit duration, points per orbit and number of revolutions must be strictly positive. */
    @Test
    void testInvalidParameters() {
        final Binary64Field field = Binary64Field.getInstance();
        final FieldAbsoluteDate<Binary64> epoch = FieldAbsoluteDate.getJ2000Epoch(field);
        final FieldVector3D<Binary64> center = FieldVector3D.getZero(field);
        final Binary64 zero = field.getZero();
        final Binary64 radius = new Binary64(100.);
        final Binary64 duration = new Binary64(1000.);
        Assertions.assertThrows(OrekitException.class, () ->
                        new FieldCircularMotion<>(epoch, center, zero, zero, zero, duration, 10, 1, zero, false));
        Assertions.assertThrows(OrekitException.class, () ->
                        new FieldCircularMotion<>(epoch, center, new Binary64(-1.), zero, zero, duration, 10, 1, zero,
                                                  false));
        Assertions.assertThrows(OrekitException.class, () ->
                        new FieldCircularMotion<>(epoch, center, radius, zero, zero, zero, 10, 1, zero, false));
        Assertions.assertThrows(OrekitException.class, () ->
                        new FieldCircularMotion<>(epoch, center, radius, zero, zero, new Binary64(-1000.), 10, 1, zero,
                                                  false));
        Assertions.assertThrows(OrekitException.class, () ->
                        new FieldCircularMotion<>(epoch, center, radius, zero, zero, duration, 0, 1, zero, false));
        Assertions.assertThrows(OrekitException.class, () ->
                        new FieldCircularMotion<>(epoch, center, radius, zero, zero, duration, 10, 0, zero, false));
        final OrekitException exception = Assertions.assertThrows(OrekitException.class, () ->
                        new FieldCircularMotion<>(epoch, center, radius, zero, zero, duration, 10, -2, zero, false));
        Assertions.assertEquals(OrekitMessages.NOT_STRICTLY_POSITIVE, exception.getSpecifier());
        Assertions.assertDoesNotThrow(() ->
                                                      new FieldCircularMotion<>(epoch, center, radius, zero, zero,
                                                                                duration, 1, 1, zero, false));
    }
}
