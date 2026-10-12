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

package org.orekit.attitudes.transitions.models;

import org.orekit.attitudes.AttitudeProvider;
import org.orekit.attitudes.AttitudesSequence;
import org.orekit.attitudes.BoundedAttitudeProvider;
import org.orekit.attitudes.transitions.providers.AttitudeTransitionProvider;
import org.orekit.propagation.SpacecraftState;

/** Attitude transition <em>model</em>: the reusable, unbound recipe for a slew between two attitude laws.
 * <p>
 * An {@code AttitudeTransitionModel} carries only the parameters of a transition (e.g. fixed
 * duration, maximum spin, interpolation order, and optionally the position-velocity provider used to
 * sample the surrounding laws). It holds no boundary attitudes and is therefore <em>not</em> a
 * {@link BoundedAttitudeProvider}: it is the template a user builds once and hands to
 * {@link AttitudesSequence}.
 * </p>
 * <p>
 * At event time the sequence promotes the model into a live, bounded {@link AttitudeTransitionProvider}
 * via {@link #withBoundaries(AttitudeProvider, AttitudeProvider, SpacecraftState, boolean)}. The model
 * takes the attitude of the spacecraft state as one boundary, evaluates the opposite law for the other one,
 * resolves the transition duration and returns a fully bounded provider; the sequence retains ownership of
 * time-span bookkeeping and event handling.
 * </p>
 * @author Thomas Mounigan
 * @author Jérôme Tabeaud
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
     * Fixed-duration models may evaluate the opposite law again at each query of the returned provider
     * (see {@link AbstractFixedDurationTransitionModel}).
     * </p>
     * <p>
     * <strong>Performance.</strong> This method is called once per switch event occurrence, and also on
     * every evaluation of the event function in backward propagation (which is restricted to
     * {@link #isFixedDuration() fixed-duration} models). Implementations of fixed-duration models should therefore
     * keep it inexpensive; variable-duration models may resolve the boundaries and the duration here.
     * </p>
     * <p>
     * <strong>Duration.</strong> When used in an {@link AttitudesSequence}, the resolved transition
     * duration must be strictly positive and not shorter than the detector threshold of the switch
     * event, otherwise the sequence throws an exception: instantaneous switches are reserved for
     * {@link org.orekit.attitudes.AttitudesSwitcher}.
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
     * A fixed-duration slew has a predetermined duration independent of the boundary attitudes.
     * Only fixed-duration models can be used in backward propagation by an {@link AttitudesSequence}.
     * </p>
     * @return true if the transition model has a fixed duration, false otherwise
     */
    boolean isFixedDuration();

}
