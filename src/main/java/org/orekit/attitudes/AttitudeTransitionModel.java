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

package org.orekit.attitudes;

import org.orekit.propagation.SpacecraftState;

/** Attitude transition <em>model</em>: the reusable, unbound recipe for a slew between two attitude laws.
 * <p>
 * An {@code AttitudeTransitionModel} carries only the kinematic parameters of a transition (e.g. fixed
 * duration, maximum spin, interpolation order). It holds no boundary attitudes and is therefore
 * <em>not</em> a {@link BoundedAttitudeProvider}: it is the template a user builds once and hands to
 * {@link AttitudesSequence}.
 * </p>
 * <p>
 * At event time the sequence promotes the model into a live, bounded {@link AttitudeTransitionProvider}
 * via {@link #withBoundaries(AttitudeProvider, AttitudeProvider, SpacecraftState, boolean)}. The model
 * evaluates the two surrounding laws against the spacecraft state, resolves the transition duration and
 * returns a fully bounded provider; the sequence retains ownership of time-span bookkeeping and event
 * handling.
 * </p>
 * @author Thomas Mounigan
 * @since 14.0
 * @see AttitudeTransitionProvider
 * @see AttitudesSequence
 */
public interface AttitudeTransitionModel {

    /** Promote this template into a live, bounded transition provider.
     * <p>
     * The model selects the <em>anchor</em> boundary from the spacecraft state
     * ({@link SpacecraftState#getAttitude()} — the start for forward propagation, the end for backward
     * propagation), evaluates the opposite law at the resolved transition date and returns a fully
     * bounded {@link AttitudeTransitionProvider} whose {@link BoundedAttitudeProvider#getMinDate() min}
     * and {@link BoundedAttitudeProvider#getMaxDate() max} dates delimit the transition window.
     * </p>
     * <p>
     * <strong>Performance contract.</strong> This method is invoked on every iteration of the event
     * detector's root-finding loop, so implementations must keep it inexpensive — at most a few law
     * evaluations and closed-form arithmetic — and defer any heavy computation (numerical solves,
     * quadrature) to the returned provider, caching the result on first query.
     * </p>
     * @param past    attitude law applicable before the switch
     * @param future  attitude law applicable after the switch
     * @param state   spacecraft state at the switch event; supplies the anchor attitude, date, frame and
     *                position-velocity provider
     * @param forward {@code true} for forward propagation (anchor is the transition start),
     *                {@code false} for backward propagation (anchor is the transition end)
     * @return a live, bounded transition provider
     */
    AttitudeTransitionProvider withBoundaries(AttitudeProvider past, AttitudeProvider future,
                                              SpacecraftState state, boolean forward);

    /** Whether this transition model has a fixed duration or not.
     * <p>
     * A fixed-time slew has a predetermined duration independent of the boundary attitudes.
     * </p>
     * @return true if the transition model has a fixed duration, false otherwise
     */
    boolean isFixedTime();

}
