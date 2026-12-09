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

import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.Utils;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOFType;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.Constants;

class FieldCoEllipticNaturalCircumnavigationTest {

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    /** Assess that the Field version matches the non-Field one in each of the four quadrants of theta. */
    @Test
    void testMatchesNonField() {
        final Binary64Field field = Binary64Field.getInstance();
        final double[] periapsisArguments = {0., 0.5, 1.5, 2.3};
        final double[] phases = {0.5, 1.2, 2.5, 3.5};
        for (int k = 0; k < phases.length; k++) {
            final KeplerianOrbit targetOrbit =
                            new KeplerianOrbit(7000, 0.1, 0.2, periapsisArguments[k], 0.3, 0, PositionAngleType.TRUE,
                                               FramesFactory.getGCRF(), AbsoluteDate.J2000_EPOCH,
                                               Constants.EIGEN5C_EARTH_MU);
            final CoEllipticNaturalCircumnavigation expected =
                            new CoEllipticNaturalCircumnavigation(targetOrbit, 50, 10, 10, 50, phases[k]);
            final FieldCoEllipticNaturalCircumnavigation<Binary64> actual =
                            new FieldCoEllipticNaturalCircumnavigation<>(new FieldKeplerianOrbit<>(field, targetOrbit),
                                                                         new Binary64(50), new Binary64(10),
                                                                         new Binary64(10), new Binary64(50),
                                                                         new Binary64(phases[k]));
            final Orbit expectedOrbit = expected.getChaserOrbit();
            final FieldKeplerianOrbit<Binary64> actualOrbit = (FieldKeplerianOrbit<Binary64>) actual.getChaserOrbit();
            Assertions.assertEquals(expectedOrbit.getA(), actualOrbit.getA().getReal(), 0);
            Assertions.assertEquals(expectedOrbit.getE(), actualOrbit.getE().getReal(), 0);
            Assertions.assertEquals(expectedOrbit.getI(), actualOrbit.getI().getReal(), 1e-15);
            Assertions.assertEquals(((KeplerianOrbit) expectedOrbit).getRightAscensionOfAscendingNode(),
                                    actualOrbit.getRightAscensionOfAscendingNode().getReal(), 1e-15);
            Assertions.assertEquals(((KeplerianOrbit) expectedOrbit).getTrueAnomaly(),
                                    actualOrbit.getTrueAnomaly().getReal(), 1e-15);
            Assertions.assertEquals(0., expected.getChaserRelativePVCoordinates(LOFType.QSW).getPosition()
                                                .distance(actual.getChaserRelativePVCoordinates(LOFType.QSW)
                                                                .getPosition().toVector3D()), 1e-9);
        }
    }
}
