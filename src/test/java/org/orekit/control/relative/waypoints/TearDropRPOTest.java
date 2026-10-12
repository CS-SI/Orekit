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
package org.orekit.control.relative.waypoints;

import org.hipparchus.analysis.solvers.NewtonRaphsonSolver;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.Utils;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.List;

class TearDropRPOTest {

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    /** Assess the computation of the teardrop waypoints. */
    @Test
    void testComputeWayPoints() {
        final double targetMeanMotion = 0.0011569;
        final double turnAroundDistance = 50;
        final double maneuverDistance = 100;
        final int numberOfOrbits = 5;
        final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
        final AbsoluteDate injectionDate = epoch.shiftedBy(1000.);

        final TearDropRPO
            tearDrop =
            new TearDropRPO(targetMeanMotion, turnAroundDistance, maneuverDistance, numberOfOrbits, injectionDate);
        final List<TimeStampedPVCoordinates> waypoints = tearDrop.waypoints();
        final double tearDropPeriod = tearDrop.computeRelativeOrbitalPeriod();

        // One extra trailing waypoint is appended so the last bounce maneuver
        // can be paired by computeTransfers().
        Assertions.assertEquals(numberOfOrbits + 3, waypoints.size());

        // The first waypoint is located at (turnAroundDistance, 0, 0) and at
        // the injection date.
        Assertions.assertEquals(injectionDate.toDouble(), waypoints.getFirst().getDate().toDouble(), 0);
        TestUtils.validateVector3D(new Vector3D(turnAroundDistance, 0, 0), waypoints.getFirst().getPosition(), 0);

        // The following waypoints are all located at (maneuverDistance, 0, 0),
        // spaced by the relative period,
        // including the extra trailing anchor point.
        for (int i = 0; i < numberOfOrbits + 1; i++) {
            Assertions.assertEquals(injectionDate.shiftedBy(tearDropPeriod * i + tearDropPeriod / 2).toDouble(),
                waypoints.get(i + 1).getDate().toDouble(), 1e-11);
            TestUtils.validateVector3D(new Vector3D(maneuverDistance, 0, 0), waypoints.get(i + 1).getPosition(),
                3.91e-14);
            TestUtils.validateVector3D(waypoints.get(1).getVelocity(), waypoints.get(i + 1).getVelocity(), 1e-15);
        }
    }

    /**
     * Without customization, the solver must find a finite, positive relative period.
     */
    @Test
    void testComputeRelativeOrbitalPeriodDefault() {
        final TearDropRPO tearDrop = new TearDropRPO(0.0011569, 50, 100, 5, AbsoluteDate.J2000_EPOCH);
        final double period = tearDrop.computeRelativeOrbitalPeriod();
        Assertions.assertTrue(Double.isFinite(period));
        Assertions.assertTrue(period > 0);
    }

    /**
     * Using a different solver and search interval must give the same relative period.
     */
    @Test
    void testWithSolver() {
        final TearDropRPO tearDrop = new TearDropRPO(0.0011569, 50, 100, 5, AbsoluteDate.J2000_EPOCH);
        final TearDropRPO
            tearDropWithCustomSolver =
            tearDrop.withSolver(new NewtonRaphsonSolver()).withMinValue(1.e-10)
                .withMaxValue(tearDrop.computeRelativeOrbitalPeriod() * 2).withStartValue(10.).withMaxEval(10000);

        Assertions.assertEquals(tearDrop.computeRelativeOrbitalPeriod(),
            tearDropWithCustomSolver.computeRelativeOrbitalPeriod(), 1e-6);
    }

}
