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

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.orekit.control.heuristics.lambert.LambertBoundaryVelocities;
import org.orekit.control.relative.RelativeManeuverComputer;
import org.orekit.frames.LOF;
import org.orekit.orbits.Orbit;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.relative.maneuver.RelativeManeuver;
import org.orekit.utils.TimeStampedPVCoordinates;

/**
 * Relative motion theory (Clohessy-Wiltshire, Yamanaka-Ankersen...) used by {@link RelativeManeuverComputer} to turn a
 * sequence of waypoints into relative maneuvers.
 * <p>
 * A theory knows how to connect two waypoints of the chaser with a two-impulse transfer, and how to build the relative
 * maneuver object corresponding to a given impulse. The target is assumed on a Keplerian orbit.
 * </p>
 *
 * @see CWTheory
 * @see YATheory
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public interface RPOTheory {

    /**
     * Computes the boundary velocities of the transfer bringing the chaser from the current waypoint to the next one.
     * <p>
     * The waypoints are converted from {@code waypointsLof} to {@link #getLOF()}, in which the transfer is solved
     * and expressed. Only their dates and positions define the transfer; their velocities are ignored.
     * </p>
     *
     * @param currentWaypoint departure waypoint of the chaser, expressed in {@code waypointsLof}.
     * @param nextWaypoint arrival waypoint of the chaser, expressed in {@code waypointsLof}.
     * @param waypointsLof local orbital frame of the target in which the waypoints are expressed.
     * @param targetOrbit orbit of the target.
     * @return velocities of the chaser just after leaving the current waypoint and just before reaching the next
     *         one, expressed in {@link #getLOF()}.
     */
    LambertBoundaryVelocities rendezVous(TimeStampedPVCoordinates currentWaypoint,
                                         TimeStampedPVCoordinates nextWaypoint,
                                         LOF waypointsLof, Orbit targetOrbit);

    /**
     * Builds the relative maneuver corresponding to this theory.
     *
     * @param firstImpulseTrigger event detector triggering the maneuver.
     * @param deltaV impulse of the maneuver, expressed in {@link #getLOF()}.
     * @return relative maneuver.
     */
    RelativeManeuver getManeuver(EventDetector firstImpulseTrigger,
                                 Vector3D deltaV);

    /**
     * Get the local orbital frame of the target in which this theory solves and expresses the relative motion.
     *
     * @return the local orbital frame of the theory.
     */
    LOF getLOF();
}
