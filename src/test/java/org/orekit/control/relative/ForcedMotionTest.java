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

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.Utils;
import org.orekit.control.relative.natural.CWNaturalCircumnavigation;
import org.orekit.control.relative.theories.CWTheory;
import org.orekit.control.relative.theories.YATheory;
import org.orekit.control.relative.waypoints.CircularRPO;
import org.orekit.control.relative.waypoints.LinearRPO;
import org.orekit.control.relative.waypoints.TearDropRPO;
import org.orekit.forces.maneuvers.ImpulseManeuver;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOF;
import org.orekit.frames.LOFType;
import org.orekit.frames.Transform;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.analytical.KeplerianPropagator;
import org.orekit.propagation.events.DateDetector;
import org.orekit.propagation.relative.clohessywiltshire.ClohessyWiltshireProvider;
import org.orekit.propagation.relative.maneuver.ClohessyWiltshireManeuver;
import org.orekit.propagation.relative.maneuver.RelativeManeuver;
import org.orekit.propagation.relative.maneuver.YamanakaAnkersenManeuver;
import org.orekit.propagation.relative.yamanakaankersen.YamanakaAnkersenProvider;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

class ForcedMotionTest {

    /**
     * Offset (s) between the target orbit date and the chaser's initial state,
     * which is the date of the first waypoint.
     * A detector set exactly at the start date of a propagation is not triggered,
     * so the first maneuver would be
     * missed.
     */
    private static final double INITIAL_STATE_OFFSET = 1e-15;

    /**
     * Tolerance (m) on the final relative positions of the Yamanaka-Ankersen based
     * tests (and of the natural
     * circumnavigation CW test, which goes through the same local orbital frames).
     * <p>
     * It was loosened from values between 1e-12 and 1e-7 after merging develop,
     * where
     * {@code YamanakaAnkersenRendezVous} started building the target's LOF from a
     * {@code KeplerianExtendedPositionProvider} instead of a
     * {@code KeplerianPropagator} (see
     * {@code LocalOrbitalFrame}). This is mathematically equivalent but follows a
     * different floating point path, which
     * changes the results by about 1e-9 relative, i.e. up to ~1e-7 m on 100 m to
     * 200 m trajectories.
     * </p>
     */
    private static final double POSITION_TOLERANCE = 1e-6;

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    /**
     * Converts a chaser PVT expressed in QSW (the waypoints' convention) into the
     * genuine LVLH_CCSDS frame required by
     * {@link YamanakaAnkersenProvider}.
     */
    private static TimeStampedPVCoordinates toLvlhCcsds(final TimeStampedPVCoordinates pvQsw, final Orbit targetOrbit) {
        final Transform qswToLvlhCcsds = LOF.transformFromLOFInToLOFOut(LOFType.QSW, LOFType.LVLH_CCSDS,
                pvQsw.getDate(),
                targetOrbit.getPVCoordinates());
        return qswToLvlhCcsds.transformPVCoordinates(pvQsw);
    }

