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

import org.orekit.control.relative.theories.RPOTheory;
import org.orekit.orbits.Orbit;
import org.orekit.propagation.relative.TwoImpulseTransfer;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the waypoints of a relative trajectory, and the two-impulse transfers
 * connecting them.
 * <p>
 * See {@link FieldRPOType} for the field equivalent of this interface.
 * </p>
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public interface RPOType {

    /**
     * Computes the waypoints of the relative trajectory.
     *
     * @return list of waypoints.
     */
    List<TimeStampedPVCoordinates> waypoints();

    /**
     * Computes the two-impulse transfers linking the successive waypoints.
     * <p>
     * By default, the transfer between each pair of successive waypoints is solved
     * using the given {@link RPOTheory}.
     * Waypoint builders whose waypoints already embed the chaser's velocity after
     * each maneuver (such as a teardrop
     * relative orbit) may override this method to bypass the theory entirely.
     * </p>
     *
     * @param theory      relative motion theory used to connect the waypoints.
     * @param targetOrbit orbit of the target.
     * @return list of transfers, one per pair of successive waypoints.
     */
    default List<TwoImpulseTransfer> transfer(final RPOTheory theory, final Orbit targetOrbit) {
        final List<TimeStampedPVCoordinates> waypoints = waypoints();
        final List<TwoImpulseTransfer> transfers = new ArrayList<>();
        for (int i = 0; i < waypoints.size() - 1; i++) {
            transfers.add(theory.rendezVous(waypoints.get(i), waypoints.get(i + 1), targetOrbit));
        }
        return transfers;
    }

}
