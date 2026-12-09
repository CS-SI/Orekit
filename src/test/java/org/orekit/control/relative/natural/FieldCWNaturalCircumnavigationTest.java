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
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.Utils;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOFType;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.TimeStampedFieldPVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

class FieldCWNaturalCircumnavigationTest {

    private KeplerianOrbit targetOrbit;

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
        final double n = 0.0011569;
        final double a = FastMath.cbrt(Constants.EIGEN5C_EARTH_MU / (n * n));
        targetOrbit = new KeplerianOrbit(a, 0., 0., 0., 0., 0., PositionAngleType.MEAN, FramesFactory.getGCRF(),
                                         AbsoluteDate.J2000_EPOCH, Constants.EIGEN5C_EARTH_MU);
    }

    /** Assess that the Field version matches the non-Field one, for inclined and in-plane relative orbits. */
    @Test
    void testMatchesNonField() {
        final Binary64Field field = Binary64Field.getInstance();
        final FieldKeplerianOrbit<Binary64> fieldTarget = new FieldKeplerianOrbit<>(field, targetOrbit);
        final AbsoluteDate injectionDate = targetOrbit.getDate().shiftedBy(1000.);
        for (final double inclination : new double[] {FastMath.toRadians(60.), 0.}) {
            final CWNaturalCircumnavigation expected =
                            new CWNaturalCircumnavigation(targetOrbit, injectionDate, 50., inclination);
            final FieldCWNaturalCircumnavigation<Binary64> actual =
                            new FieldCWNaturalCircumnavigation<>(fieldTarget,
                                                                 new FieldAbsoluteDate<>(field, injectionDate),
                                                                 new Binary64(50.), new Binary64(inclination));
            Assertions.assertEquals(0., expected.getChaserOrbit().getPVCoordinates().getPosition()
                                                .distance(actual.getChaserOrbit().getPVCoordinates().toPVCoordinates()
                                                                .getPosition()), 1e-7);
            for (final LOFType lof : new LOFType[] {LOFType.QSW, LOFType.LVLH_CCSDS}) {
                final TimeStampedPVCoordinates pv = expected.getChaserRelativePVCoordinates(lof);
                final TimeStampedFieldPVCoordinates<Binary64> fieldPV = actual.getChaserRelativePVCoordinates(lof);
                Assertions.assertEquals(0., pv.getPosition().distance(fieldPV.getPosition().toVector3D()), 1e-7);
                Assertions.assertEquals(0., pv.getVelocity().distance(fieldPV.getVelocity().toVector3D()), 1e-10);
            }
        }
    }
}
