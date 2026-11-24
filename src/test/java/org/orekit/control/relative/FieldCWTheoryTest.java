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
package org.orekit.control.relative;

import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.Utils;
import org.orekit.control.heuristics.lambert.FieldLambertBoundaryVelocities;
import org.orekit.control.heuristics.lambert.LambertBoundaryVelocities;
import org.orekit.control.relative.theories.CWTheory;
import org.orekit.control.relative.theories.FieldCWTheory;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOFType;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.events.FieldDateDetector;
import org.orekit.propagation.relative.clohessywiltshire.ClohessyWiltshireProvider;
import org.orekit.propagation.relative.clohessywiltshire.FieldClohessyWiltshireProvider;
import org.orekit.propagation.relative.maneuver.FieldClohessyWiltshireManeuver;
import org.orekit.propagation.relative.maneuver.FieldRelativeManeuver;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

class FieldCWTheoryTest {

    private static final Binary64Field FIELD = Binary64Field.getInstance();

    private static final FieldAbsoluteDate<Binary64> EPOCH = new FieldAbsoluteDate<>(FIELD, AbsoluteDate.J2000_EPOCH);

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    private static FieldKeplerianOrbit<Binary64> fieldOrbit(final double a) {
        return new FieldKeplerianOrbit<>(new Binary64(a), FIELD.getZero(), FIELD.getZero(), FIELD.getZero(),
                                         FIELD.getZero(), FIELD.getZero(), PositionAngleType.MEAN,
                                         FramesFactory.getGCRF(), EPOCH, new Binary64(Constants.EIGEN5C_EARTH_MU));
    }

    private static TimeStampedFieldPVCoordinates<Binary64> pvt(final double shift,
                                                               final Vector3D position) {
        return new TimeStampedFieldPVCoordinates<>(EPOCH.shiftedBy(shift),
                                                   new FieldPVCoordinates<>(new FieldVector3D<>(FIELD, position),
                                                                            FieldVector3D.getZero(FIELD)));
    }

    /** Assess that the transfer matches the one of the double variant. */
    @Test
    void testComputeRendezVous() {
        final FieldKeplerianOrbit<Binary64> fieldOrbit = fieldOrbit(7000e3);
        final KeplerianOrbit orbit = fieldOrbit.toOrbit();

        final FieldCWTheory<Binary64> theory = new FieldCWTheory<>(new FieldClohessyWiltshireProvider<>(fieldOrbit));
        final FieldLambertBoundaryVelocities<Binary64> transfer =
                        theory.rendezVous(pvt(0, new Vector3D(0, -1000, 0)), pvt(1000, new Vector3D(200, 0, 0)),
                                          LOFType.QSW,
                                          fieldOrbit);

        final LambertBoundaryVelocities expected = new CWTheory(new ClohessyWiltshireProvider(orbit)).rendezVous(
                        new TimeStampedPVCoordinates(AbsoluteDate.J2000_EPOCH, new Vector3D(0, -1000, 0),
                                                     Vector3D.ZERO),
                        new TimeStampedPVCoordinates(AbsoluteDate.J2000_EPOCH.shiftedBy(1000), new Vector3D(200, 0, 0),
                                                     Vector3D.ZERO),
                        LOFType.QSW, orbit);

        TestUtils.validateVector3D(expected.getInitialVelocity(), transfer.getInitialVelocity().toVector3D(), 1e-9);
        TestUtils.validateVector3D(expected.getTerminalVelocity(), transfer.getTerminalVelocity().toVector3D(), 1e-9);
    }

    /** Assess that waypoints in another LOF (LVLH_CCSDS) give the same transfer as the equivalent QSW waypoints. */
    @Test
    void testComputeRendezVousFromOtherLof() {
        final FieldKeplerianOrbit<Binary64> orbit = fieldOrbit(7000e3);
        final FieldCWTheory<Binary64> theory = new FieldCWTheory<>(new FieldClohessyWiltshireProvider<>(orbit));

        // Same waypoints, in QSW (q, s, w) and in LVLH_CCSDS (s, -w, -q)
        final FieldLambertBoundaryVelocities<Binary64> expected =
                        theory.rendezVous(pvt(0, new Vector3D(0, -1000, 0)),
                                          pvt(1000, new Vector3D(200, 0, 0)),
                                          LOFType.QSW, orbit);
        final FieldLambertBoundaryVelocities<Binary64> transfer =
                        theory.rendezVous(pvt(0, new Vector3D(-1000, 0, 0)),
                                          pvt(1000, new Vector3D(0, 0, -200)),
                                          LOFType.LVLH_CCSDS, orbit);

        TestUtils.validateVector3D(expected.getInitialVelocity().toVector3D(),
                                   transfer.getInitialVelocity().toVector3D(), 1e-9);
        TestUtils.validateVector3D(expected.getTerminalVelocity().toVector3D(),
                                   transfer.getTerminalVelocity().toVector3D(), 1e-9);
    }

    /** Assess that the theory builds a FieldClohessyWiltshireManeuver carrying the given trigger and deltaV. */
    @Test
    void testGetManeuver() {
        final FieldCWTheory<Binary64> theory =
                        new FieldCWTheory<>(new FieldClohessyWiltshireProvider<>(fieldOrbit(7000e3)));

        final FieldDateDetector<Binary64> trigger = new FieldDateDetector<>(EPOCH);
        final Vector3D deltaV = new Vector3D(1, 2, 3);
        final FieldRelativeManeuver<Binary64> maneuver =
                        theory.getManeuver(trigger, new FieldVector3D<>(FIELD, deltaV));

        Assertions.assertInstanceOf(FieldClohessyWiltshireManeuver.class, maneuver);
        Assertions.assertSame(trigger, maneuver.getDetector());
        TestUtils.validateVector3D(deltaV, maneuver.getDeltaV().toVector3D(), 0);
    }

    @Test
    void testGetLof() {
        final FieldCWTheory<Binary64> theory =
                        new FieldCWTheory<>(new FieldClohessyWiltshireProvider<>(fieldOrbit(7000e3)));
        Assertions.assertEquals(ClohessyWiltshireProvider.LOF_TYPE, theory.getLOF());
    }
}
