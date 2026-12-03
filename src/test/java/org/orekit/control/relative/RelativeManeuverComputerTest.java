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

import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.Utils;
import org.orekit.control.relative.forced.CustomMotion;
import org.orekit.control.relative.forced.LinearMotion;
import org.orekit.control.relative.forced.TearDropMotion;
import org.orekit.control.relative.natural.CWNaturalCircumnavigation;
import org.orekit.control.relative.theories.CWTheory;
import org.orekit.control.relative.theories.YATheory;
import org.orekit.control.relative.forced.CircularMotion;
import org.orekit.forces.maneuvers.ImpulseManeuver;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOF;
import org.orekit.frames.LOFType;
import org.orekit.frames.Transform;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.analytical.KeplerianPropagator;
import org.orekit.propagation.events.ApsideDetector;
import org.orekit.propagation.events.DateDetector;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.relative.clohessywiltshire.ClohessyWiltshireProvider;
import org.orekit.propagation.relative.maneuver.ClohessyWiltshireManeuver;
import org.orekit.propagation.relative.maneuver.RelativeManeuver;
import org.orekit.propagation.relative.maneuver.YamanakaAnkersenManeuver;
import org.orekit.propagation.relative.yamanakaankersen.YamanakaAnkersenProvider;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.List;

class RelativeManeuverComputerTest {

	/**
	 * Offset (s) between the target orbit date and the chaser's initial state, which is the date of the first waypoint.
	 * A detector set exactly at the start date of a propagation is not triggered, so the first maneuver would be
	 * missed.
	 */
	private static final double INITIAL_STATE_OFFSET = 1e-15;

	@BeforeEach
	void setUp() {
		Utils.setDataRoot("regular-data");
	}

	/**
	 * Converts a chaser PVT expressed in QSW (the waypoints' convention) into the genuine LVLH_CCSDS frame required by
	 * {@link YamanakaAnkersenProvider}.
	 */
	private static TimeStampedPVCoordinates toLvlhCcsds(final TimeStampedPVCoordinates pvQsw,
	                                                    final Orbit targetOrbit) {
		final Transform qswToLvlhCcsds =
						LOF.transformFromLOFInToLOFOut(LOFType.QSW, LOFType.LVLH_CCSDS, pvQsw.getDate(),
						                               targetOrbit.getPVCoordinates());
		return qswToLvlhCcsds.transformPVCoordinates(pvQsw);
	}