    /**
     * Keplerian propagation of a linear transfer using Clohessy-Wiltshire
     * maneuvers. Test if the chaser position at the
     * end of the propagation is the same as the final position on the linear path.
     */
    @Test
    void testLinearTransferPropagationCW() {
        final double n = 0.0011569;
        final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final AbsoluteDate finalDate = epoch.shiftedBy(2000.);

        final KeplerianOrbit targetOrbit = new KeplerianOrbit(
                rTarget,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                PositionAngleType.MEAN,
                FramesFactory.getGCRF(),
                epoch,
                Constants.EIGEN5C_EARTH_MU);

        final TimeStampedPVCoordinates pvtChaserInitial = new TimeStampedPVCoordinates(
                epoch.shiftedBy(INITIAL_STATE_OFFSET),
                new Vector3D(0, -1.0e3, 0),
                new Vector3D(-0.02e3, 0.02e3, -0.005e3));
        final TimeStampedPVCoordinates pvtChaserFinal = new TimeStampedPVCoordinates(finalDate, new Vector3D(200, 0, 0),
                Vector3D.ZERO);

        final ClohessyWiltshireProvider cwProvider = new ClohessyWiltshireProvider(targetOrbit, pvtChaserInitial);
        final ForcedMotion forcedMotion = new ForcedMotion(new CWTheory(cwProvider),
                new LinearRPO(pvtChaserInitial, 6, pvtChaserFinal));

        final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
        propagator.addAdditionalDataProvider(cwProvider);
        for (final RelativeManeuver maneuver : forcedMotion.forcedManeuvers(pvtChaserInitial.getVelocity(), LOFType.QSW,
                targetOrbit)) {
            propagator.addEventDetector(maneuver);
        }

        final SpacecraftState finalState = propagator.propagate(finalDate.shiftedBy(1e-12));
        final double[] finalChaser = cwProvider.getAdditionalData(finalState);
        Assertions.assertEquals(pvtChaserFinal.getPosition().getX(), finalChaser[0], 1e-11);
        Assertions.assertEquals(pvtChaserFinal.getPosition().getY(), finalChaser[1], 7.71e-12);
        Assertions.assertEquals(pvtChaserFinal.getPosition().getZ(), finalChaser[2], 0);
    }

    /**
     * Keplerian propagation of a linear transfer using Yamanaka-Ankersen maneuvers.
     * Test if the chaser position at the
     * end of the propagation is the same as the final position on the linear path.
     */
    @Test
    void testLinearTransferPropagationYA() {
        final double n = 0.0011569;
        final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final AbsoluteDate finalDate = epoch.shiftedBy(2000.);

        final KeplerianOrbit targetOrbit = new KeplerianOrbit(
                rTarget,
                0.1,
                0.0,
                0.0,
                0.0,
                0.0,
                PositionAngleType.MEAN,
                FramesFactory.getGCRF(),
                epoch,
                Constants.EIGEN5C_EARTH_MU);

        final TimeStampedPVCoordinates pvtChaserInitial = new TimeStampedPVCoordinates(
                epoch.shiftedBy(INITIAL_STATE_OFFSET),
                new Vector3D(0, -1.0e3, 0),
                new Vector3D(-0.02e3, 0.02e3, -0.005e3));
        final TimeStampedPVCoordinates pvtChaserFinal = new TimeStampedPVCoordinates(finalDate, new Vector3D(200, 0, 0),
                Vector3D.ZERO);

        // YamanakaAnkersenProvider natively works in LVLH_CCSDS, while waypoints are
        // expressed in QSW.
        final YamanakaAnkersenProvider yaProvider = new YamanakaAnkersenProvider(targetOrbit,
                toLvlhCcsds(pvtChaserInitial, targetOrbit));
        final ForcedMotion forcedMotion = new ForcedMotion(new YATheory(yaProvider),
                new LinearRPO(pvtChaserInitial, 6, pvtChaserFinal));

        final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
        propagator.addAdditionalDataProvider(yaProvider);
        for (final RelativeManeuver maneuver : forcedMotion.forcedManeuvers(pvtChaserInitial.getVelocity(), LOFType.QSW,
                targetOrbit)) {
            propagator.addEventDetector(maneuver);
        }

        final SpacecraftState finalState = propagator.propagate(finalDate.shiftedBy(1e-12));
        final double[] finalChaser = yaProvider.getAdditionalData(finalState);
        final Vector3D expectedFinal = toLvlhCcsds(pvtChaserFinal, targetOrbit).getPosition();
        Assertions.assertEquals(expectedFinal.getX(), finalChaser[0], POSITION_TOLERANCE);
        Assertions.assertEquals(expectedFinal.getY(), finalChaser[1], POSITION_TOLERANCE);
        Assertions.assertEquals(expectedFinal.getZ(), finalChaser[2], POSITION_TOLERANCE);
    }

