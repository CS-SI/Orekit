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
package org.orekit.propagation.relative.yamanakaankersen;

import org.hipparchus.analysis.differentiation.Gradient;
import org.hipparchus.analysis.differentiation.GradientField;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalArgumentException;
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
import org.orekit.frames.FieldTransform;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOF;
import org.orekit.frames.LOFType;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.FieldOrbit;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.*;

class FieldYamanakaAnkersenRendezVousTest {

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    /**
     * Tests a transfer computation using the Yamanaka-Ankersen Equations. Source for numerical values : Orbital
     * Mechanics for Engineering Students, Curtis. Chap 7. Page 332. Numerical values are coming from a
     * Clohessy-Wiltshire RDV exercise given in QSW local orbital frame. Input data are given in QSW, and output data
     * from Yamanaka-AnkersenRendezVous computation (in LVLH CCSDS) are converted to QSW frame to be compared with the
     * numerical values.
     */
    @Test
    void testTransferComputation() {
        final Binary64Field field = Binary64Field.getInstance();

        final double n = 0.00115697; // Mean motion of target's orbit
        final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);// Target orbit's radius
        final FieldAbsoluteDate<Binary64> epoch = new FieldAbsoluteDate<>(field, AbsoluteDate.J2000_EPOCH);
        final FieldAbsoluteDate<Binary64> rdvDate = epoch.shiftedBy(8 * 3600);

        // Target's orbit
        final FieldKeplerianOrbit<Binary64> targetOrbit = new FieldKeplerianOrbit<>(field,
                                                                                    new KeplerianOrbit(rTarget, 0.0,
                                                                                                       0.0, 0.0, 0.0,
                                                                                                       0.0,
                                                                                                       PositionAngleType.TRUE,
                                                                                                       FramesFactory.getGCRF(),
                                                                                                       AbsoluteDate.J2000_EPOCH,
                                                                                                       Constants.EIGEN5C_EARTH_MU));

        // Start and end conditions of the transfer, expressed in the target's QSW LOF (Curtis book)
        TimeStampedFieldPVCoordinates<Binary64> pvtChaserInitial =
                        new TimeStampedFieldPVCoordinates<>(epoch,
                                                            new FieldPVCoordinates<>(
                                                                            field,
                                                                            new PVCoordinates(
                                                                                            new Vector3D(20.0e3,
                                                                                                         20.0e3,
                                                                                                         20.0e3),
                                                                                            new Vector3D(-0.02e3,
                                                                                                         0.02e3,
                                                                                                         -0.005e3))));
        TimeStampedFieldPVCoordinates<Binary64> pvtChaserFinal =
                        new TimeStampedFieldPVCoordinates<>(rdvDate,
                                                            new FieldPVCoordinates<>(
                                                                            field,
                                                                            new PVCoordinates(
                                                                                            Vector3D.ZERO,
                                                                                            Vector3D.ZERO)));

        // Compute rendez-vous transfer using the Yamanaka-Ankersen equations, from waypoints in QSW
        final FieldLambertBoundaryVelocities<Binary64> rdvSolution =
                        (new FieldYamanakaAnkersenRendezVous<Binary64>()).computeRendezVous(pvtChaserInitial,
                                                                                            pvtChaserFinal,
                                                                                            LOFType.QSW,
                                                                                            targetOrbit);

