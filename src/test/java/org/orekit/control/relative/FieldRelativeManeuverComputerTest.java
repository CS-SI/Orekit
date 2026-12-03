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

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.Utils;
import org.orekit.control.relative.forced.FieldCircularMotion;
import org.orekit.control.relative.forced.FieldCustomMotion;
import org.orekit.control.relative.forced.FieldLinearMotion;
import org.orekit.control.relative.theories.FieldCWTheory;
import org.orekit.control.relative.theories.FieldYATheory;
import org.orekit.forces.maneuvers.FieldImpulseManeuver;
import org.orekit.frames.FieldTransform;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOF;
import org.orekit.frames.LOFType;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.FieldOrbit;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.FieldSpacecraftState;
import org.orekit.propagation.analytical.FieldKeplerianPropagator;
import org.orekit.propagation.events.FieldApsideDetector;
import org.orekit.propagation.events.FieldDateDetector;
import org.orekit.propagation.events.FieldEventDetector;
import org.orekit.propagation.relative.clohessywiltshire.FieldClohessyWiltshireProvider;
import org.orekit.propagation.relative.maneuver.FieldClohessyWiltshireManeuver;
import org.orekit.propagation.relative.maneuver.FieldRelativeManeuver;
import org.orekit.propagation.relative.yamanakaankersen.FieldYamanakaAnkersenProvider;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.List;

class FieldRelativeManeuverComputerTest {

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
	 * {@link FieldYamanakaAnkersenProvider}.
	 */
	private static <T extends CalculusFieldElement<T>> TimeStampedFieldPVCoordinates<T>
	toLvlhCcsds(final TimeStampedFieldPVCoordinates<T> pvQsw,
	            final FieldOrbit<T> targetOrbit) {
		final FieldKeplerianPropagator<T> targetPropagator = new FieldKeplerianPropagator<>(targetOrbit);
		final FieldPVCoordinates<T> targetPV = targetPropagator.propagate(pvQsw.getDate()).getPVCoordinates();
		final FieldTransform<T> qswToLvlhCcsds =
						LOF.transformFromLOFInToLOFOut(LOFType.QSW, LOFType.LVLH_CCSDS, pvQsw.getDate(),
						                               targetPV);
		return qswToLvlhCcsds.transformPVCoordinates(pvQsw);
	}

	/**
	 * Keplerian propagation of a linear transfer using Clohessy-Wiltshire maneuvers. Test if the chaser position at the
	 * end of the propagation is the same as the final position on the linear path.
	 */
	@Test
	void testLinearTransferPropagationCW() {
		final Binary64Field field = Binary64Field.getInstance();
		final Binary64 n = new Binary64(0.0011569);
		final Binary64 mu = new Binary64(Constants.EIGEN5C_EARTH_MU);
		final Binary64 rTarget = mu.divide(n.multiply(n)).pow(1. / 3.);
		final FieldAbsoluteDate<Binary64> epoch = new FieldAbsoluteDate<>(field, AbsoluteDate.J2000_EPOCH);
		final FieldAbsoluteDate<Binary64> finalDate = epoch.shiftedBy(2000.);

		final FieldKeplerianOrbit<Binary64> targetOrbit =
						new FieldKeplerianOrbit<>(
										rTarget,
										field.getZero(),
										field.getZero(),
										field.getZero(),
										field.getZero(),
										field.getZero(),
										PositionAngleType.MEAN,
										FramesFactory.getGCRF(),
										epoch,
										mu);

		final TimeStampedFieldPVCoordinates<Binary64> pvtChaserInitial =
						new TimeStampedFieldPVCoordinates<>(
										epoch.shiftedBy(INITIAL_STATE_OFFSET),
										new FieldPVCoordinates<>(
														new FieldVector3D<>(field, new Vector3D(0, -1.0e3, 0)),
														new FieldVector3D<>(field,
														                    new Vector3D(-0.02e3, 0.02e3, -0.005e3))));
		final TimeStampedFieldPVCoordinates<Binary64> pvtChaserFinal =
						new TimeStampedFieldPVCoordinates<>(
										finalDate,
										new FieldPVCoordinates<>(
														new FieldVector3D<>(field, new Vector3D(200, 0, 0)),
														FieldVector3D.getZero(field)));

		final FieldClohessyWiltshireProvider<Binary64> cwProvider =
						new FieldClohessyWiltshireProvider<>(targetOrbit, pvtChaserInitial);

		final FieldKeplerianPropagator<Binary64> propagator = new FieldKeplerianPropagator<>(targetOrbit);
		propagator.addAdditionalDataProvider(cwProvider);
		for (final FieldRelativeManeuver<Binary64> maneuver : FieldRelativeManeuverComputer.forcedManeuvers(
						pvtChaserInitial.getVelocity(), LOFType.QSW, targetOrbit, new FieldCWTheory<>(cwProvider),
						new FieldLinearMotion<>(pvtChaserInitial, 6, pvtChaserFinal, LOFType.QSW))) {
			propagator.addEventDetector(maneuver);
		}

		final FieldSpacecraftState<Binary64> finalState = propagator.propagate(finalDate.shiftedBy(1e-12));
		final Binary64[] finalChaser = cwProvider.getAdditionalData(finalState);
		Assertions.assertEquals(pvtChaserFinal.getPosition().getX().getReal(), finalChaser[0].getReal(), 1e-11);
		Assertions.assertEquals(pvtChaserFinal.getPosition().getY().getReal(), finalChaser[1].getReal(), 7.76e-12);
		Assertions.assertEquals(pvtChaserFinal.getPosition().getZ().getReal(), finalChaser[2].getReal(), 0);
	}

