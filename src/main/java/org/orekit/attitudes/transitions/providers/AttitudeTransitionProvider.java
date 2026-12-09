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
package org.orekit.attitudes.transitions.providers;

import org.orekit.attitudes.Attitude;
import org.orekit.attitudes.AttitudesSequence;
import org.orekit.attitudes.BoundedAttitudeProvider;
import org.orekit.attitudes.transitions.models.AttitudeTransitionModel;

/** Attitude transition <em>provider</em>: a live, fully bounded slew produced from an
 * {@link AttitudeTransitionModel} by binding it to concrete boundary attitudes.
 * <p>
 * Unlike the {@link AttitudeTransitionModel template} it is built from, a provider is a genuine
 * {@link BoundedAttitudeProvider}: it knows its transition window
 * ({@link #getMinDate()} / {@link #getMaxDate()}) and can be evaluated at any date inside it. It also
 * exposes the two boundary attitudes resolved at event time; {@link AttitudesSequence} uses the start
 * attitude to build the state notified to the switch handler in backward propagation.
 * </p>
 * <p>
 * One boundary is the attitude of the spacecraft state at the switch event. The other one is the opposite
 * law sampled at event time; models that sample it again at each query (the fixed-duration models without
 * a configured position-velocity provider) return this event-time sample as an estimate.
 * </p>
 * @author Thomas Mounigan
 * @since 14.0
 * @see AttitudeTransitionModel
 * @see AttitudesSequence
 */
public interface AttitudeTransitionProvider extends BoundedAttitudeProvider {

    /** Get the attitude at the start (chronologically earliest point) of the transition window.
     * @return attitude at the transition start, as resolved at event time
     */
    Attitude getStartAttitude();

    /** Get the attitude at the end (chronologically latest point) of the transition window.
     * @return attitude at the transition end, as resolved at event time
     */
    Attitude getEndAttitude();

}
