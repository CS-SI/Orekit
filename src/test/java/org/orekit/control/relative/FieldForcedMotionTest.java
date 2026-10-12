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
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.Utils;
import org.orekit.control.relative.theories.FieldCWTheory;
import org.orekit.control.relative.theories.FieldYATheory;
import org.orekit.control.relative.waypoints.FieldLinearWayPoints;
import org.orekit.frames.FieldTransform;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOF;
import org.orekit.frames.LOFType;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.FieldOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.FieldSpacecraftState;
import org.orekit.propagation.analytical.FieldKeplerianPropagator;
import org.orekit.propagation.relative.clohessywiltshire.FieldClohessyWiltshireProvider;
import org.orekit.propagation.relative.maneuver.FieldRelativeManeuver;
import org.orekit.propagation.relative.yamanakaankersen.FieldYamanakaAnkersenProvider;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

class FieldForcedMotionTest {

	/**
	 * Offset (s) between the target orbit date and the chaser's initial state,
	 * which is the date of the first waypoint.
	 * A detector set exactly at the start date of a propagation is not triggered,
	 * so the first maneuver would be
	 * missed.
	 */
	private static final double INITIAL_STATE_OFFSET = 1e-15;

	/**
	 * Tolerance (m) on the final relative positions of the Yamanaka-Ankersen test.
	 * <p>
	 * It was loosened from values between 1e-14 and 1e-11 after merging develop,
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
	 * {@link FieldYamanakaAnkersenProvider}.
	 */
	private static <T extends CalculusFieldElement<T>> TimeStampedFieldPVCoordinates<T> toLvlhCcsds(
			final TimeStampedFieldPVCoordinates<T> pvQsw, final FieldOrbit<T> targetOrbit) {
		final FieldKeplerianPropagator<T> targetPropagator = new FieldKeplerianPropagator<>(targetOrbit);
		final FieldPVCoordinates<T> targetPV = targetPropagator.propagate(pvQsw.getDate()).getPVCoordinates();
		final FieldTransform<T> qswToLvlhCcsds = LOF.transformFromLOFInToLOFOut(LOFType.QSW, LOFType.LVLH_CCSDS,
				pvQsw.getDate(),
				targetPV);
		return qswToLvlhCcsds.transformPVCoordinates(pvQsw);
	}