	/**
	 * Keplerian propagation of a linear transfer using Yamanaka-Ankersen maneuvers. Test if the chaser position at the
	 * end of the propagation is the same as the final position on the linear path.
	 */
	@Test
	void testLinearTransferPropagationYA() {
		final Binary64Field field = Binary64Field.getInstance();
		final Binary64 n = new Binary64(0.0011569);
		final Binary64 mu = new Binary64(Constants.EIGEN5C_EARTH_MU);
		final Binary64 rTarget = mu.divide(n.multiply(n)).pow(1. / 3.);
		final FieldAbsoluteDate<Binary64> epoch = new FieldAbsoluteDate<>(field, AbsoluteDate.J2000_EPOCH);
		final FieldAbsoluteDate<Binary64> finalDate = epoch.shiftedBy(2000.);

		final FieldKeplerianOrbit<Binary64> targetOrbit =
						new FieldKeplerianOrbit<>(
										rTarget,
										new Binary64(0.1),
										field.getZero(),
										field.getZero(),
										field.getZero(),
										field.getZero(),
										PositionAngleType.MEAN,
										FramesFactory.getGCRF(),
										epoch,
										mu);

		final TimeStampedFieldPVCoordinates<Binary64> pvtChaserInitial =
						new TimeStampedFieldPVCoordinates<>(
										epoch.shiftedBy(INITIAL_STATE_OFFSET),
										new FieldPVCoordinates<>(
														new FieldVector3D<>(field, new Vector3D(0, -1.0e3, 0)),
														new FieldVector3D<>(field,
														                    new Vector3D(-0.02e3, 0.02e3, -0.005e3))));
		final TimeStampedFieldPVCoordinates<Binary64> pvtChaserFinal =
						new TimeStampedFieldPVCoordinates<>(
										finalDate,
										new FieldPVCoordinates<>(
														new FieldVector3D<>(field, new Vector3D(200, 0, 0)),
														FieldVector3D.getZero(field)));

		final TimeStampedFieldPVCoordinates<Binary64> pvtChaserInitialLvlh = toLvlhCcsds(pvtChaserInitial, targetOrbit);

		final FieldYamanakaAnkersenProvider<Binary64> yaProvider =
						new FieldYamanakaAnkersenProvider<>(targetOrbit, pvtChaserInitialLvlh);

		final FieldYATheory<Binary64> theory = new FieldYATheory<>(yaProvider);
		final FieldLinearMotion<Binary64> linearMotion =
						new FieldLinearMotion<>(pvtChaserInitial, 6, pvtChaserFinal, LOFType.QSW);

		final FieldKeplerianPropagator<Binary64> propagator = new FieldKeplerianPropagator<>(targetOrbit);
		propagator.addAdditionalDataProvider(yaProvider);
		for (final FieldRelativeManeuver<Binary64> maneuver : FieldRelativeManeuverComputer.forcedManeuvers(
						pvtChaserInitial.getVelocity(), LOFType.QSW, targetOrbit, theory, linearMotion)) {
			propagator.addEventDetector(maneuver);
		}

		final FieldSpacecraftState<Binary64> finalState = propagator.propagate(finalDate.shiftedBy(1e-12));
		final Binary64[] finalChaser = yaProvider.getAdditionalData(finalState);
		final FieldVector3D<Binary64> expectedFinal =
						linearMotion.waypoints(theory.getLOF(), targetOrbit).getLast().getPosition();
		Assertions.assertEquals(expectedFinal.getX().getReal(), finalChaser[0].getReal(), 2e-11);
		Assertions.assertEquals(expectedFinal.getY().getReal(), finalChaser[1].getReal(), 8.53e-14);
		Assertions.assertEquals(expectedFinal.getZ().getReal(), finalChaser[2].getReal(), 2e-11);
	}