        // Conversion of computeRendezVous output (LVLH CCSDS) to QSW LOF to compare them with numerical values from
        // Curtis.
        final FieldTransform<Binary64> initialLvlhToQsw = lvlhToQsw(targetOrbit, epoch);
        final FieldTransform<Binary64> finalLvlhToQsw   = lvlhToQsw(targetOrbit, rdvDate);
        final TimeStampedFieldPVCoordinates<Binary64> pvt1 =
                        initialLvlhToQsw.transformPVCoordinates(new TimeStampedFieldPVCoordinates<>(
                                        epoch,
                                        initialLvlhToQsw.getInverse().transformPosition(pvtChaserInitial.getPosition()),
                                        rdvSolution.getInitialVelocity(), FieldVector3D.getZero(field)));
        final TimeStampedFieldPVCoordinates<Binary64> pvt2 =
                        finalLvlhToQsw.transformPVCoordinates(new TimeStampedFieldPVCoordinates<>(
                                        rdvDate,
                                        finalLvlhToQsw.getInverse().transformPosition(pvtChaserFinal.getPosition()),
                                        rdvSolution.getTerminalVelocity(), FieldVector3D.getZero(field)));

        final FieldVector3D<Binary64> deltaV1 = pvt1.getVelocity().subtract(pvtChaserInitial.getVelocity());
        final FieldVector3D<Binary64> deltaV2 = pvtChaserFinal.getVelocity().subtract(pvt2.getVelocity());

        // Define reference values
        final TimeStampedPVCoordinates pvt1Ref = new TimeStampedPVCoordinates(
                        new AbsoluteDate(2000, 1, 1, 11, 58, 55.816, TimeScalesFactory.getUTC()),
                        new Vector3D(20000.0, 20000.0, 20000.0),
                        new Vector3D(9.357511488320982, -46.75115105876742, 8.02971971420528));
        final TimeStampedPVCoordinates pvt2Ref = new TimeStampedPVCoordinates(
                        new AbsoluteDate(2000, 1, 1, 19, 58, 55.816, TimeScalesFactory.getUTC()),
                        new Vector3D(0.0, 0.0, 0.0),
                        new Vector3D(-25.820815904440863, -0.4723510587678277, -24.493024130325324));

        final Vector3D deltaV1Ref = new Vector3D(29.357511488321, -66.751151058767, 13.029719714205);
        final Vector3D deltaV2Ref = new Vector3D(25.820815904441,   0.472351058768, 24.493024130325);

        // Check that PVTs and ΔV vectors are correct
        Assertions.assertEquals(pvt1Ref.getDate().toDouble(),
                                pvt1.getDate().toAbsoluteDate().toDouble(), 0);
        TestUtils.validateFieldVector3D(pvt1Ref.getPosition(), pvt1.getPosition(), 1e-11);
        TestUtils.validateFieldVector3D(pvt1Ref.getVelocity(), pvt1.getVelocity(), 1e-12);

        Assertions.assertEquals(pvt2Ref.getDate().toDouble(), pvt2.getDate().toAbsoluteDate().toDouble(),
                                0);
        TestUtils.validateFieldVector3D(pvt2Ref.getPosition(), pvt2.getPosition(), 0);
        TestUtils.validateFieldVector3D(pvt2Ref.getVelocity(), pvt2.getVelocity(), 1e-11);

