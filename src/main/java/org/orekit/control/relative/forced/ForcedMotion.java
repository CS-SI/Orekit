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
package org.orekit.control.relative.forced;

import org.orekit.frames.LOF;
import org.orekit.orbits.Orbit;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.List;

/**
 * Builds the waypoints of a relative trajectory of the chaser around the target.
 * <p>
 * Waypoints are always associated with a local orbital frame of the target: {@link #waypoints()} returns them in the
 * native local orbital frame of the motion, given by {@link #getLOF()}, while {@link #waypoints(LOF, Orbit)} returns
 * them in any other local orbital frame, typically the one of the relative motion theory used to connect them
 * ({@link org.orekit.control.relative.theories.RPOTheory#getLOF() RPOTheory.getLOF()}).
 * </p>
 * <p>
 * The relative maneuvers realizing the trajectory are computed by
 * {@link org.orekit.control.relative.RelativeManeuverComputer RelativeManeuverComputer}.
 * </p>
 * <p>
 * See {@link FieldForcedMotion} for the field equivalent of this interface.
 * </p>
 *
 * @see AbstractForcedMotion
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public interface ForcedMotion {

    /**
     * Get the local orbital frame of the target in which {@link #waypoints()} are expressed.
     *
     * @return local orbital frame of the waypoints.
     */
    LOF getLOF();

    /**
     * Computes the waypoints of the relative trajectory, expressed in {@link #getLOF()}.
     *
     * @return list of waypoints.
     */
    List<TimeStampedPVCoordinates> waypoints();

    /**
     * Computes the waypoints of the relative trajectory, expressed in the given local orbital frame.
     *
     * @param outputLof   local orbital frame of the target in which the waypoints are returned.
     * @param targetOrbit orbit of the target, propagated with a Keplerian model to the date of each waypoint.
     * @return list of waypoints, expressed in {@code outputLof}.
     */
    List<TimeStampedPVCoordinates> waypoints(LOF outputLof,
                                             Orbit targetOrbit);
}
