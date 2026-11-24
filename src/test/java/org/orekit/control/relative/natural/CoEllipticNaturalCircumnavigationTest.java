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

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.Utils;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOFType;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.Constants;

class CoEllipticNaturalCircumnavigationTest {

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    private static KeplerianOrbit target(final double periapsisArgument) {
        return new KeplerianOrbit(7000, 0.1, 0.2, periapsisArgument, 0.3, 0, PositionAngleType.TRUE,
                                  FramesFactory.getGCRF(), AbsoluteDate.J2000_EPOCH, Constants.EIGEN5C_EARTH_MU);
    }

    /** Assess the chaser orbit in each of the four quadrants of theta, and the consistency of the relative PVT. */
    @Test
    void testChaserOrbit() {
        // 0 < theta < 90
        KeplerianOrbit targetOrbit = target(0.);
        Orbit chaserOrbit = new CoEllipticNaturalCircumnavigation(targetOrbit, 50, 10, 10, 50, 0.5).getChaserOrbit();
        Assertions.assertEquals(6994.69483523027, chaserOrbit.getA(), 0);
        Assertions.assertEquals(0.10714285714285715, chaserOrbit.getE(), 0);
        Assertions.assertEquals(0.20125483918262432, chaserOrbit.getI(), 0);
        Assertions.assertEquals(0.3034262039009563, ((KeplerianOrbit) chaserOrbit).getRightAscensionOfAscendingNode(),
                                0);
        Assertions.assertEquals(targetOrbit.getPeriapsisArgument(),
                                ((KeplerianOrbit) chaserOrbit).getPeriapsisArgument(), 0);
        Assertions.assertEquals(-0.0019293365036251503, ((KeplerianOrbit) chaserOrbit).getTrueAnomaly(), 0);
        Assertions.assertEquals(targetOrbit.getMu(), chaserOrbit.getMu(), 0);
        Assertions.assertEquals(0., targetOrbit.getDate().durationFrom(chaserOrbit.getDate()), 0);

        // 90 < theta < 180
        targetOrbit = target(0.5);
        chaserOrbit = new CoEllipticNaturalCircumnavigation(targetOrbit, 50, 10, 10, 50, 1.2).getChaserOrbit();
        Assertions.assertEquals(0.19982089120131044, chaserOrbit.getI(), 1e-13);
        Assertions.assertEquals(0.30713712790199454, ((KeplerianOrbit) chaserOrbit).getRightAscensionOfAscendingNode(),
                                1e-14);
        Assertions.assertEquals(-0.005566289089951616, ((KeplerianOrbit) chaserOrbit).getTrueAnomaly(), 1e-15);

        // 180 < theta < 270
        targetOrbit = target(1.5);
        chaserOrbit = new CoEllipticNaturalCircumnavigation(targetOrbit, 50, 10, 10, 50, 2.5).getChaserOrbit();
        Assertions.assertEquals(0.19906912003085314, chaserOrbit.getI(), 1e-15);
        Assertions.assertEquals(0.2945329274085395, ((KeplerianOrbit) chaserOrbit).getRightAscensionOfAscendingNode(),
                                1e-15);
        Assertions.assertEquals(0.006786666554093778, ((KeplerianOrbit) chaserOrbit).getTrueAnomaly(), 1e-15);

        // 270 < theta < 360
        targetOrbit = target(2.3);
        final CoEllipticNaturalCircumnavigation circumnavigation =
                        new CoEllipticNaturalCircumnavigation(targetOrbit, 50, 10, 10, 50, 3.5);
        chaserOrbit = circumnavigation.getChaserOrbit();
        Assertions.assertEquals(0.20126610762652408, chaserOrbit.getI(), 1e-15);
        Assertions.assertEquals(0.29667991467832944, ((KeplerianOrbit) chaserOrbit).getRightAscensionOfAscendingNode(),
                                1e-15);
        Assertions.assertEquals(0.004682476087922024, ((KeplerianOrbit) chaserOrbit).getTrueAnomaly(), 1e-15);

        // The relative PVT must be consistent with the two orbits at the injection date
        Assertions.assertEquals(chaserOrbit.getPosition().distance(targetOrbit.getPosition()),
                                circumnavigation.getChaserRelativePVCoordinates(LOFType.QSW).getPosition().getNorm(),
                                1e-9);
    }
}
