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

import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.Utils;
import org.orekit.control.heuristics.lambert.LambertBoundaryVelocities;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOF;
import org.orekit.frames.LOFType;
import org.orekit.frames.Transform;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.Constants;
import org.orekit.utils.TimeStampedPVCoordinates;

class YamanakaAnkersenRendezVousTest {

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
        final double n = 0.00115697;// Mean motion of target's orbit
        final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);// Target orbit's radius
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final AbsoluteDate rdvDate = epoch.shiftedBy(8 * 3600);

        // Target's orbit
        final KeplerianOrbit targetOrbit = new KeplerianOrbit(rTarget, 0.0, 0.0, 0.0, 0.0, 0.0, PositionAngleType.TRUE,
                                                              FramesFactory.getGCRF(), epoch,
                                                              Constants.EIGEN5C_EARTH_MU);

        // Start and end conditions of the transfer, expressed in the target's QSW LOF (Curtis book)
        TimeStampedPVCoordinates pvtChaserInitial =
                        new TimeStampedPVCoordinates(epoch, new Vector3D(20.0e3, 20.0e3, 20.0e3),
                                                     new Vector3D(-0.02e3, 0.02e3, -0.005e3));
        TimeStampedPVCoordinates pvtChaserFinal =
                        new TimeStampedPVCoordinates(rdvDate, Vector3D.ZERO, Vector3D.ZERO);

        // Compute rendez-vous transfer using the Yamanaka-Ankersen equations, from waypoints in QSW
        final LambertBoundaryVelocities rdvSolution =
                        YamanakaAnkersenRendezVous.computeRendezVous(pvtChaserInitial, pvtChaserFinal, LOFType.QSW,
                                                                     targetOrbit);

        // Conversion of computeRendezVous output (LVLH CCSDS) to QSW LOF to compare them with numerical values from
        // Curtis.
        final Transform initialLvlhToQsw = lvlhToQsw(targetOrbit, epoch);
        final Transform finalLvlhToQsw   = lvlhToQsw(targetOrbit, rdvDate);
        final TimeStampedPVCoordinates pvt1 =
                        initialLvlhToQsw.transformPVCoordinates(new TimeStampedPVCoordinates(
                                        epoch, initialLvlhToQsw.getInverse().transformPosition(pvtChaserInitial.getPosition()),
                                        rdvSolution.getInitialVelocity()));
        final TimeStampedPVCoordinates pvt2 =
                        finalLvlhToQsw.transformPVCoordinates(new TimeStampedPVCoordinates(
                                        rdvDate, finalLvlhToQsw.getInverse().transformPosition(pvtChaserFinal.getPosition()),
                                        rdvSolution.getTerminalVelocity()));

        final Vector3D deltaV1 = pvt1.getVelocity().subtract(pvtChaserInitial.getVelocity());
        final Vector3D deltaV2 = pvtChaserFinal.getVelocity().subtract(pvt2.getVelocity());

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
        final Vector3D deltaV2Ref = new Vector3D(25.820815904441, 0.4723510587678, 24.493024130325);

        // Check that PVTs and ΔV vectors are correct
        Assertions.assertEquals(pvt1Ref.getDate().toDouble(), pvt1.getDate().toDouble(), 1.0e-8);
        TestUtils.validateVector3D(pvt1Ref.getPosition(), pvt1.getPosition(), 1e-9);
        TestUtils.validateVector3D(pvt1Ref.getVelocity(), pvt1.getVelocity(), 1e-12);

        Assertions.assertEquals(pvt2Ref.getDate().toDouble(), pvt2.getDate().toDouble(), 0);
        TestUtils.validateVector3D(pvt2Ref.getPosition(), pvt2.getPosition(), 0);
        TestUtils.validateVector3D(pvt2Ref.getVelocity(), pvt2.getVelocity(), 1e-11);

        TestUtils.validateVector3D(deltaV1Ref, deltaV1, 1e-11);
        TestUtils.validateVector3D(deltaV2Ref, deltaV2, 1e-10);
    }

    /**
     * Waypoints given in QSW must give exactly the same velocities as the same waypoints converted by the caller to
     * LVLH_CCSDS with {@link LOF#transformFromLOFInToLOFOut} and the target orbit's position-velocity: the conversion
     * uses this single target source and no other path.
     */
    @Test
    void testWaypointsLofConversion() {
        final KeplerianOrbit targetOrbit = eccentricTarget(AbsoluteDate.J2000_EPOCH);
        final TimeStampedPVCoordinates initialQsw =
                        new TimeStampedPVCoordinates(AbsoluteDate.J2000_EPOCH.shiftedBy(300.),
                                                     new Vector3D(-150, 1000, 40), new Vector3D(0.1, -0.2, 0.05));
        final TimeStampedPVCoordinates finalQsw =
                        new TimeStampedPVCoordinates(AbsoluteDate.J2000_EPOCH.shiftedBy(2400.),
                                                     new Vector3D(20, 100, -5), Vector3D.ZERO);

        final LambertBoundaryVelocities fromQsw =
                        YamanakaAnkersenRendezVous.computeRendezVous(initialQsw, finalQsw, LOFType.QSW, targetOrbit);
        final LambertBoundaryVelocities fromLvlh =
                        YamanakaAnkersenRendezVous.computeRendezVous(toLvlh(initialQsw, targetOrbit),
                                                                     toLvlh(finalQsw, targetOrbit),
                                                                     LOFType.LVLH_CCSDS, targetOrbit);

        TestUtils.validateVector3D(fromLvlh.getInitialVelocity(), fromQsw.getInitialVelocity(), 0);
        TestUtils.validateVector3D(fromLvlh.getTerminalVelocity(), fromQsw.getTerminalVelocity(), 0);
    }

    /** The target orbit may be dated at any epoch, not only at the date of the first waypoint. */
    @Test
    void testTargetOrbitEpochIndependent() {
        final KeplerianOrbit targetOrbit = eccentricTarget(AbsoluteDate.J2000_EPOCH);
        final TimeStampedPVCoordinates initialQsw =
                        new TimeStampedPVCoordinates(AbsoluteDate.J2000_EPOCH.shiftedBy(1800.),
                                                     new Vector3D(-150, 1000, 40), Vector3D.ZERO);
        final TimeStampedPVCoordinates finalQsw =
                        new TimeStampedPVCoordinates(AbsoluteDate.J2000_EPOCH.shiftedBy(3900.),
                                                     new Vector3D(20, 100, -5), Vector3D.ZERO);

        final LambertBoundaryVelocities atEpoch =
                        YamanakaAnkersenRendezVous.computeRendezVous(initialQsw, finalQsw, LOFType.QSW, targetOrbit);
        final LambertBoundaryVelocities atFirstWaypoint =
                        YamanakaAnkersenRendezVous.computeRendezVous(initialQsw, finalQsw, LOFType.QSW,
                                                                     targetOrbit.shiftedBy(1800.));

        final double scale = atEpoch.getInitialVelocity().getNorm();
        TestUtils.validateVector3D(atEpoch.getInitialVelocity(), atFirstWaypoint.getInitialVelocity(), 1e-12 * scale);
        TestUtils.validateVector3D(atEpoch.getTerminalVelocity(), atFirstWaypoint.getTerminalVelocity(),
                                   1e-12 * scale);
    }

    /** A zero-duration transfer is singular and must be rejected. */
    @Test
    void testSingularTransfer() {
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final KeplerianOrbit targetOrbit = new KeplerianOrbit(7000e3, 0.1, 0.0, 0.0, 0.0, 0.0, PositionAngleType.TRUE,
                                                              FramesFactory.getGCRF(), epoch,
                                                              Constants.EIGEN5C_EARTH_MU);
        final TimeStampedPVCoordinates pvt =
                        new TimeStampedPVCoordinates(epoch, new Vector3D(100, 0, 0), Vector3D.ZERO);
        final MathIllegalArgumentException exception = Assertions.assertThrows(MathIllegalArgumentException.class,
            () -> YamanakaAnkersenRendezVous.computeRendezVous(pvt, pvt, LOFType.LVLH_CCSDS, targetOrbit));
        Assertions.assertEquals(LocalizedCoreFormats.SINGULAR_MATRIX, exception.getSpecifier());
    }

    /**
     * Builds an eccentric and inclined target orbit, for which QSW and LVLH_CCSDS rotate with respect to the inertial
     * frame at a non-uniform rate.
     *
     * @param epoch orbit epoch
     * @return target orbit
     */
    private static KeplerianOrbit eccentricTarget(final AbsoluteDate epoch) {
        return new KeplerianOrbit(8000e3, 0.1, 0.9, 0.3, 0.2, 0.5, PositionAngleType.TRUE, FramesFactory.getGCRF(),
                                  epoch, Constants.EIGEN5C_EARTH_MU);
    }

    /**
     * Converts a PVT from the target's QSW to its LVLH_CCSDS local orbital frame.
     *
     * @param pvtQsw      PVT in QSW
     * @param targetOrbit target orbit
     * @return PVT in LVLH_CCSDS
     */
    private static TimeStampedPVCoordinates toLvlh(final TimeStampedPVCoordinates pvtQsw, final Orbit targetOrbit) {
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
    private static Transform lvlhToQsw(final Orbit targetOrbit, final AbsoluteDate date) {
        return LOF.transformFromLOFInToLOFOut(LOFType.LVLH_CCSDS, LOFType.QSW, date,
                                              targetOrbit.getPVCoordinates(date, targetOrbit.getFrame()));
    }

}
