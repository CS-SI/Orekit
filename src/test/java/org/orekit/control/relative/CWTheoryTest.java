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
import org.orekit.control.heuristics.lambert.LambertBoundaryVelocities;
import org.orekit.control.relative.theories.CWTheory;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOFType;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.events.DateDetector;
import org.orekit.propagation.relative.clohessywiltshire.ClohessyWiltshireEquations;
import org.orekit.propagation.relative.clohessywiltshire.ClohessyWiltshireProvider;
import org.orekit.propagation.relative.maneuver.ClohessyWiltshireManeuver;
import org.orekit.propagation.relative.maneuver.RelativeManeuver;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.PVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

class CWTheoryTest {

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    /**
     * Assess that the computed transfer reaches the next waypoint by coasting under Clohessy-Wiltshire dynamics.
     */
    @Test
    void testComputeRendezVous() {
        final double n = 0.0011569;
        final double rTarget = FastMath.pow(Constants.EIGEN5C_EARTH_MU / (n * n), 1. / 3.);
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final KeplerianOrbit targetOrbit = new KeplerianOrbit(rTarget, 0.0, 0.0, 0.0, 0.0, 0.0, PositionAngleType.MEAN,
                                                              FramesFactory.getGCRF(), epoch,
                                                              Constants.EIGEN5C_EARTH_MU);

        final TimeStampedPVCoordinates current =
                        new TimeStampedPVCoordinates(epoch, new Vector3D(0, -1000, 0), Vector3D.ZERO);
        final TimeStampedPVCoordinates next =
                        new TimeStampedPVCoordinates(epoch.shiftedBy(1000), new Vector3D(200, 0, 0), Vector3D.ZERO);

        final CWTheory theory = new CWTheory(new ClohessyWiltshireProvider(targetOrbit));
        final LambertBoundaryVelocities transfer = theory.rendezVous(current, next, LOFType.QSW, targetOrbit);

        // Propagating from the current waypoint with the velocity after the departure maneuver under CW dynamics for
        // the transfer's duration must land on the next waypoint's position, with the terminal velocity.
        final PVCoordinates arrival =
                        ClohessyWiltshireEquations.computeMatrices(next.getDate().durationFrom(current.getDate()), n)
                                                  .transform(new PVCoordinates(current.getPosition(),
                                                                               transfer.getInitialVelocity()));
        TestUtils.validateVector3D(next.getPosition(), arrival.getPosition(), 1e-9);
        TestUtils.validateVector3D(transfer.getTerminalVelocity(), arrival.getVelocity(), 1e-12);
    }

    /**
     * Assess that waypoints expressed in another local orbital frame (LVLH_CCSDS) are converted to QSW, giving the same
     * transfer as the equivalent QSW waypoints.
     */
    @Test
    void testComputeRendezVousFromOtherLof() {
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final KeplerianOrbit targetOrbit = new KeplerianOrbit(7000e3, 0.0, 0.0, 0.0, 0.0, 0.0, PositionAngleType.MEAN,
                                                              FramesFactory.getGCRF(), epoch,
                                                              Constants.EIGEN5C_EARTH_MU);
        final CWTheory theory = new CWTheory(new ClohessyWiltshireProvider(targetOrbit));

        // Same waypoints, in QSW (q, s, w) and in LVLH_CCSDS (s, -w, -q)
        final LambertBoundaryVelocities expected =
                        theory.rendezVous(new TimeStampedPVCoordinates(epoch, new Vector3D(0, -1000, 0), Vector3D.ZERO),
                                          new TimeStampedPVCoordinates(epoch.shiftedBy(1000), new Vector3D(200, 0, 0),
                                                                       Vector3D.ZERO), LOFType.QSW, targetOrbit);
        final LambertBoundaryVelocities transfer =
                        theory.rendezVous(new TimeStampedPVCoordinates(epoch, new Vector3D(-1000, 0, 0), Vector3D.ZERO),
                                          new TimeStampedPVCoordinates(epoch.shiftedBy(1000), new Vector3D(0, 0, -200),
                                                                       Vector3D.ZERO), LOFType.LVLH_CCSDS, targetOrbit);

        TestUtils.validateVector3D(expected.getInitialVelocity(), transfer.getInitialVelocity(), 1e-12);
        TestUtils.validateVector3D(expected.getTerminalVelocity(), transfer.getTerminalVelocity(), 1e-12);
    }

    /**
     * Assess that the theory builds a ClohessyWiltshireManeuver carrying the given trigger and deltaV.
     */
    @Test
    void testGetManeuver() {
        final KeplerianOrbit targetOrbit = new KeplerianOrbit(7000e3, 0.0, 0.0, 0.0, 0.0, 0.0, PositionAngleType.MEAN,
                                                              FramesFactory.getGCRF(), AbsoluteDate.J2000_EPOCH,
                                                              Constants.EIGEN5C_EARTH_MU);
        final ClohessyWiltshireProvider cwProvider = new ClohessyWiltshireProvider(targetOrbit);
        final CWTheory theory = new CWTheory(cwProvider);

        final DateDetector trigger = new DateDetector(AbsoluteDate.J2000_EPOCH);
        final Vector3D deltaV = new Vector3D(1, 2, 3);
        final RelativeManeuver maneuver = theory.getManeuver(trigger, deltaV);

        Assertions.assertInstanceOf(ClohessyWiltshireManeuver.class, maneuver);
        Assertions.assertSame(trigger, maneuver.getDetector());
        TestUtils.validateVector3D(deltaV, maneuver.getDeltaV(), 0);
    }
}
