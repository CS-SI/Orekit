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

import org.hipparchus.geometry.euclidean.threed.Vector3D;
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

class LinearMotionTest {

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    /** Assess the computation of the forced linear waypoints. */
    @Test
    void testComputeWayPoints() {
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final TimeStampedPVCoordinates initialPVT =
                        new TimeStampedPVCoordinates(epoch, new Vector3D(-1000, 600, 200), new Vector3D(0, 0, 0));
        final TimeStampedPVCoordinates finalPVT =
                        new TimeStampedPVCoordinates(epoch.shiftedBy(1000), new Vector3D(0, 0, 0),
                                                     new Vector3D(10, 10, 10));

        final LinearMotion motion = new LinearMotion(initialPVT, 11, finalPVT, LOFType.LVLH_CCSDS);
        final List<TimeStampedPVCoordinates> waypoints = motion.waypoints();

        Assertions.assertEquals(LOFType.LVLH_CCSDS, motion.getLOF());

        Assertions.assertEquals(11, waypoints.size());
        for (int i = 0; i < 11; i++) {
            Assertions.assertEquals(epoch.shiftedBy(i * 100).toDouble(), waypoints.get(i).getDate().toDouble(), 0);
            TestUtils.validateVector3D(new Vector3D(-1000 + i * 100, 600 - i * 60, 200 - i * 20),
                                       waypoints.get(i).getPosition(), 0);
        }
        TestUtils.validateVector3D(initialPVT.getPosition(), waypoints.getFirst().getPosition(), 0);
        TestUtils.validateVector3D(finalPVT.getPosition(), waypoints.getLast().getPosition(), 0);
    }

    /**
     * A single waypoint path should just contain the initial and final points.
     */
    @Test
    void testComputeWayPointsSinglePoint() {
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final TimeStampedPVCoordinates initialPVT =
                        new TimeStampedPVCoordinates(epoch, new Vector3D(100, 0, 0), Vector3D.ZERO);
        final TimeStampedPVCoordinates finalPVT =
                        new TimeStampedPVCoordinates(epoch.shiftedBy(10), new Vector3D(0, 0, 0), Vector3D.ZERO);

        final List<TimeStampedPVCoordinates> waypoints =
                        new LinearMotion(initialPVT, 1, finalPVT, LOFType.QSW).waypoints();

        Assertions.assertEquals(2, waypoints.size());
        TestUtils.validateVector3D(initialPVT.getPosition(), waypoints.getFirst().getPosition(), 0);
        TestUtils.validateVector3D(finalPVT.getPosition(), waypoints.getLast().getPosition(), 0);
    }

    /** The number of points must be strictly positive. */
    @Test
    void testInvalidNumberOfPoints() {
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final TimeStampedPVCoordinates initialPVT = new TimeStampedPVCoordinates(epoch, Vector3D.PLUS_I, Vector3D.ZERO);
        final TimeStampedPVCoordinates finalPVT =
                        new TimeStampedPVCoordinates(epoch.shiftedBy(10), Vector3D.PLUS_J, Vector3D.ZERO);
        for (final int numberOfPoints : new int[] {0, -1}) {
            final OrekitException exception = Assertions.assertThrows(OrekitException.class, () ->
                            new LinearMotion(initialPVT, numberOfPoints, finalPVT, LOFType.QSW));
            Assertions.assertEquals(OrekitMessages.NOT_STRICTLY_POSITIVE, exception.getSpecifier());
        }
    }
}