        TestUtils.validateFieldVector3D(deltaV1Ref, deltaV1, 1e-11);
        TestUtils.validateFieldVector3D(deltaV2Ref, deltaV2, 1e-10);

    }

    /** A zero-duration transfer is singular and must be rejected. */
    @Test
    void testSingularTransfer() {
        final Binary64Field field = Binary64Field.getInstance();
        final FieldKeplerianOrbit<Binary64> targetOrbit = new FieldKeplerianOrbit<>(field,
            new KeplerianOrbit(7000e3, 0.1, 0.0, 0.0, 0.0, 0.0, PositionAngleType.TRUE, FramesFactory.getGCRF(),
                               AbsoluteDate.J2000_EPOCH, Constants.EIGEN5C_EARTH_MU));
        final TimeStampedFieldPVCoordinates<Binary64> pvt = new TimeStampedFieldPVCoordinates<>(field,
            new TimeStampedPVCoordinates(AbsoluteDate.J2000_EPOCH, new Vector3D(100, 0, 0), Vector3D.ZERO));
        final MathIllegalArgumentException exception = Assertions.assertThrows(MathIllegalArgumentException.class,
            () -> new FieldYamanakaAnkersenRendezVous<Binary64>()
                .computeRendezVous(pvt, pvt, LOFType.LVLH_CCSDS, targetOrbit));
        Assertions.assertEquals(LocalizedCoreFormats.SINGULAR_MATRIX, exception.getSpecifier());
    }

    /**
     * Waypoints given in QSW must give exactly the same velocities as the same waypoints converted by the caller to
     * LVLH_CCSDS with {@link LOF#transformFromLOFInToLOFOut} and the target orbit's position-velocity.
     */
    @Test
    void testWaypointsLofConversion() {
        final Binary64Field field = Binary64Field.getInstance();
        final FieldKeplerianOrbit<Binary64> targetOrbit = new FieldKeplerianOrbit<>(field, eccentricTarget(0.));
        final FieldAbsoluteDate<Binary64> epoch = targetOrbit.getDate();
        final TimeStampedFieldPVCoordinates<Binary64> initialQsw = new TimeStampedFieldPVCoordinates<>(field,
            new TimeStampedPVCoordinates(epoch.toAbsoluteDate().shiftedBy(300.), new Vector3D(-150, 1000, 40),
                                         new Vector3D(0.1, -0.2, 0.05)));
        final TimeStampedFieldPVCoordinates<Binary64> finalQsw = new TimeStampedFieldPVCoordinates<>(field,
            new TimeStampedPVCoordinates(epoch.toAbsoluteDate().shiftedBy(2400.), new Vector3D(20, 100, -5),
                                         Vector3D.ZERO));

        final FieldYamanakaAnkersenRendezVous<Binary64> rdv = new FieldYamanakaAnkersenRendezVous<>();
        final FieldLambertBoundaryVelocities<Binary64> fromQsw =
                        rdv.computeRendezVous(initialQsw, finalQsw, LOFType.QSW, targetOrbit);
        final FieldLambertBoundaryVelocities<Binary64> fromLvlh =
                        rdv.computeRendezVous(toLvlh(initialQsw, targetOrbit), toLvlh(finalQsw, targetOrbit),
                                              LOFType.LVLH_CCSDS, targetOrbit);

        TestUtils.validateFieldVector3D(fromLvlh.getInitialVelocity().toVector3D(), fromQsw.getInitialVelocity(), 0);
        TestUtils.validateFieldVector3D(fromLvlh.getTerminalVelocity().toVector3D(), fromQsw.getTerminalVelocity(), 0);
    }

    /**
     * With a {@link Gradient} target orbit (free parameter 0 on the semi-major axis) and a first waypoint date with a
     * non-zero field part (free parameter 1 on its time shift), the QSW waypoints are converted without exception and
     * the derivatives of the velocities match finite differences of the non-Field computation.
     */
    @Test
    void testGradient() {
        final GradientField field = GradientField.getField(2);
        final KeplerianOrbit reference = eccentricTarget(0.);
        final Gradient zero = field.getZero();
        final FieldKeplerianOrbit<Gradient> targetOrbit =
            new FieldKeplerianOrbit<>(Gradient.variable(2, 0, reference.getA()), zero.add(reference.getE()),
                                      zero.add(reference.getI()), zero.add(reference.getPeriapsisArgument()),
                                      zero.add(reference.getRightAscensionOfAscendingNode()),
                                      zero.add(reference.getTrueAnomaly()), PositionAngleType.TRUE,
                                      reference.getFrame(), new FieldAbsoluteDate<>(field, reference.getDate()),
                                      zero.add(reference.getMu()));
        final FieldAbsoluteDate<Gradient> initialDate =
            targetOrbit.getDate().shiftedBy(Gradient.variable(2, 1, INITIAL_SHIFT));
        final FieldAbsoluteDate<Gradient> finalDate = targetOrbit.getDate().shiftedBy(FINAL_SHIFT);
        final TimeStampedFieldPVCoordinates<Gradient> initialQsw =
            new TimeStampedFieldPVCoordinates<>(initialDate, new FieldPVCoordinates<>(field,
                                                new PVCoordinates(INITIAL_POSITION, Vector3D.ZERO)));
        final TimeStampedFieldPVCoordinates<Gradient> finalQsw =
            new TimeStampedFieldPVCoordinates<>(finalDate, new FieldPVCoordinates<>(field,
                                                new PVCoordinates(FINAL_POSITION, Vector3D.ZERO)));

        final FieldLambertBoundaryVelocities<Gradient> solution =
            new FieldYamanakaAnkersenRendezVous<Gradient>().computeRendezVous(initialQsw, finalQsw, LOFType.QSW,
                                                                              targetOrbit);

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

    /** Position (m) of the first waypoint of {@link #testGradient()}, in QSW. */
    private static final Vector3D INITIAL_POSITION = new Vector3D(-150, 1000, 40);

    /** Position (m) of the last waypoint of {@link #testGradient()}, in QSW. */
    private static final Vector3D FINAL_POSITION = new Vector3D(20, 100, -5);

    /**
     * Non-Field counterpart of {@link #testGradient()}.
     *
     * @param deltaA      semi-major axis offset (m)
     * @param deltaShift  offset (s) of the first waypoint date
     * @return boundary velocities
     */
    private static LambertBoundaryVelocities plainSolution(final double deltaA, final double deltaShift) {
        final KeplerianOrbit targetOrbit = eccentricTarget(deltaA);
        return YamanakaAnkersenRendezVous.computeRendezVous(
            new TimeStampedPVCoordinates(targetOrbit.getDate().shiftedBy(INITIAL_SHIFT + deltaShift),
                                         INITIAL_POSITION, Vector3D.ZERO),
            new TimeStampedPVCoordinates(targetOrbit.getDate().shiftedBy(FINAL_SHIFT), FINAL_POSITION, Vector3D.ZERO),
            LOFType.QSW, targetOrbit);
    }

    /**
     * Builds an eccentric and inclined target orbit.
     *
     * @param deltaA semi-major axis offset (m)
     * @return target orbit
     */
    private static KeplerianOrbit eccentricTarget(final double deltaA) {
        return new KeplerianOrbit(8000e3 + deltaA, 0.1, 0.9, 0.3, 0.2, 0.5, PositionAngleType.TRUE,
                                  FramesFactory.getGCRF(), AbsoluteDate.J2000_EPOCH, Constants.EIGEN5C_EARTH_MU);
    }

    /**
     * Converts a PVT from the target's QSW to its LVLH_CCSDS local orbital frame.
     *
     * @param pvtQsw      PVT in QSW
     * @param targetOrbit target orbit
     * @return PVT in LVLH_CCSDS
     */
    private static TimeStampedFieldPVCoordinates<Binary64> toLvlh(final TimeStampedFieldPVCoordinates<Binary64> pvtQsw,
                                                                  final FieldOrbit<Binary64> targetOrbit) {
        return LOF.transformFromLOFInToLOFOut(LOFType.QSW, LOFType.LVLH_CCSDS, pvtQsw.getDate(),
                                              targetOrbit.getPVCoordinates(pvtQsw.getDate(), targetOrbit.getFrame()))
                  .transformPVCoordinates(pvtQsw);
    }

    /**
     * Transform from the target's LVLH_CCSDS to its QSW local orbital frame.
     *
     * @param targetOrbit target orbit
     * @param date        date of the transform
     * @return transform
     */
    private static FieldTransform<Binary64> lvlhToQsw(final FieldOrbit<Binary64> targetOrbit,
                                                      final FieldAbsoluteDate<Binary64> date) {
        return LOF.transformFromLOFInToLOFOut(LOFType.LVLH_CCSDS, LOFType.QSW, date,
                                              targetOrbit.getPVCoordinates(date, targetOrbit.getFrame()));
    }

}