    /**
     * Keplerian propagation of a forced circular transfer using Clohessy-Wiltshire
     * maneuvers. Test if the chaser
     * position at the end of the propagation (3 relative orbit periods) is the same
     * as the first waypoint on the
     * circle.
     */
    @Test
    void testForcedCircularPropagationCW() {
        final double n = 0.0011569;
        final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;

        final KeplerianOrbit targetOrbit = new KeplerianOrbit(
                rTarget,
                0.,
                0.0,
                0.0,
                0.0,
                0.0,
                PositionAngleType.MEAN,
                FramesFactory.getGCRF(),
                epoch,
                Constants.EIGEN5C_EARTH_MU);

        final TimeStampedPVCoordinates pvtChaserInitial = new TimeStampedPVCoordinates(
                epoch.shiftedBy(INITIAL_STATE_OFFSET),
                new Vector3D(0, -100, 0),
                new Vector3D(-0.02e3, 0.02e3, -0.005e3));

        final ClohessyWiltshireProvider cwProvider = new ClohessyWiltshireProvider(targetOrbit, pvtChaserInitial);
        final CircularRPO circularRPO = new CircularRPO(pvtChaserInitial.getDate(), Vector3D.ZERO, 100., 0., 0., 1000.,
                10, 3, 0., false);
        final ForcedMotion forcedMotion = new ForcedMotion(new CWTheory(cwProvider), circularRPO);
        final List<TimeStampedPVCoordinates> waypoints = circularRPO.waypoints();

        final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
        propagator.addAdditionalDataProvider(cwProvider);
        for (final RelativeManeuver maneuver : forcedMotion.forcedManeuvers(pvtChaserInitial.getVelocity(), LOFType.QSW,
                targetOrbit)) {
            propagator.addEventDetector(maneuver);
        }

        // 500s to join the circle (closed by the default circular waypoints) +
        // 3 revolutions of 1000s.
        final SpacecraftState finalState = propagator.propagate(epoch.shiftedBy(3000 + 1e-12));
        final double[] finalChaser = cwProvider.getAdditionalData(finalState);
        Assertions.assertEquals(waypoints.getFirst().getPosition().getX(), finalChaser[0], 2.22e-12);
        Assertions.assertEquals(waypoints.getFirst().getPosition().getY(), finalChaser[1], 1e-11);
        Assertions.assertEquals(waypoints.getFirst().getPosition().getZ(), finalChaser[2], 0);
    }

    /**
     * Keplerian propagation of a forced circular transfer using Yamanaka-Ankersen
     * maneuvers. Test if the chaser
     * position at the end of the propagation (3 relative orbit periods) is the same
     * as the first waypoint on the
     * circle.
     */
    @Test
    void testForcedCircularPropagationYA() {
        final double n = 0.0011569;
        final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;

        final KeplerianOrbit targetOrbit = new KeplerianOrbit(
                rTarget,
                0.1,
                0.0,
                0.0,
                0.0,
                0.0,
                PositionAngleType.MEAN,
                FramesFactory.getGCRF(),
                epoch,
                Constants.EIGEN5C_EARTH_MU);

        final TimeStampedPVCoordinates pvtChaserInitial = new TimeStampedPVCoordinates(
                epoch.shiftedBy(INITIAL_STATE_OFFSET),
                new Vector3D(0, -100, 0),
                new Vector3D(-0.02e3, 0.02e3, -0.005e3));

        final TimeStampedPVCoordinates pvtChaserInitialLvlh = toLvlhCcsds(pvtChaserInitial, targetOrbit);
        final YamanakaAnkersenProvider yaProvider = new YamanakaAnkersenProvider(targetOrbit, pvtChaserInitialLvlh);
        final CircularRPO circularRPO = new CircularRPO(pvtChaserInitial.getDate(), Vector3D.ZERO, 100., 0., 0., 1000.,
                10, 3, 0., false);
        final ForcedMotion forcedMotion = new ForcedMotion(new YATheory(yaProvider), circularRPO);
        final List<TimeStampedPVCoordinates> waypoints = circularRPO.waypoints();

        final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
        propagator.addAdditionalDataProvider(yaProvider);
        for (final RelativeManeuver maneuver : forcedMotion.forcedManeuvers(pvtChaserInitialLvlh.getVelocity(),
                LOFType.LVLH_CCSDS, targetOrbit)) {
            propagator.addEventDetector(maneuver);
        }

        final SpacecraftState finalState = propagator.propagate(epoch.shiftedBy(3000 + 1e-12));
        final double[] finalChaser = yaProvider.getAdditionalData(finalState);
        final Vector3D expectedFirst = toLvlhCcsds(waypoints.getFirst(), targetOrbit).getPosition();
        Assertions.assertEquals(expectedFirst.getX(), finalChaser[0], POSITION_TOLERANCE);
        Assertions.assertEquals(expectedFirst.getY(), finalChaser[1], POSITION_TOLERANCE);
        Assertions.assertEquals(expectedFirst.getZ(), finalChaser[2], POSITION_TOLERANCE);
    }

