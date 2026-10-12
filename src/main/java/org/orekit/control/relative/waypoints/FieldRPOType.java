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

import org.hipparchus.CalculusFieldElement;
import org.orekit.control.relative.theories.FieldRPOTheory;
import org.orekit.orbits.FieldOrbit;
import org.orekit.propagation.relative.FieldTwoImpulseTransfer;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Field counterpart of {@link RPOType}.
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public interface FieldRPOType<T extends CalculusFieldElement<T>> {

    /**
     * Computes the waypoints of the relative trajectory.
     *
     * @return list of waypoints.
     */
    List<TimeStampedFieldPVCoordinates<T>> waypoints();

    /**
     * Computes the two-impulse transfers linking the successive waypoints.
     * <p>
     * By default, the transfer between each pair of successive waypoints is solved using the given
     * {@link FieldRPOTheory}. Waypoint builders whose waypoints already embed the chaser's velocity after each maneuver
     * (such as a teardrop relative orbit) may override this method to bypass the theory entirely.
     * </p>
     *
     * @param theory relative motion theory used to connect the waypoints.
     * @param targetOrbit orbit of the target.
     * @return list of transfers, one per pair of successive waypoints.
     */
    default List<FieldTwoImpulseTransfer<T>> transfer(final FieldRPOTheory<T> theory, final FieldOrbit<T> targetOrbit) {
        final List<TimeStampedFieldPVCoordinates<T>> waypoints = waypoints();
        final List<FieldTwoImpulseTransfer<T>> transfers = new ArrayList<>();
        for (int i = 0; i < waypoints.size() - 1; i++) {
            transfers.add(theory.rendezVous(waypoints.get(i), waypoints.get(i + 1), targetOrbit));
        }
        return transfers;
    }

}
