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
package org.orekit.propagation.relative.clohessywiltshire;

import org.hipparchus.analysis.differentiation.Gradient;
import org.hipparchus.analysis.differentiation.GradientField;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.Utils;
import org.orekit.control.heuristics.lambert.FieldLambertBoundaryVelocities;
import org.orekit.control.heuristics.lambert.LambertBoundaryVelocities;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOFType;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.PVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

class FieldClohessyWiltshireRendezVousTest {

    private static final double NUMERICAL_TOLERANCE = 1e-10;

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    /**
     * Tests a transfer computation using the Clohessy-Wiltshire equations. Source for numerical values : Orbital
     * Mechanics for Engineering Students, Curtis
     */
    @Test
    void testTransferComputation() {
        final Binary64Field field = Binary64Field.getInstance();
        final Binary64 n = new Binary64(0.00115697);
        final Binary64 rTarget =
                        new Binary64(FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n.getReal() * n.getReal()), 1. / 3.));
        final FieldAbsoluteDate<Binary64> epoch = new FieldAbsoluteDate<>(field, AbsoluteDate.J2000_EPOCH);
        final FieldAbsoluteDate<Binary64> rdvDate = epoch.shiftedBy(8 * 3600);

        // Target's orbit
        final FieldKeplerianOrbit<Binary64> targetOrbit = new FieldKeplerianOrbit<>(field, new KeplerianOrbit(
                        rTarget.getReal(), 0, 0, 0, 0, 0, PositionAngleType.MEAN, FramesFactory.getGCRF(),
                        epoch.toAbsoluteDate(), Constants.EIGEN5C_EARTH_MU));

        // Start and end conditions of the transfer, expressed in the target's QSW LOF
        TimeStampedFieldPVCoordinates<Binary64> pvtChaserInitial =
                        new TimeStampedFieldPVCoordinates<>(epoch,
                                                            new FieldPVCoordinates<>(
                                                                            new FieldVector3D<>(
                                                                                            field,
                                                                                            new Vector3D(20.0e3,
                                                                                                         20.0e3,
                                                                                                         20.0e3)),
                                                                            new FieldVector3D<>(
                                                                                            field,
                                                                                            new Vector3D(-0.02e3,
                                                                                                         0.02e3,
                                                                                                         -0.005e3))));
        TimeStampedFieldPVCoordinates<Binary64> pvtChaserFinal =
                        new TimeStampedFieldPVCoordinates<>(rdvDate,
                                                            new FieldPVCoordinates<>(
                                                                            new FieldVector3D<>(
                                                                                            field,
                                                                                            Vector3D.ZERO),
                                                                            new FieldVector3D<>(
                                                                                            field,
                                                                                            Vector3D.ZERO)));

        // Compute rendez-vous transfer using the Clohessy_Wiltshire equations
        final FieldLambertBoundaryVelocities<Binary64> rdvSolution =
                        (new FieldClohessyWiltshireRendezVous<Binary64>()).computeRendezVous(pvtChaserInitial,
                                                                                             pvtChaserFinal, LOFType.QSW,
                                                                                             targetOrbit);

        // Define reference values
        final Vector3D v1Ref = new Vector3D(9.357511488320982, -46.75115105876742, 8.02971971420528);
        final Vector3D v2Ref = new Vector3D(-25.820815904440863, -0.4723510587678277, -24.493024130325324);

        final Vector3D deltaV1Ref = new Vector3D(29.35751148832098, -66.75115105876742, 13.02971971420528);
        final Vector3D deltaV2Ref = new Vector3D(25.820815904440863, 0.4723510587678277, 24.493024130325324);

        // Check that boundary velocities and ΔV vectors are correct
        TestUtils.validateFieldVector3D(v1Ref, rdvSolution.getInitialVelocity(), NUMERICAL_TOLERANCE);
        TestUtils.validateFieldVector3D(v2Ref, rdvSolution.getTerminalVelocity(), NUMERICAL_TOLERANCE);

        TestUtils.validateFieldVector3D(deltaV1Ref,
                                        rdvSolution.getInitialVelocity().subtract(pvtChaserInitial.getVelocity()),
                                        NUMERICAL_TOLERANCE);
        TestUtils.validateFieldVector3D(deltaV2Ref,
                                        pvtChaserFinal.getVelocity().subtract(rdvSolution.getTerminalVelocity()),
                                        NUMERICAL_TOLERANCE);

        // Check the conversion to a non-field instance
        final LambertBoundaryVelocities realSolution = rdvSolution.toLambertBoundaryVelocities();
        TestUtils.validateVector3D(v1Ref, realSolution.getInitialVelocity(), NUMERICAL_TOLERANCE);
        TestUtils.validateVector3D(v2Ref, realSolution.getTerminalVelocity(), NUMERICAL_TOLERANCE);
    }

    /**
     * With a {@link Gradient} target orbit (free parameter 0 on the semi-major axis) and a first waypoint date with a
     * non-zero field part (free parameter 1 on its time shift), waypoints in LVLH_CCSDS (not the QSW frame of the
     * equations) are converted without exception and the derivatives of the velocities match finite differences of
     * the non-Field computation.
     */
    @Test
    void testGradient() {
        final GradientField field = GradientField.getField(2);
        final KeplerianOrbit reference = circularTarget(0.);
        final Gradient zero = field.getZero();
        final FieldKeplerianOrbit<Gradient> targetOrbit =
            new FieldKeplerianOrbit<>(Gradient.variable(2, 0, reference.getA()), zero, zero.add(reference.getI()),
                                      zero, zero.add(reference.getRightAscensionOfAscendingNode()),
                                      zero.add(reference.getMeanAnomaly()), PositionAngleType.MEAN,
                                      reference.getFrame(), new FieldAbsoluteDate<>(field, reference.getDate()),
                                      zero.add(reference.getMu()));
        final FieldAbsoluteDate<Gradient> initialDate =
            targetOrbit.getDate().shiftedBy(Gradient.variable(2, 1, INITIAL_SHIFT));
        final FieldAbsoluteDate<Gradient> finalDate = targetOrbit.getDate().shiftedBy(FINAL_SHIFT);
        final TimeStampedFieldPVCoordinates<Gradient> initialLvlh =
            new TimeStampedFieldPVCoordinates<>(initialDate, new FieldPVCoordinates<>(field,
                                                new PVCoordinates(INITIAL_POSITION, Vector3D.ZERO)));
        final TimeStampedFieldPVCoordinates<Gradient> finalLvlh =
            new TimeStampedFieldPVCoordinates<>(finalDate, new FieldPVCoordinates<>(field,
                                                new PVCoordinates(FINAL_POSITION, Vector3D.ZERO)));

        final FieldLambertBoundaryVelocities<Gradient> solution =
            new FieldClohessyWiltshireRendezVous<Gradient>().computeRendezVous(initialLvlh, finalLvlh,
                                                                               LOFType.LVLH_CCSDS, targetOrbit);

        // Values match the non-Field computation
        final LambertBoundaryVelocities plain = plainSolution(0., 0.);
        TestUtils.validateFieldVector3D(plain.getInitialVelocity(), solution.getInitialVelocity(), 1e-12);
        TestUtils.validateFieldVector3D(plain.getTerminalVelocity(), solution.getTerminalVelocity(), 1e-12);

        // Derivatives match central finite differences
        final double hA = 1.0;
        final double hT = 0.1;
        final Vector3D dVda = plainSolution(hA, 0.).getInitialVelocity()
                              .subtract(plainSolution(-hA, 0.).getInitialVelocity()).scalarMultiply(0.5 / hA);
        final Vector3D dVdt = plainSolution(0., hT).getInitialVelocity()
                              .subtract(plainSolution(0., -hT).getInitialVelocity()).scalarMultiply(0.5 / hT);
        final FieldVector3D<Gradient> v = solution.getInitialVelocity();
        Assertions.assertTrue(dVda.getNorm() > 0.);
        Assertions.assertTrue(dVdt.getNorm() > 0.);
        TestUtils.validateVector3D(dVda, new Vector3D(v.getX().getPartialDerivative(0), v.getY().getPartialDerivative(0),
                                                      v.getZ().getPartialDerivative(0)), 1e-6 * dVda.getNorm());
        TestUtils.validateVector3D(dVdt, new Vector3D(v.getX().getPartialDerivative(1), v.getY().getPartialDerivative(1),
                                                      v.getZ().getPartialDerivative(1)), 1e-6 * dVdt.getNorm());
    }

    /** Time shift (s) of the first waypoint of {@link #testGradient()} from the target orbit epoch. */
    private static final double INITIAL_SHIFT = 300.;

    /** Time shift (s) of the last waypoint of {@link #testGradient()} from the target orbit epoch. */
    private static final double FINAL_SHIFT = 2400.;

    /** Position (m) of the first waypoint of {@link #testGradient()}, in LVLH_CCSDS. */
    private static final Vector3D INITIAL_POSITION = new Vector3D(1000, -40, 150);

    /** Position (m) of the last waypoint of {@link #testGradient()}, in LVLH_CCSDS. */
    private static final Vector3D FINAL_POSITION = new Vector3D(100, 5, -20);

    /**
     * Non-Field counterpart of {@link #testGradient()}.
     *
     * @param deltaA     semi-major axis offset (m)
     * @param deltaShift offset (s) of the first waypoint date
     * @return boundary velocities
     */
    private static LambertBoundaryVelocities plainSolution(final double deltaA, final double deltaShift) {
        final KeplerianOrbit targetOrbit = circularTarget(deltaA);
        return ClohessyWiltshireRendezVous.computeRendezVous(
            new TimeStampedPVCoordinates(targetOrbit.getDate().shiftedBy(INITIAL_SHIFT + deltaShift),
                                         INITIAL_POSITION, Vector3D.ZERO),
            new TimeStampedPVCoordinates(targetOrbit.getDate().shiftedBy(FINAL_SHIFT), FINAL_POSITION, Vector3D.ZERO),
            LOFType.LVLH_CCSDS, targetOrbit);
    }

    /**
     * Builds a circular inclined target orbit.
     *
     * @param deltaA semi-major axis offset (m)
     * @return target orbit
     */
    private static KeplerianOrbit circularTarget(final double deltaA) {
        return new KeplerianOrbit(7000e3 + deltaA, 0., 0.9, 0., 0.2, 0.5, PositionAngleType.MEAN,
                                  FramesFactory.getGCRF(), AbsoluteDate.J2000_EPOCH, Constants.EIGEN5C_EARTH_MU);
    }

}