	/**
	 * Chaining of forced motions under Yamanaka-Ankersen dynamics, everything being expressed in the theory's local
	 * orbital frame: a linear approach (defined directly in that frame) to the first waypoint of a circular motion
	 * (natively in QSW), concatenated in a {@link FieldCustomMotion}. Test if the chaser position at the end of the
	 * propagation is the last waypoint.
	 */
	@Test
	void testChainedMotionsPropagationYA() {
		final Binary64Field field = Binary64Field.getInstance();
		final Binary64 n = new Binary64(0.0011569);
		final Binary64 mu = new Binary64(Constants.EIGEN5C_EARTH_MU);
		final Binary64 rTarget = mu.divide(n.multiply(n)).pow(1. / 3.);
		final FieldAbsoluteDate<Binary64> epoch = new FieldAbsoluteDate<>(field, AbsoluteDate.J2000_EPOCH);
		final FieldKeplerianOrbit<Binary64> targetOrbit =
						new FieldKeplerianOrbit<>(rTarget, new Binary64(0.1), field.getZero(), field.getZero(),
						                          field.getZero(),
						                          field.getZero(), PositionAngleType.MEAN, FramesFactory.getGCRF(),
						                          epoch, mu);

		final TimeStampedFieldPVCoordinates<Binary64> start =
						new TimeStampedFieldPVCoordinates<>(epoch.shiftedBy(INITIAL_STATE_OFFSET),
						                                    new FieldPVCoordinates<>(new FieldVector3D<>(field,
						                                                                                 new Vector3D(-1000,
						                                                                                              0,
						                                                                                              0)),
						                                                             FieldVector3D.getZero(field)));
		final FieldYamanakaAnkersenProvider<Binary64> yaProvider =
						new FieldYamanakaAnkersenProvider<>(targetOrbit, start);
		final FieldYATheory<Binary64> theory = new FieldYATheory<>(yaProvider);
		final LOF lof = theory.getLOF();

		final FieldCircularMotion<Binary64> loop =
						new FieldCircularMotion<>(epoch.shiftedBy(1000.), FieldVector3D.getZero(field),
						                          new Binary64(100.),
						                          field.getZero(), field.getZero(), new Binary64(1000.), 10, 1,
						                          field.getZero(), false);
		final List<TimeStampedFieldPVCoordinates<Binary64>> loopWaypoints = loop.waypoints(lof, targetOrbit);
		final FieldLinearMotion<Binary64> approach = new FieldLinearMotion<>(start, 5, loopWaypoints.getFirst(), lof);

		final List<TimeStampedFieldPVCoordinates<Binary64>> all = new ArrayList<>(approach.waypoints(lof, targetOrbit));
		all.addAll(loopWaypoints.subList(1, loopWaypoints.size()));

		final FieldKeplerianPropagator<Binary64> propagator = new FieldKeplerianPropagator<>(targetOrbit);
		propagator.addAdditionalDataProvider(yaProvider);
		for (final FieldRelativeManeuver<Binary64> maneuver : FieldRelativeManeuverComputer.forcedManeuvers(
						start.getVelocity(), lof, targetOrbit, theory, new FieldCustomMotion<>(all, lof))) {
			propagator.addEventDetector(maneuver);
		}

		final FieldSpacecraftState<Binary64> finalState =
						propagator.propagate(all.getLast().getDate().shiftedBy(1e-12));
		final Binary64[] finalChaser = yaProvider.getAdditionalData(finalState);
		final FieldVector3D<Binary64> expectedLast = all.getLast().getPosition();
		Assertions.assertEquals(LOFType.QSW, loop.getLOF());
		Assertions.assertEquals(expectedLast.getX().getReal(), finalChaser[0].getReal(), 1e-9);
		Assertions.assertEquals(expectedLast.getY().getReal(), finalChaser[1].getReal(), 1e-12);
		Assertions.assertEquals(expectedLast.getZ().getReal(), finalChaser[2].getReal(), 1e-9);
	}