	/**
	 * Keplerian propagation of a linear transfer using Clohessy-Wiltshire maneuvers. Test if the chaser position at the
	 * end of the propagation is the same as the final position on the linear path.
	 */
	@Test
	void testLinearTransferPropagationCW() {
		final double n = 0.0011569;
		final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		final AbsoluteDate finalDate = epoch.shiftedBy(2000.);

		final KeplerianOrbit targetOrbit =
						new KeplerianOrbit(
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
		final TimeStampedPVCoordinates pvtChaserFinal =
						new TimeStampedPVCoordinates(finalDate, new Vector3D(200, 0, 0), Vector3D.ZERO);

		final ClohessyWiltshireProvider cwProvider = new ClohessyWiltshireProvider(targetOrbit, pvtChaserInitial);

		final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
		propagator.addAdditionalDataProvider(cwProvider);
		List<RelativeManeuver> maneuvers = RelativeManeuverComputer.
						forcedManeuvers(pvtChaserInitial.getVelocity(),
						                LOFType.QSW, targetOrbit,
						                new CWTheory(cwProvider),
						                new LinearMotion(pvtChaserInitial,
						                                 6,
						                                 pvtChaserFinal,
						                                 LOFType.QSW));
		maneuvers.forEach(propagator::addEventDetector);

		final SpacecraftState finalState = propagator.propagate(finalDate.shiftedBy(1e-12));
		final double[] finalChaser = cwProvider.getAdditionalData(finalState);
		Assertions.assertEquals(pvtChaserFinal.getPosition().getX(), finalChaser[0], 1e-11);
		Assertions.assertEquals(pvtChaserFinal.getPosition().getY(), finalChaser[1], 7.71e-12);
		Assertions.assertEquals(pvtChaserFinal.getPosition().getZ(), finalChaser[2], 0);
	}

	/**
	 * Keplerian propagation of a linear transfer using Yamanaka-Ankersen maneuvers. Test if the chaser position at the
	 * end of the propagation is the same as the final position on the linear path.
	 */
	@Test
	void testLinearTransferPropagationYA() {
		final double n = 0.0011569;
		final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		final AbsoluteDate finalDate = epoch.shiftedBy(2000.);

		final KeplerianOrbit targetOrbit =
						new KeplerianOrbit(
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
		final TimeStampedPVCoordinates pvtChaserFinal =
						new TimeStampedPVCoordinates(finalDate, new Vector3D(200, 0, 0), Vector3D.ZERO);

		// YamanakaAnkersenProvider natively works in LVLH_CCSDS, while waypoints are expressed in QSW.
		final YamanakaAnkersenProvider yaProvider =
						new YamanakaAnkersenProvider(targetOrbit, toLvlhCcsds(pvtChaserInitial, targetOrbit));

		final YATheory theory = new YATheory(yaProvider);
		final LinearMotion linearMotion = new LinearMotion(pvtChaserInitial, 6, pvtChaserFinal, LOFType.QSW);

		final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
		propagator.addAdditionalDataProvider(yaProvider);
		for (final RelativeManeuver maneuver : RelativeManeuverComputer.forcedManeuvers(pvtChaserInitial.getVelocity(),
		                                                                                LOFType.QSW, targetOrbit,
		                                                                                theory, linearMotion)) {
			propagator.addEventDetector(maneuver);
		}

		final SpacecraftState finalState = propagator.propagate(finalDate.shiftedBy(1e-12));
		final double[] finalChaser = yaProvider.getAdditionalData(finalState);
		final Vector3D expectedFinal = linearMotion.waypoints(theory.getLOF(), targetOrbit).getLast().getPosition();
		Assertions.assertEquals(expectedFinal.getX(), finalChaser[0], 1e-8);
		Assertions.assertEquals(expectedFinal.getY(), finalChaser[1], 1e-9);
		Assertions.assertEquals(expectedFinal.getZ(), finalChaser[2], 1e-9);
	}

	/**
	 * Keplerian propagation of a forced circular transfer using Clohessy-Wiltshire maneuvers. Test if the chaser
	 * position at the end of the propagation (3 relative orbit periods) is the same as the first waypoint on the
	 * circle.
	 */
	@Test
	void testForcedCircularPropagationCW() {
		final double n = 0.0011569;
		final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;

		final KeplerianOrbit targetOrbit =
						new KeplerianOrbit(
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
		final CircularMotion circularMotion =
						new CircularMotion(pvtChaserInitial.getDate(), Vector3D.ZERO, 100., 0., 0., 1000., 10, 3, 0.,
						                   false);
		final List<TimeStampedPVCoordinates> waypoints = circularMotion.waypoints();

		final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
		propagator.addAdditionalDataProvider(cwProvider);
		for (final RelativeManeuver maneuver : RelativeManeuverComputer.forcedManeuvers(pvtChaserInitial.getVelocity(),
		                                                                                LOFType.QSW, targetOrbit,
		                                                                                new CWTheory(cwProvider),
		                                                                                circularMotion)) {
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
	 * Keplerian propagation of a forced circular transfer using Yamanaka-Ankersen maneuvers. Test if the chaser
	 * position at the end of the propagation (3 relative orbit periods) is the same as the first waypoint on the
	 * circle.
	 */
	@Test
	void testForcedCircularPropagationYA() {
		final double n = 0.0011569;
		final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;

		final KeplerianOrbit targetOrbit =
						new KeplerianOrbit(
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

		final TimeStampedPVCoordinates pvtChaserInitial =
						new TimeStampedPVCoordinates(
										epoch.shiftedBy(INITIAL_STATE_OFFSET),
										new Vector3D(0, -100, 0),
										new Vector3D(-0.02e3, 0.02e3, -0.005e3));

		final TimeStampedPVCoordinates pvtChaserInitialLvlh = toLvlhCcsds(pvtChaserInitial, targetOrbit);
		final YamanakaAnkersenProvider yaProvider = new YamanakaAnkersenProvider(targetOrbit, pvtChaserInitialLvlh);
		final YATheory theory = new YATheory(yaProvider);
		final CircularMotion circularMotion =
						new CircularMotion(pvtChaserInitial.getDate(), Vector3D.ZERO, 100., 0., 0., 1000., 10, 3, 0.,
						                   false);
		final List<TimeStampedPVCoordinates> waypoints = circularMotion.waypoints(theory.getLOF(), targetOrbit);

		final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
		propagator.addAdditionalDataProvider(yaProvider);
		for (final RelativeManeuver maneuver : RelativeManeuverComputer.forcedManeuvers(
						pvtChaserInitialLvlh.getVelocity(), theory.getLOF(), targetOrbit, theory, circularMotion)) {
			propagator.addEventDetector(maneuver);
		}

		final SpacecraftState finalState = propagator.propagate(epoch.shiftedBy(3000 + 1e-12));
		final double[] finalChaser = yaProvider.getAdditionalData(finalState);
		final Vector3D expectedFirst = waypoints.getFirst().getPosition();
		Assertions.assertEquals(expectedFirst.getX(), finalChaser[0], 1e-7);
		Assertions.assertEquals(expectedFirst.getY(), finalChaser[1], 1e-8);
		Assertions.assertEquals(expectedFirst.getZ(), finalChaser[2], 1.34e-8);
	}

	/**
	 * Chaining of forced motions under Yamanaka-Ankersen dynamics, everything being expressed in the theory's local
	 * orbital frame: a linear approach (defined directly in that frame) to the first waypoint of a circular motion
	 * (natively in QSW), concatenated in a {@link CustomMotion}. Test if the chaser position at the end of the
	 * propagation is the last waypoint.
	 */
	@Test
	void testChainedMotionsPropagationYA() {
		final double n = 0.0011569;
		final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		final KeplerianOrbit targetOrbit =
						new KeplerianOrbit(rTarget, 0.1, 0.0, 0.0, 0.0, 0.0, PositionAngleType.MEAN,
						                   FramesFactory.getGCRF(), epoch,
						                   Constants.EIGEN5C_EARTH_MU);

		final TimeStampedPVCoordinates start =
						new TimeStampedPVCoordinates(epoch.shiftedBy(INITIAL_STATE_OFFSET), new Vector3D(-1000, 0, 0),
						                             Vector3D.ZERO);
		final YamanakaAnkersenProvider yaProvider = new YamanakaAnkersenProvider(targetOrbit, start);
		final YATheory theory = new YATheory(yaProvider);
		final LOF lof = theory.getLOF();

		final CircularMotion loop =
						new CircularMotion(epoch.shiftedBy(1000.), Vector3D.ZERO, 100., 0., 0., 1000., 10, 1, 0.,
						                   false);
		final List<TimeStampedPVCoordinates> loopWaypoints = loop.waypoints(lof, targetOrbit);
		final LinearMotion approach = new LinearMotion(start, 5, loopWaypoints.getFirst(), lof);

		final List<TimeStampedPVCoordinates> all = new ArrayList<>(approach.waypoints(lof, targetOrbit));
		all.addAll(loopWaypoints.subList(1, loopWaypoints.size()));

		final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
		propagator.addAdditionalDataProvider(yaProvider);
		for (final RelativeManeuver maneuver : RelativeManeuverComputer.forcedManeuvers(start.getVelocity(), lof,
		                                                                                targetOrbit, theory,
		                                                                                new CustomMotion(all, lof))) {
			propagator.addEventDetector(maneuver);
		}

		final SpacecraftState finalState = propagator.propagate(all.getLast().getDate().shiftedBy(1e-12));
		final double[] finalChaser = yaProvider.getAdditionalData(finalState);
		final Vector3D expectedLast = all.getLast().getPosition();
		Assertions.assertEquals(expectedLast.getX(), finalChaser[0], 1e-9);
		Assertions.assertEquals(expectedLast.getY(), finalChaser[1], 1e-12);
		Assertions.assertEquals(expectedLast.getZ(), finalChaser[2], 1e-9);
	}

	/**
	 * Keplerian propagation of a natural circumnavigation transfer using Clohessy-Wiltshire maneuvers. Test if the
	 * chaser position at the end of the propagation (one target orbit period) is the same as the injection point.
	 */
	@Test
	void testNaturalCircumnavigationCW() {
		final double n = 0.0011569;
		final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;

		final KeplerianOrbit targetOrbit =
						new KeplerianOrbit(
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

		final TimeStampedPVCoordinates pvtChaserInitial =
						new TimeStampedPVCoordinates(
										epoch.shiftedBy(INITIAL_STATE_OFFSET),
										new Vector3D(0, -1e3, 0),
										new Vector3D(-0.02e3, 0.02e3, -0.005e3));

		final ClohessyWiltshireProvider cwProvider = new ClohessyWiltshireProvider(targetOrbit, pvtChaserInitial);

		final AbsoluteDate injectionDate = epoch.shiftedBy(1000.);
		final double relativeSemiMajorAxis = 100;
		final TimeStampedPVCoordinates injectionPVT =
						new CWNaturalCircumnavigation(targetOrbit, injectionDate, relativeSemiMajorAxis, 0.3)
										.getChaserRelativePVCoordinates(LOFType.QSW);

		final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
		propagator.addAdditionalDataProvider(cwProvider);
		for (final RelativeManeuver maneuver : RelativeManeuverComputer.forcedManeuvers(pvtChaserInitial.getVelocity(),
		                                                                                LOFType.QSW, targetOrbit,
		                                                                                new CWTheory(cwProvider),
		                                                                                new LinearMotion(
																										pvtChaserInitial,
						                                                                                10,
						                                                                                injectionPVT,
						                                                                                LOFType.QSW))) {
			propagator.addEventDetector(maneuver);
		}

		final SpacecraftState targetAtInjection = propagator.propagate(injectionDate);
		final double[] chaserBeforeInjection = cwProvider.getAdditionalData(targetAtInjection);
		final Vector3D velocityBeforeInjection =
						new Vector3D(chaserBeforeInjection[3], chaserBeforeInjection[4], chaserBeforeInjection[5]);

		final Vector3D deltaV = injectionPVT.getVelocity().subtract(velocityBeforeInjection);
		final RelativeManeuver injectionManeuver =
						new ClohessyWiltshireManeuver(new DateDetector(injectionDate), deltaV, cwProvider);

		cwProvider.setInitialChaserPVTLof(pvtChaserInitial);
		propagator.resetInitialState(new SpacecraftState(targetOrbit));
		propagator.addEventDetector(injectionManeuver);

		final SpacecraftState finalTarget = propagator.propagate(injectionDate.shiftedBy(2 * FastMath.PI / n));
		final double[] chaserFinal = cwProvider.getAdditionalData(finalTarget);

		Assertions.assertEquals(0, chaserFinal[0], 2e-10);
		Assertions.assertEquals(-relativeSemiMajorAxis, chaserFinal[1], 1e-8);
		Assertions.assertEquals(0, chaserFinal[2], 1.06e-12);
	}

	/**
	 * Keplerian propagation of a natural circumnavigation transfer using Yamanaka-Ankersen maneuvers. Test if the
	 * chaser position at the end of the propagation (one target orbit period) is the same as the injection point.
	 */
	@Test
	void testNaturalCircumnavigationYA() {
		final double n = 0.0011569;
		final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;

		final KeplerianOrbit targetOrbit =
						new KeplerianOrbit(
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

		final TimeStampedPVCoordinates pvtChaserInitial =
						new TimeStampedPVCoordinates(
										epoch.shiftedBy(INITIAL_STATE_OFFSET),
										new Vector3D(0, -1e3, 0),
										new Vector3D(-0.02e3, 0.02e3, -0.005e3));

		final YamanakaAnkersenProvider yaProvider =
						new YamanakaAnkersenProvider(targetOrbit, toLvlhCcsds(pvtChaserInitial, targetOrbit));

		final AbsoluteDate injectionDate = epoch.shiftedBy(1000.);
		final double relativeSemiMajorAxis = 100;
		final TimeStampedPVCoordinates injectionPVT =
						new CWNaturalCircumnavigation(targetOrbit, injectionDate, relativeSemiMajorAxis, 0.3)
										.getChaserRelativePVCoordinates(LOFType.QSW);
		final TimeStampedPVCoordinates injectionPVTLvlhCcsds = toLvlhCcsds(injectionPVT, targetOrbit);

		final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
		propagator.addAdditionalDataProvider(yaProvider);
		for (final RelativeManeuver maneuver : RelativeManeuverComputer.forcedManeuvers(pvtChaserInitial.getVelocity(),
		                                                                                LOFType.QSW, targetOrbit,
		                                                                                new YATheory(yaProvider),
		                                                                                new LinearMotion(
																										pvtChaserInitial,
						                                                                                10,
						                                                                                injectionPVT,
						                                                                                LOFType.QSW))) {
			propagator.addEventDetector(maneuver);
		}

		final SpacecraftState targetAtInjection = propagator.propagate(injectionDate);
		final double[] chaserBeforeInjection = yaProvider.getAdditionalData(targetAtInjection);
		final Vector3D velocityBeforeInjection =
						new Vector3D(chaserBeforeInjection[3], chaserBeforeInjection[4], chaserBeforeInjection[5]);

		final Vector3D deltaV = injectionPVTLvlhCcsds.getVelocity().subtract(velocityBeforeInjection);
		final RelativeManeuver injectionManeuver =
						new YamanakaAnkersenManeuver(new DateDetector(injectionDate), deltaV, yaProvider);

		yaProvider.setInitialChaserPVTLof(toLvlhCcsds(pvtChaserInitial, targetOrbit));
		yaProvider.setTargetOrbit(targetOrbit);
		propagator.resetInitialState(new SpacecraftState(targetOrbit));
		propagator.addEventDetector(injectionManeuver);

		final SpacecraftState finalTarget = propagator.propagate(injectionDate.shiftedBy(2 * FastMath.PI / n));
		final double[] chaserFinal = yaProvider.getAdditionalData(finalTarget);

		// Expected point is the injection point (QSW: (0, -relativeSemiMajorAxis, 0)), converted to LVLH_CCSDS.
		final TimeStampedPVCoordinates expectedFinalQsw =
						new TimeStampedPVCoordinates(
										finalTarget.getDate(),
										new Vector3D(0, -relativeSemiMajorAxis, 0),
										Vector3D.ZERO);
		final Vector3D expectedFinal = toLvlhCcsds(expectedFinalQsw, targetOrbit).getPosition();
		Assertions.assertEquals(expectedFinal.getX(), chaserFinal[0], 1e-7);
		Assertions.assertEquals(expectedFinal.getY(), chaserFinal[1], 1e-9);
		Assertions.assertEquals(expectedFinal.getZ(), chaserFinal[2], 1e-9);
	}

	/**
	 * Keplerian propagation of a teardrop relative orbit using Clohessy-Wiltshire maneuvers. The chaser starts
	 * at the tip of the teardrop (maneuver point). Test if, on each teardrop, the chaser reaches the turn-around point
	 * at half the teardrop period and comes back to the tip at the end of the period.
	 */
	@Test
	void testTearDropPropagationCW() {
		final double n = 0.0011569;
		final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		final KeplerianOrbit targetOrbit =
						new KeplerianOrbit(rTarget, 0.0, 0.0, 0.0, 0.0, 0.0, PositionAngleType.MEAN,
						                   FramesFactory.getGCRF(), epoch,
						                   Constants.EIGEN5C_EARTH_MU);

		final double turnAroundDistance = 50;
		final double maneuverDistance = 100;
		final int numberOfTearDrops = 5;
		final AbsoluteDate injectionDate = epoch.shiftedBy(INITIAL_STATE_OFFSET);
		final TearDropMotion tearDrop =
						new TearDropMotion(targetOrbit.getKeplerianMeanMotion(), turnAroundDistance, maneuverDistance,
						                   numberOfTearDrops, injectionDate);
		final double period = tearDrop.computeRelativeOrbitalPeriod();

		final ClohessyWiltshireProvider cwProvider =
						new ClohessyWiltshireProvider(targetOrbit,
						                              new TimeStampedPVCoordinates(injectionDate,
						                                                           new Vector3D(maneuverDistance, 0, 0),
						                                                           Vector3D.ZERO));
		final CWTheory cwTheory = new CWTheory(cwProvider);

		final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
		propagator.addAdditionalDataProvider(cwProvider);
		for (final RelativeManeuver maneuver : RelativeManeuverComputer.forcedManeuvers(Vector3D.ZERO,
		                                                                                cwTheory.getLOF(), targetOrbit,
		                                                                                cwTheory, tearDrop)) {
			propagator.addEventDetector(maneuver);
		}

		for (int i = 0; i < numberOfTearDrops; i++) {
			final double[] turnAround =
							cwProvider.getAdditionalData(
											propagator.propagate(injectionDate.shiftedBy((i + 0.5) * period)));
			Assertions.assertEquals(turnAroundDistance, turnAround[0], 1e-9);
			Assertions.assertEquals(0, turnAround[1], 1e-9);
			Assertions.assertEquals(0, turnAround[2], 0);

			final double[] tip =
							cwProvider.getAdditionalData(
											propagator.propagate(injectionDate.shiftedBy((i + 1) * period)));
			Assertions.assertEquals(maneuverDistance, tip[0], 1e-9);
			Assertions.assertEquals(0, tip[1], 1e-9);
			Assertions.assertEquals(0, tip[2], 0);
		}
	}

	/**
	 * Compare transformation of relative maneuvers to impulse maneuvers. Assess the transform of the deltaV in
	 * {@link RelativeManeuverComputer#convertToImpulseManeuver} gives the same result as the frame transform of the
	 * deltaV vector itself.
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

		final KeplerianOrbit targetOrbit =
						new KeplerianOrbit(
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

		final List<ImpulseManeuver> impulseManeuvers =
						RelativeManeuverComputer.convertToImpulseManeuver(relativeManeuvers,
																		  targetOrbit.getFrame(),
																		  targetOrbit, 300);

		final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
		for (int i = 0; i < impulseManeuvers.size(); i++) {
			Assertions.assertEquals(maneuverDates.get(i).toDouble(),
			                        ((DateDetector) impulseManeuvers.get(i).getTrigger()).getDate().toDouble(), 0);
			// ΔV of the relative maneuver, rotated to the inertial frame with the target state at the maneuver date
			final SpacecraftState targetAtManeuver = propagator.propagate(maneuverDates.get(i));
			final Transform lofToInertial =
							LOFType.QSW.transformFromInertial(maneuverDates.get(i), targetAtManeuver.getPVCoordinates())
							           .getInverse();
			final Vector3D expected = lofToInertial.transformVector(relativeManeuvers.get(i).getDeltaV());
			final Vector3D impulse = impulseManeuvers.get(i).getImpulseProvider().getImpulse(targetAtManeuver, true);
			TestUtils.validateVector3D(expected, impulse, 1e-12);
			final Rotation rotation = impulseManeuvers.get(i).getAttitudeOverride()
			                                          .getAttitudeRotation(targetAtManeuver.getOrbit(),
			                                                               maneuverDates.get(i),
			                                                               targetOrbit.getFrame());
			TestUtils.validateVector3D(expected, rotation.applyInverseTo(impulse), 1e-9);
		}
	}

	/** A trigger without a date cannot be converted, the ΔV being frozen at the trigger's date. */
	@Test
	void testNonDateTriggerIsRejected() {
		final KeplerianOrbit target =
						new KeplerianOrbit(7000e3, 0.001, 0.5, 0.0, 0.0, 0.0, PositionAngleType.MEAN,
										   FramesFactory.getGCRF(), AbsoluteDate.J2000_EPOCH,
										   Constants.EIGEN5C_EARTH_MU);
		final OrekitException thrown = Assertions.assertThrows(OrekitException.class,
						() -> convert(target, new ApsideDetector(target)));
		Assertions.assertEquals(OrekitMessages.NON_DATE_RELATIVE_MANEUVER_TRIGGER, thrown.getSpecifier());
	}

	/** A trigger carrying several dates leaves the date of the maneuver undefined. */
	@Test
	void testMultipleDatesTriggerIsRejected() {
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		final KeplerianOrbit target =
						new KeplerianOrbit(7000e3, 0.001, 0.5, 0.0, 0.0, 0.0, PositionAngleType.MEAN,
										   FramesFactory.getGCRF(), epoch, Constants.EIGEN5C_EARTH_MU);
		final OrekitException thrown = Assertions.assertThrows(OrekitException.class,
						() -> convert(target, new DateDetector(epoch, epoch.shiftedBy(1000.))));
		Assertions.assertEquals(OrekitMessages.MULTI_DATE_RELATIVE_MANEUVER_TRIGGER, thrown.getSpecifier());
	}

	/** Convert a single Clohessy-Wiltshire maneuver triggered by the given detector.
	 * @param target  target orbit
	 * @param trigger trigger of the maneuver
	 */
	private static void convert(final KeplerianOrbit target, final EventDetector trigger) {
		RelativeManeuverComputer.convertToImpulseManeuver(
						List.of(new ClohessyWiltshireManeuver(trigger,Vector3D.PLUS_I,
																 new ClohessyWiltshireProvider(target))),
						target.getFrame(), target, 300);
	}
}