    /**
     * Keplerian propagation of a natural circumnavigation transfer using
     * Clohessy-Wiltshire maneuvers. Test if the
     * chaser position at the end of the propagation (one target orbit period) is
     * the same as the injection point.
     */
    @Test
    void testNaturalCircumnavigationCW() {
        final double n = 0.0011569;
        final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;

        final KeplerianOrbit targetOrbit = new KeplerianOrbit(
                rTarget,
                0,
                0.0,
                0.0,
                0.0,
                0.0,
                PositionAngleType.MEAN,
                FramesFactory.getGCRF(),
                epoch,
                Constants.EIGEN5C_EARTH_MU);

        final TimeStampedPVCoordinates pvtChaserInitial = new TimeStampedPVCoordinates(
                epoch.shiftedBy(INITIAL_STATE_OFFSET),
                new Vector3D(0, -1e3, 0),
                new Vector3D(-0.02e3, 0.02e3, -0.005e3));

        final ClohessyWiltshireProvider cwProvider = new ClohessyWiltshireProvider(targetOrbit, pvtChaserInitial);

        final AbsoluteDate injectionDate = epoch.shiftedBy(1000.);
        final double relativeSemiMajorAxis = 100;
        final TimeStampedPVCoordinates injectionPVT = new CWNaturalCircumnavigation(targetOrbit, injectionDate,
                relativeSemiMajorAxis, 0.3)
                .getChaserRelativePVCoordinates(LOFType.QSW);

        final ForcedMotion linearForcedMotion = new ForcedMotion(new CWTheory(cwProvider),
                new LinearRPO(pvtChaserInitial, 10, injectionPVT));

        final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
        propagator.addAdditionalDataProvider(cwProvider);
        for (final RelativeManeuver maneuver : linearForcedMotion.forcedManeuvers(pvtChaserInitial.getVelocity(),
                LOFType.QSW, targetOrbit)) {
            propagator.addEventDetector(maneuver);
        }

        final SpacecraftState targetAtInjection = propagator.propagate(injectionDate);
        final double[] chaserBeforeInjection = cwProvider.getAdditionalData(targetAtInjection);
        final Vector3D velocityBeforeInjection = new Vector3D(chaserBeforeInjection[3], chaserBeforeInjection[4],
                chaserBeforeInjection[5]);

        final Vector3D deltaV = injectionPVT.getVelocity().subtract(velocityBeforeInjection);
        final RelativeManeuver injectionManeuver = new ClohessyWiltshireManeuver(new DateDetector(injectionDate),
                deltaV, cwProvider);

        cwProvider.setInitialChaserPVTLof(pvtChaserInitial);
        propagator.resetInitialState(new SpacecraftState(targetOrbit));
        propagator.addEventDetector(injectionManeuver);

        final SpacecraftState finalTarget = propagator.propagate(injectionDate.shiftedBy(2 * FastMath.PI / n));
        final double[] chaserFinal = cwProvider.getAdditionalData(finalTarget);

        Assertions.assertEquals(0, chaserFinal[0], POSITION_TOLERANCE);
        Assertions.assertEquals(-relativeSemiMajorAxis, chaserFinal[1], POSITION_TOLERANCE);
        Assertions.assertEquals(0, chaserFinal[2], POSITION_TOLERANCE);
    }

