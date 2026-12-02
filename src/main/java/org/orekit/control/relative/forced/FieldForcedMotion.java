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

import org.hipparchus.CalculusFieldElement;
import org.orekit.frames.LOF;
import org.orekit.orbits.FieldOrbit;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.List;

/**
 * Field counterpart of {@link ForcedMotion}.
 * <p>
 * Waypoints are always associated with a local orbital frame of the target: {@link #waypoints()} returns them in the
 * native local orbital frame of the motion, given by {@link #getLOF()}, while {@link #waypoints(LOF, FieldOrbit)}
 * returns them in any other local orbital frame, typically the one of the relative motion theory used to connect them
 * ({@link org.orekit.control.relative.theories.FieldRPOTheory#getLOF() FieldRPOTheory.getLOF()}).
 * </p>
 * <p>
 * The relative maneuvers realizing the trajectory are computed by
 * {@link org.orekit.control.relative.FieldRelativeManeuverComputer FieldRelativeManeuverComputer}.
 * </p>
 *
 * @param <T> field type.
 * @see FieldAbstractForcedMotion
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public interface FieldForcedMotion<T extends CalculusFieldElement<T>> {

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
    List<TimeStampedFieldPVCoordinates<T>> waypoints();

    /**
     * Computes the waypoints of the relative trajectory, expressed in the given local orbital frame.
     *
     * @param outputLof local orbital frame of the target in which the waypoints are returned.
     * @param targetOrbit orbit of the target, propagated with a Keplerian model to the date of each waypoint.
     * @return list of waypoints, expressed in {@code outputLof}.
     */
    List<TimeStampedFieldPVCoordinates<T>> waypoints(LOF outputLof,
                                                     FieldOrbit<T> targetOrbit);

}
