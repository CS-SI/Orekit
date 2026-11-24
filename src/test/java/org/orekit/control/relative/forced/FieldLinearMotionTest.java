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
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.List;

class FieldLinearMotionTest {

    private static final Binary64Field FIELD = Binary64Field.getInstance();

    private static final FieldAbsoluteDate<Binary64> EPOCH = new FieldAbsoluteDate<>(FIELD, AbsoluteDate.J2000_EPOCH);

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    private static TimeStampedFieldPVCoordinates<Binary64> pvt(final double shift, final Vector3D position,
                                                               final Vector3D velocity) {
        return new TimeStampedFieldPVCoordinates<>(EPOCH.shiftedBy(shift),
                                                   new FieldPVCoordinates<>(new FieldVector3D<>(FIELD, position),
                                                                            new FieldVector3D<>(FIELD, velocity)));
    }

    /** Assess the computation of the forced linear waypoints. */
    @Test
    void testComputeWayPoints() {
        final TimeStampedFieldPVCoordinates<Binary64> initialPVT = pvt(0, new Vector3D(-1000, 600, 200), Vector3D.ZERO);
        final TimeStampedFieldPVCoordinates<Binary64> finalPVT = pvt(1000, Vector3D.ZERO, new Vector3D(10, 10, 10));

        final FieldLinearMotion<Binary64> motion = new FieldLinearMotion<>(initialPVT, 11, finalPVT, LOFType.LVLH_CCSDS);
        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints = motion.waypoints();

        Assertions.assertEquals(LOFType.LVLH_CCSDS, motion.getLOF());
        Assertions.assertEquals(11, waypoints.size());
        for (int i = 0; i < 11; i++) {
            Assertions.assertEquals(i * 100.,
                                    waypoints.get(i).getDate().toAbsoluteDate().durationFrom(AbsoluteDate.J2000_EPOCH),
                                    1e-9);
            TestUtils.validateVector3D(new Vector3D(-1000 + i * 100, 600 - i * 60, 200 - i * 20),
                                       waypoints.get(i).getPosition().toVector3D(), 1e-12);
        }
        TestUtils.validateVector3D(initialPVT.getPosition().toVector3D(),
                                   waypoints.getFirst().getPosition().toVector3D(), 0);
        TestUtils.validateVector3D(finalPVT.getPosition().toVector3D(),
                                   waypoints.getLast().getPosition().toVector3D(), 0);
    }

    /** A single waypoint path should just contain the initial and final points. */
    @Test
    void testComputeWayPointsSinglePoint() {
        final TimeStampedFieldPVCoordinates<Binary64> initialPVT = pvt(0, new Vector3D(100, 0, 0), Vector3D.ZERO);
        final TimeStampedFieldPVCoordinates<Binary64> finalPVT = pvt(10, Vector3D.ZERO, Vector3D.ZERO);

        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints =
                        new FieldLinearMotion<>(initialPVT, 1, finalPVT, LOFType.QSW).waypoints();

        Assertions.assertEquals(2, waypoints.size());
        TestUtils.validateVector3D(initialPVT.getPosition().toVector3D(),
                                   waypoints.getFirst().getPosition().toVector3D(), 0);
        TestUtils.validateVector3D(finalPVT.getPosition().toVector3D(),
                                   waypoints.getLast().getPosition().toVector3D(), 0);
    }

    /** Assess the waypoints match the ones of the double variant. */
    @Test
    void testMatchesDoubleVariant() {
        final TimeStampedFieldPVCoordinates<Binary64> initialPVT =
                        pvt(0, new Vector3D(-1000, 600, 200), new Vector3D(1, 2, 3));
        final TimeStampedFieldPVCoordinates<Binary64> finalPVT = pvt(1000, Vector3D.ZERO, new Vector3D(10, 10, 10));
        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints =
                        new FieldLinearMotion<>(initialPVT, 7, finalPVT, LOFType.QSW).waypoints();
        final List<TimeStampedPVCoordinates> expected =
                        new LinearMotion(initialPVT.toTimeStampedPVCoordinates(), 7, finalPVT.toTimeStampedPVCoordinates(),
                                         LOFType.QSW).waypoints();
        Assertions.assertEquals(expected.size(), waypoints.size());
        for (int i = 0; i < expected.size(); i++) {
            Assertions.assertEquals(0.,
                                    waypoints.get(i).getDate().toAbsoluteDate().durationFrom(expected.get(i).getDate()),
                                    1e-9);
            TestUtils.validateVector3D(expected.get(i).getPosition(), waypoints.get(i).getPosition().toVector3D(), 1e-12);
            TestUtils.validateVector3D(expected.get(i).getVelocity(), waypoints.get(i).getVelocity().toVector3D(), 1e-12);
        }
    }

    /** The number of points must be strictly positive. */
    @Test
    void testInvalidNumberOfPoints() {
        final TimeStampedFieldPVCoordinates<Binary64> initialPVT = pvt(0., Vector3D.PLUS_I, Vector3D.ZERO);
        final TimeStampedFieldPVCoordinates<Binary64> finalPVT = pvt(10., Vector3D.PLUS_J, Vector3D.ZERO);
        for (final int numberOfPoints : new int[] { 0, -1 }) {
            final OrekitException exception = Assertions.assertThrows(OrekitException.class, () ->
                            new FieldLinearMotion<>(initialPVT, numberOfPoints, finalPVT, LOFType.QSW));
            Assertions.assertEquals(OrekitMessages.NOT_STRICTLY_POSITIVE, exception.getSpecifier());
        }
        Assertions.assertDoesNotThrow(() -> new FieldLinearMotion<>(initialPVT, 1, finalPVT, LOFType.QSW));
    }
}