    /**
     * Keplerian propagation of a natural circumnavigation transfer using
     * Yamanaka-Ankersen maneuvers. Test if the
     * chaser position at the end of the propagation (one target orbit period) is
     * the same as the injection point.
     */
    @Test
    void testNaturalCircumnavigationYA() {
        final double n = 0.0011569;
        final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;

        final KeplerianOrbit targetOrbit = new KeplerianOrbit(
                rTarget,
                0,
                0,
                0.0,
                0.0,
                0.0,
                PositionAngleType.MEAN,
                FramesFactory.getGCRF(),
                epoch,
                Constants.EIGEN5C_EARTH_MU);

        final TimeStampedPVCoordinates pvtChaserInitial = new TimeStampedPVCoordinates(
                epoch.shiftedBy(INITIAL_STATE_OFFSET),
                new Vector3D(0, -1e3, 0),
                new Vector3D(-0.02e3, 0.02e3, -0.005e3));

        final YamanakaAnkersenProvider yaProvider = new YamanakaAnkersenProvider(targetOrbit,
                toLvlhCcsds(pvtChaserInitial, targetOrbit));

        final AbsoluteDate injectionDate = epoch.shiftedBy(1000.);
        final double relativeSemiMajorAxis = 100;
        final TimeStampedPVCoordinates injectionPVT = new CWNaturalCircumnavigation(targetOrbit, injectionDate,
                relativeSemiMajorAxis, 0.3)
                .getChaserRelativePVCoordinates(LOFType.QSW);
        final TimeStampedPVCoordinates injectionPVTLvlhCcsds = toLvlhCcsds(injectionPVT, targetOrbit);

        final ForcedMotion linearForcedMotion = new ForcedMotion(new YATheory(yaProvider),
                new LinearRPO(pvtChaserInitial, 10, injectionPVT));

        final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
        propagator.addAdditionalDataProvider(yaProvider);
        for (final RelativeManeuver maneuver : linearForcedMotion.forcedManeuvers(pvtChaserInitial.getVelocity(),
                LOFType.QSW, targetOrbit)) {
            propagator.addEventDetector(maneuver);
        }

        final SpacecraftState targetAtInjection = propagator.propagate(injectionDate);
        final double[] chaserBeforeInjection = yaProvider.getAdditionalData(targetAtInjection);
        final Vector3D velocityBeforeInjection = new Vector3D(chaserBeforeInjection[3], chaserBeforeInjection[4],
                chaserBeforeInjection[5]);

        final Vector3D deltaV = injectionPVTLvlhCcsds.getVelocity().subtract(velocityBeforeInjection);
        final RelativeManeuver injectionManeuver = new YamanakaAnkersenManeuver(new DateDetector(injectionDate), deltaV,
                yaProvider);

        yaProvider.setInitialChaserPVTLof(toLvlhCcsds(pvtChaserInitial, targetOrbit));
        yaProvider.setTargetOrbit(targetOrbit);
        propagator.resetInitialState(new SpacecraftState(targetOrbit));
        propagator.addEventDetector(injectionManeuver);

        final SpacecraftState finalTarget = propagator.propagate(injectionDate.shiftedBy(2 * FastMath.PI / n));
        final double[] chaserFinal = yaProvider.getAdditionalData(finalTarget);

        // Expected point is the injection point (QSW: (0, -relativeSemiMajorAxis, 0)),
        // converted to LVLH_CCSDS.
        final TimeStampedPVCoordinates expectedFinalQsw = new TimeStampedPVCoordinates(
                finalTarget.getDate(),
                new Vector3D(0, -relativeSemiMajorAxis, 0),
                Vector3D.ZERO);
        final Vector3D expectedFinal = toLvlhCcsds(expectedFinalQsw, targetOrbit).getPosition();
        Assertions.assertEquals(expectedFinal.getX(), chaserFinal[0], POSITION_TOLERANCE);
        Assertions.assertEquals(expectedFinal.getY(), chaserFinal[1], POSITION_TOLERANCE);
        Assertions.assertEquals(expectedFinal.getZ(), chaserFinal[2], POSITION_TOLERANCE);
    }

