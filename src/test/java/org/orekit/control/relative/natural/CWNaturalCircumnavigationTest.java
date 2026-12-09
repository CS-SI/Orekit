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
package org.orekit.control.relative.natural;

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.Utils;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOFType;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.TimeStampedPVCoordinates;

class CWNaturalCircumnavigationTest {

    private static final double MEAN_MOTION = 0.0011569;

    private KeplerianOrbit targetOrbit;

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
        final double a = FastMath.cbrt(Constants.EIGEN5C_EARTH_MU / (MEAN_MOTION * MEAN_MOTION));
        targetOrbit = new KeplerianOrbit(a, 0., 0., 0., 0., 0., PositionAngleType.MEAN, FramesFactory.getGCRF(),
                                         AbsoluteDate.J2000_EPOCH, Constants.EIGEN5C_EARTH_MU);
    }

    /** Assess the injection PVT for both Clohessy-Wiltshire (QSW) and Yamanaka-Ankersen (LVLH_CCSDS) axes. */
    @Test
    void testInjectionInclined() {
        final AbsoluteDate injectionDate = targetOrbit.getDate().shiftedBy(1000.);
        final CWNaturalCircumnavigation circumnavigation =
                        new CWNaturalCircumnavigation(targetOrbit, injectionDate, 50., FastMath.toRadians(60.));

        Assertions.assertEquals(0., injectionDate.durationFrom(circumnavigation.getChaserOrbit().getDate()), 0.);

        final TimeStampedPVCoordinates pvCW = circumnavigation.getChaserRelativePVCoordinates(LOFType.QSW);
        Assertions.assertEquals(0., injectionDate.durationFrom(pvCW.getDate()), 0.);
        TestUtils.validateVector3D(new Vector3D(0, -50, 0), pvCW.getPosition(), 1e-8);
        TestUtils.validateVector3D(new Vector3D(-0.0289225, 0, 0.05009523948), pvCW.getVelocity(), 1e-9);

        final TimeStampedPVCoordinates pvYA = circumnavigation.getChaserRelativePVCoordinates(LOFType.LVLH_CCSDS);
        TestUtils.validateVector3D(new Vector3D(-50, 0, 0), pvYA.getPosition(), 1e-8);
        TestUtils.validateVector3D(new Vector3D(0, -0.05009523948, 0.0289225), pvYA.getVelocity(), 1e-9);
    }

    /** Assess the in-plane case, where no rotation of the injection velocity is applied. */
    @Test
    void testInjectionInPlane() {
        final AbsoluteDate injectionDate = targetOrbit.getDate().shiftedBy(1000.);
        final TimeStampedPVCoordinates pv =
                        new CWNaturalCircumnavigation(targetOrbit, injectionDate, 50.,
                                                      0.).getChaserRelativePVCoordinates(
                                        LOFType.QSW);
        TestUtils.validateVector3D(new Vector3D(0, -50, 0), pv.getPosition(), 1e-8);
        TestUtils.validateVector3D(new Vector3D(-0.0289225, 0, 0), pv.getVelocity(), 1e-9);
    }
}