	/**
	 * Keplerian propagation of a linear transfer using Clohessy-Wiltshire
	 * maneuvers. Test if the chaser position at the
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

		final FieldKeplerianOrbit<Binary64> targetOrbit = new FieldKeplerianOrbit<>(rTarget, field.getZero(),
				field.getZero(), field.getZero(), field.getZero(),
				field.getZero(), PositionAngleType.MEAN, FramesFactory.getGCRF(), epoch, mu);

		final TimeStampedFieldPVCoordinates<Binary64> pvtChaserInitial = new TimeStampedFieldPVCoordinates<>(
				epoch.shiftedBy(INITIAL_STATE_OFFSET),
				new FieldPVCoordinates<>(new FieldVector3D<>(field, new Vector3D(0, -1.0e3, 0)),
						new FieldVector3D<>(field, new Vector3D(-0.02e3, 0.02e3, -0.005e3))));
		final TimeStampedFieldPVCoordinates<Binary64> pvtChaserFinal = new TimeStampedFieldPVCoordinates<>(finalDate,
				new FieldPVCoordinates<>(new FieldVector3D<>(field, new Vector3D(200, 0, 0)),
						FieldVector3D.getZero(field)));

		final FieldClohessyWiltshireProvider<Binary64> cwProvider = new FieldClohessyWiltshireProvider<>(targetOrbit,
				pvtChaserInitial);
		final FieldForcedMotion<Binary64> forcedMotion = new FieldForcedMotion<>(new FieldCWTheory<>(cwProvider),
				new FieldLinearWayPoints<>(pvtChaserInitial, 6, pvtChaserFinal));

		final FieldKeplerianPropagator<Binary64> propagator = new FieldKeplerianPropagator<>(targetOrbit);
		propagator.addAdditionalDataProvider(cwProvider);
		for (final FieldRelativeManeuver<Binary64> maneuver : forcedMotion.forcedManeuvers(
				pvtChaserInitial.getVelocity(), LOFType.QSW, targetOrbit)) {
			propagator.addEventDetector(maneuver);
		}

		final FieldSpacecraftState<Binary64> finalState = propagator.propagate(finalDate.shiftedBy(1e-12));
		final Binary64[] finalChaser = cwProvider.getAdditionalData(finalState);
		Assertions.assertEquals(pvtChaserFinal.getPosition().getX().getReal(), finalChaser[0].getReal(), 1e-11);
		Assertions.assertEquals(pvtChaserFinal.getPosition().getY().getReal(), finalChaser[1].getReal(), 7.74e-12);
		Assertions.assertEquals(pvtChaserFinal.getPosition().getZ().getReal(), finalChaser[2].getReal(), 0);
	}

	/**
	 * Keplerian propagation of a linear transfer using Yamanaka-Ankersen maneuvers.
	 * Test if the chaser position at the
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

		final FieldKeplerianOrbit<Binary64> targetOrbit = new FieldKeplerianOrbit<>(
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

		final TimeStampedFieldPVCoordinates<Binary64> pvtChaserInitial = new TimeStampedFieldPVCoordinates<>(
				epoch.shiftedBy(INITIAL_STATE_OFFSET),
				new FieldPVCoordinates<>(new FieldVector3D<>(field, new Vector3D(0, -1.0e3, 0)),
						new FieldVector3D<>(field, new Vector3D(-0.02e3, 0.02e3, -0.005e3))));
		final TimeStampedFieldPVCoordinates<Binary64> pvtChaserFinal = new TimeStampedFieldPVCoordinates<>(finalDate,
				new FieldPVCoordinates<>(new FieldVector3D<>(field, new Vector3D(200, 0, 0)),
						FieldVector3D.getZero(field)));

		final TimeStampedFieldPVCoordinates<Binary64> pvtChaserInitialLvlh = toLvlhCcsds(pvtChaserInitial, targetOrbit);

		final FieldYamanakaAnkersenProvider<Binary64> yaProvider = new FieldYamanakaAnkersenProvider<>(targetOrbit,
				pvtChaserInitialLvlh);
		final FieldForcedMotion<Binary64> forcedMotion = new FieldForcedMotion<>(
				new FieldYATheory<>(yaProvider),
				new FieldLinearWayPoints<>(pvtChaserInitial, 6, pvtChaserFinal));

		final FieldKeplerianPropagator<Binary64> propagator = new FieldKeplerianPropagator<>(targetOrbit);
		propagator.addAdditionalDataProvider(yaProvider);
		for (final FieldRelativeManeuver<Binary64> maneuver : forcedMotion
				.forcedManeuvers(pvtChaserInitial.getVelocity(), LOFType.QSW, targetOrbit)) {
			propagator.addEventDetector(maneuver);
		}

		final FieldSpacecraftState<Binary64> finalState = propagator.propagate(finalDate.shiftedBy(1e-12));
		final Binary64[] finalChaser = yaProvider.getAdditionalData(finalState);
		final FieldVector3D<Binary64> expectedFinal = toLvlhCcsds(pvtChaserFinal, targetOrbit).getPosition();
		Assertions.assertEquals(expectedFinal.getX().getReal(), finalChaser[0].getReal(), POSITION_TOLERANCE);
		Assertions.assertEquals(expectedFinal.getY().getReal(), finalChaser[1].getReal(), POSITION_TOLERANCE);
		Assertions.assertEquals(expectedFinal.getZ().getReal(), finalChaser[2].getReal(), POSITION_TOLERANCE);
	}

}