    /**
     * Keplerian propagation of a teardrop maneuver scenario. The chaser goes from
     * an initial position to the teardrop's
     * turn-around point using linear maneuvers, then performs the teardrop
     * maneuvers (which, unlike the legacy design,
     * are now directly produced by {@link ForcedMotion} for a {@link TearDropRPO}).
     * Test if the chaser position at the
     * end of the propagation (5 teardrop periods) is at the maneuver point.
     */
    @Test
    void testTearDropPropagationCW() {
        final double n = 0.0011569;
        final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;

        final KeplerianOrbit targetOrbit = new KeplerianOrbit(
                rTarget,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                PositionAngleType.MEAN,
                FramesFactory.getGCRF(),
                epoch,
                Constants.EIGEN5C_EARTH_MU);

        final TimeStampedPVCoordinates pvtChaserInitial = new TimeStampedPVCoordinates(
                epoch.shiftedBy(INITIAL_STATE_OFFSET),
                new Vector3D(0, -1.0e3, 0),
                new Vector3D(-0.02e3, 0.02e3, -0.005e3));

        final AbsoluteDate injectionDate = epoch.shiftedBy(1000.);
        final ClohessyWiltshireProvider cwProvider = new ClohessyWiltshireProvider(targetOrbit, pvtChaserInitial);
        final CWTheory cwTheory = new CWTheory(cwProvider);

        final TearDropRPO tearDrop = new TearDropRPO(targetOrbit.getKeplerianMeanMotion(), 50, 100, 5, injectionDate);
        final double tearDropRelativePeriod = tearDrop.computeRelativeOrbitalPeriod();
        final List<TimeStampedPVCoordinates> tearDropWaypoints = tearDrop.waypoints();

        // Linear transfer from the initial position to the teardrop's injection
        // (turn-around) point.
        final ForcedMotion linearForcedMotion = new ForcedMotion(cwTheory,
                new LinearRPO(pvtChaserInitial, 10, tearDropWaypoints.getFirst()));

        final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
        propagator.addAdditionalDataProvider(cwProvider);
        for (final RelativeManeuver maneuver : linearForcedMotion.forcedManeuvers(pvtChaserInitial.getVelocity(),
                LOFType.QSW, targetOrbit)) {
            propagator.addEventDetector(maneuver);
        }

        final SpacecraftState targetAtInjection = propagator.propagate(injectionDate);
        final double[] chaserBeforeInjection = cwProvider.getAdditionalData(targetAtInjection);
        final Vector3D velocityBeforeInjection = new Vector3D(chaserBeforeInjection[3], chaserBeforeInjection[4],
                chaserBeforeInjection[5]);

        // Reset and apply the teardrop's own maneuvers: ForcedMotion directly
        // produces both the (near zero)
        // injection maneuver and the repeated bounce maneuvers.
        cwProvider.setInitialChaserPVTLof(pvtChaserInitial);
        propagator.resetInitialState(new SpacecraftState(targetOrbit));
        final ForcedMotion tearDropForcedMotion = new ForcedMotion(cwTheory, tearDrop);
        for (final RelativeManeuver maneuver : tearDropForcedMotion.forcedManeuvers(velocityBeforeInjection,
                LOFType.QSW, targetOrbit)) {
            propagator.addEventDetector(maneuver);
        }

        final SpacecraftState finalTarget = propagator
                .propagate(injectionDate.shiftedBy((5 + 1. / 2.) * tearDropRelativePeriod));
        final double[] finalChaser = cwProvider.getAdditionalData(finalTarget);
        Assertions.assertEquals(100, finalChaser[0], 1e-9);
        Assertions.assertEquals(0, finalChaser[1], 1e-9);
        Assertions.assertEquals(0, finalChaser[2], 0);
        Assertions.assertEquals(tearDropWaypoints.getLast().getVelocity().getX(), finalChaser[3], 1e-12);
        Assertions.assertEquals(tearDropWaypoints.getLast().getVelocity().getY(), finalChaser[4], 1e-12);
        Assertions.assertEquals(tearDropWaypoints.getLast().getVelocity().getZ(), finalChaser[5], 0);
    }