	/**
	 * Assess that the ΔV of the impulse maneuvers are those of the relative maneuvers, rotated to inertial at the event
	 * by the LOF attitude override.
	 */
	@Test
	void testConvertToImpulseManeuver() {
		final Binary64Field field = Binary64Field.getInstance();
		final FieldAbsoluteDate<Binary64> date =
						new FieldAbsoluteDate<>(field, AbsoluteDate.J2000_EPOCH).shiftedBy(1000);
		final FieldKeplerianOrbit<Binary64> targetOrbit =
						new FieldKeplerianOrbit<>(field,
						                          new KeplerianOrbit(7000e3, 0.1, 0.5,
						                                             0.0, 0.0, 0.0,
						                                             PositionAngleType.MEAN,
						                                             FramesFactory.getGCRF(),
						                                             AbsoluteDate.J2000_EPOCH,
						                                             Constants.EIGEN5C_EARTH_MU));
		final FieldVector3D<Binary64> deltaV = new FieldVector3D<>(field, new Vector3D(10, 13, 18));
		final List<FieldRelativeManeuver<Binary64>> relativeManeuvers = new ArrayList<>();
		relativeManeuvers.add(new FieldClohessyWiltshireManeuver<>(new FieldDateDetector<>(date), deltaV,
		                                                           new FieldClohessyWiltshireProvider<>(targetOrbit)));

		final FieldImpulseManeuver<Binary64> impulse = FieldRelativeManeuverComputer
						.convertToImpulseManeuver(relativeManeuvers, targetOrbit.getFrame(), targetOrbit,
						                          new Binary64(300))
						.getFirst();

		final FieldOrbit<Binary64> targetAtManeuver = targetOrbit.shiftedBy(date.durationFrom(targetOrbit.getDate()));
		final FieldVector3D<Binary64> expected = LOFType.QSW
						.transformFromInertial(date, targetAtManeuver.getPVCoordinates()).getInverse()
						.transformVector(deltaV);
		final FieldVector3D<Binary64> actual =
						impulse.getFieldImpulseProvider().getImpulse(new FieldSpacecraftState<>(targetOrbit), true);
		Assertions.assertEquals(0, actual.subtract(expected).getNorm().getReal(), 1e-12);
		final Rotation rotation = impulse.getAttitudeOverride().getAttitudeRotation(targetAtManeuver.toOrbit(),
		                                                                            date.toAbsoluteDate(),
		                                                                            targetOrbit.getFrame());
		Assertions.assertEquals(0,
		                        expected.toVector3D().subtract(rotation.applyInverseTo(actual.toVector3D())).getNorm(),
		                        1e-9);
	}

	/** A trigger without a date cannot be converted, the ΔV being frozen at the trigger's date. */
	@Test
	void testNonDateTriggerIsRejected() {
		final FieldKeplerianOrbit<Binary64> target =
						new FieldKeplerianOrbit<>(Binary64Field.getInstance(),
												  new KeplerianOrbit(7000e3, 0.001, 0.5, 0.0, 0.0, 0.0,
																	 PositionAngleType.MEAN, FramesFactory.getGCRF(),
																	 AbsoluteDate.J2000_EPOCH,
																	 Constants.EIGEN5C_EARTH_MU));
		final OrekitException thrown = Assertions.assertThrows(OrekitException.class,
						() -> convert(target, new FieldApsideDetector<>(target)));
		Assertions.assertEquals(OrekitMessages.NON_DATE_RELATIVE_MANEUVER_TRIGGER, thrown.getSpecifier());
	}

	/** A trigger carrying several dates leaves the date of the maneuver undefined. */
	@Test
	void testMultipleDatesTriggerIsRejected() {
		final FieldKeplerianOrbit<Binary64> target =
						new FieldKeplerianOrbit<>(Binary64Field.getInstance(),
												  new KeplerianOrbit(7000e3, 0.001, 0.5, 0.0, 0.0, 0.0,
																	 PositionAngleType.MEAN, FramesFactory.getGCRF(),
																	 AbsoluteDate.J2000_EPOCH,
																	 Constants.EIGEN5C_EARTH_MU));
		final FieldAbsoluteDate<Binary64> epoch = target.getDate();
		final OrekitException thrown = Assertions.assertThrows(OrekitException.class,
						() -> convert(target, new FieldDateDetector<>(Binary64Field.getInstance(), epoch,
																	  epoch.shiftedBy(1000.))));
		Assertions.assertEquals(OrekitMessages.MULTI_DATE_RELATIVE_MANEUVER_TRIGGER, thrown.getSpecifier());
	}

	/** Convert a single Clohessy-Wiltshire maneuver triggered by the given detector.
	 * @param target  target orbit
	 * @param trigger trigger of the maneuver
	 */
	private static void convert(final FieldKeplerianOrbit<Binary64> target,
								final FieldEventDetector<Binary64> trigger) {
		FieldRelativeManeuverComputer.convertToImpulseManeuver(
						List.of(new FieldClohessyWiltshireManeuver<>(trigger,
										FieldVector3D.getPlusI(Binary64Field.getInstance()),
										new FieldClohessyWiltshireProvider<>(target))),
						target.getFrame(), target, new Binary64(300));
	}
}
