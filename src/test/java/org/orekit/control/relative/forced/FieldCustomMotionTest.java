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
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOFType;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.List;

class FieldCustomMotionTest {

    private static final Binary64Field FIELD = Binary64Field.getInstance();

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    /** Only dates and positions are kept; velocity is zeroed and acceleration ignored. */
    @Test
    void testWaypoints() {
        final FieldAbsoluteDate<Binary64> epoch = new FieldAbsoluteDate<>(FIELD, AbsoluteDate.J2000_EPOCH);
        final List<TimeStampedFieldPVCoordinates<Binary64>> input = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            input.add(new TimeStampedFieldPVCoordinates<>(epoch.shiftedBy(100. * i),
                                                          new FieldVector3D<>(FIELD, new Vector3D(i, -2 * i, 3 * i)),
                                                          new FieldVector3D<>(FIELD, new Vector3D(1, 2, 3)),
                                                          new FieldVector3D<>(FIELD, new Vector3D(4, 5, 6))));
        }

        final FieldCustomMotion<Binary64> motion = new FieldCustomMotion<>(input, LOFType.QSW);
        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints = motion.waypoints();

        Assertions.assertEquals(LOFType.QSW, motion.getLOF());
        Assertions.assertEquals(input.size(), waypoints.size());
        for (int i = 0; i < input.size(); i++) {
            Assertions.assertEquals(0., waypoints.get(i).getDate().durationFrom(input.get(i).getDate()).getReal(), 0.);
            TestUtils.validateVector3D(input.get(i).getPosition().toVector3D(),
                                       waypoints.get(i).getPosition().toVector3D(), 0.);
            TestUtils.validateVector3D(Vector3D.ZERO, waypoints.get(i).getVelocity().toVector3D(), 0.);
            TestUtils.validateVector3D(Vector3D.ZERO, waypoints.get(i).getAcceleration().toVector3D(), 0.);
        }
    }

    /**
     * Waypoints retrieved in another local orbital frame: QSW to LVLH_CCSDS is the axis permutation (q, s, w) → (s, -w,
     * -q), on an eccentric target orbit.
     */
    @Test
    void testWaypointsInOtherLof() {
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final FieldKeplerianOrbit<Binary64> targetOrbit = new FieldKeplerianOrbit<>(FIELD,
                                                                                    new KeplerianOrbit(7000e3, 0.1, 0.5,
                                                                                                       0.0, 0.0, 0.0,
                                                                                                       PositionAngleType.MEAN,
                                                                                                       FramesFactory.getGCRF(),
                                                                                                       epoch,
                                                                                                       Constants.EIGEN5C_EARTH_MU));
        final List<TimeStampedFieldPVCoordinates<Binary64>> input = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            input.add(new TimeStampedFieldPVCoordinates<>(new FieldAbsoluteDate<>(FIELD, epoch.shiftedBy(1000. * i)),
                                                          new FieldPVCoordinates<>(new FieldVector3D<>(FIELD,
                                                                                                       new Vector3D(i,
                                                                                                                    -2 * i,
                                                                                                                    3 * i)),
                                                                                   FieldVector3D.getZero(FIELD))));
        }

        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints =
                        new FieldCustomMotion<>(input, LOFType.QSW).waypoints(LOFType.LVLH_CCSDS, targetOrbit);

        Assertions.assertEquals(input.size(), waypoints.size());
        for (int i = 0; i < input.size(); i++) {
            Assertions.assertEquals(0., waypoints.get(i).getDate().durationFrom(input.get(i).getDate()).getReal(), 0.);
            TestUtils.validateVector3D(new Vector3D(-2 * i, -3 * i, -i), waypoints.get(i).getPosition().toVector3D(),
                                       1e-12);
            TestUtils.validateVector3D(Vector3D.ZERO, waypoints.get(i).getVelocity().toVector3D(), 1e-10);
        }
    }
}
