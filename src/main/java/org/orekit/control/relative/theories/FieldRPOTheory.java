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
package org.orekit.control.relative.theories;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.orekit.frames.LOF;
import org.orekit.orbits.FieldOrbit;
import org.orekit.propagation.events.FieldEventDetector;
import org.orekit.propagation.relative.FieldTwoImpulseTransfer;
import org.orekit.propagation.relative.maneuver.FieldRelativeManeuver;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

/**
 * Field counterpart of {@link RPOTheory}.
 *
 * @param <T> field type.
 * @see FieldCWTheory
 * @see FieldYATheory
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public interface FieldRPOTheory<T extends CalculusFieldElement<T>> {

    /**
     * Computes the two-impulse transfer bringing the chaser from the current
     * waypoint to the next one.
     *
     * @param currentWaypoint departure waypoint of the chaser.
     * @param nextWaypoint    arrival waypoint of the chaser.
     * @param targetOrbit     orbit of the target.
     * @return two-impulse transfer linking both waypoints.
     */
    FieldTwoImpulseTransfer<T> rendezVous(TimeStampedFieldPVCoordinates<T> currentWaypoint,
            TimeStampedFieldPVCoordinates<T> nextWaypoint, FieldOrbit<T> targetOrbit);

    /**
     * Builds the relative maneuver corresponding to this theory.
     *
     * @param firstImpulseTrigger event detector triggering the maneuver.
     * @param deltaV              impulse of the maneuver, in the local orbital
     *                            frame.
     * @return relative maneuver.
     */
    FieldRelativeManeuver<T> getManeuver(FieldEventDetector<T> firstImpulseTrigger, FieldVector3D<T> deltaV);

    /**
     * Get the Local Orbital Frame used during calculations.
     *
     * @return The LOF used for calcualtions.
     */
    LOF getLOFTheory();
}
