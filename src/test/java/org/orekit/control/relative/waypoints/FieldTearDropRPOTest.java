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
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.Utils;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.List;

class FieldTearDropRPOTest {

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
    }

    /** Assess the computation of the teardrop waypoints. */
    @Test
    void testComputeWayPoints() {
        final Binary64Field field = Binary64Field.getInstance();
        final Binary64 targetMeanMotion = new Binary64(0.0011569);
        final Binary64 turnAroundDistance = new Binary64(50);
        final Binary64 maneuverDistance = new Binary64(100);
        final int numberOfOrbits = 5;
        final FieldAbsoluteDate<Binary64> epoch = new FieldAbsoluteDate<>(field, AbsoluteDate.J2000_EPOCH);
        final FieldAbsoluteDate<Binary64> injectionDate = epoch.shiftedBy(1000.);

        final FieldTearDropRPO<Binary64>
            tearDrop =
            new FieldTearDropRPO<>(numberOfOrbits, targetMeanMotion, turnAroundDistance, maneuverDistance,
                injectionDate);
        final List<TimeStampedFieldPVCoordinates<Binary64>> waypoints = tearDrop.waypoints();
        final Binary64 tearDropPeriod = tearDrop.computeRelativeOrbitalPeriod();

        // One extra trailing waypoint is appended so the last bounce maneuver
        // can be paired by computeTransfers().
        Assertions.assertEquals(numberOfOrbits + 3, waypoints.size());

        Assertions.assertEquals(injectionDate.toAbsoluteDate().toDouble(),
            waypoints.getFirst().getDate().toAbsoluteDate().toDouble(), 0);
        TestUtils.validateVector3D(new Vector3D(turnAroundDistance.getReal(), 0, 0),
            waypoints.getFirst().getPosition().toVector3D(), 0);

        for (int i = 0; i < numberOfOrbits + 1; i++) {
            Assertions.assertEquals(
                injectionDate.shiftedBy(tearDropPeriod.getReal() * i + tearDropPeriod.getReal() / 2).toAbsoluteDate()
                    .toDouble(), waypoints.get(i + 1).getDate().toAbsoluteDate().toDouble(), 1e-11);
            TestUtils.validateVector3D(new Vector3D(maneuverDistance.getReal(), 0, 0),
                waypoints.get(i + 1).getPosition().toVector3D(), 3.91e-14);
        }
    }

    /**
     * Using a different solver instance and search interval must give the same relative period.
     */
    @Test
    void testWithSolver() {
        final Binary64Field field = Binary64Field.getInstance();
        final FieldTearDropRPO<Binary64>
            tearDrop =
            new FieldTearDropRPO<>(5, new Binary64(0.0011569), new Binary64(50), new Binary64(100),
                new FieldAbsoluteDate<>(field, AbsoluteDate.J2000_EPOCH));
        final FieldTearDropRPO<Binary64>
            tearDropWithCustomSolver =
            tearDrop.withSolver(new NewtonRaphsonSolver()).withMinValue(1.e-10)
                .withMaxValue(tearDrop.computeRelativeOrbitalPeriod().getReal() * 2).withStartValue(10.)
                .withMaxEval(10000);

        Assertions.assertEquals(tearDrop.computeRelativeOrbitalPeriod().getReal(),
            tearDropWithCustomSolver.computeRelativeOrbitalPeriod().getReal(), 1e-6);
    }

}