    /**
     * Compare transformation of relative maneuvers to impulse maneuvers. Assess the
     * transform of the deltaV in
     * {@link ForcedMotion#convertToImpulseManeuver} gives the same result as the
     * frame transform of the deltaV vector
     * itself.
     */
    @Test
    void testConvertToImpulseManeuver() {
        final List<AbsoluteDate> maneuverDates = new ArrayList<>();
        final AbsoluteDate firstManeuverDate = AbsoluteDate.J2000_EPOCH;
        final AbsoluteDate secondManeuverDate = firstManeuverDate.shiftedBy(1000);
        final AbsoluteDate thirdManeuverDate = firstManeuverDate.shiftedBy(2000);
        maneuverDates.add(firstManeuverDate);
        maneuverDates.add(secondManeuverDate);
        maneuverDates.add(thirdManeuverDate);

        final DateDetector firstManeuverDetector = new DateDetector(firstManeuverDate);
        final DateDetector secondManeuverDetector = new DateDetector(secondManeuverDate);
        final DateDetector thirdManeuverDetector = new DateDetector(thirdManeuverDate);

        final Vector3D firstDeltaV = new Vector3D(10, 13, 18);
        final Vector3D secondDeltaV = new Vector3D(-5, 65, -8.6);
        final Vector3D thirdDeltaV = new Vector3D(0, 15, 2);

        final KeplerianOrbit targetOrbit = new KeplerianOrbit(
                7000e3,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                PositionAngleType.MEAN,
                FramesFactory.getGCRF(),
                firstManeuverDate,
                Constants.EIGEN5C_EARTH_MU);
        final ClohessyWiltshireProvider cwProvider = new ClohessyWiltshireProvider(targetOrbit);

        final List<RelativeManeuver> relativeManeuvers = new ArrayList<>();
        relativeManeuvers.add(new ClohessyWiltshireManeuver(firstManeuverDetector, firstDeltaV, cwProvider));
        relativeManeuvers.add(new ClohessyWiltshireManeuver(secondManeuverDetector, secondDeltaV, cwProvider));
        relativeManeuvers.add(new ClohessyWiltshireManeuver(thirdManeuverDetector, thirdDeltaV, cwProvider));

        final List<ImpulseManeuver> impulseManeuvers = ForcedMotion.convertToImpulseManeuver(relativeManeuvers,
                targetOrbit, 0, LOFType.QSW);

        final List<Vector3D> deltaVInertial = new ArrayList<>();
        for (int i = 0; i < relativeManeuvers.size(); i++) {
            final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
            final SpacecraftState targetAtManeuver = propagator.propagate(maneuverDates.get(i));
            final Transform lofToInertial = LOFType.QSW
                    .transformFromInertial(maneuverDates.get(i), targetAtManeuver.getPVCoordinates())
                    .getInverse();
            deltaVInertial.add(lofToInertial.transformVector(relativeManeuvers.get(i).getDeltaV()));
        }

        for (int i = 0; i < impulseManeuvers.size(); i++) {
            Assertions.assertEquals(maneuverDates.get(i).toDouble(),
                    ((DateDetector) impulseManeuvers.get(i).getDetector()).getDate().toDouble(), 0);
            TestUtils.validateVector3D(deltaVInertial.get(i),
                    impulseManeuvers.get(i).getImpulseProvider().getImpulse(new SpacecraftState(targetOrbit), true), 0);
        }
    }

}
