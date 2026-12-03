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

import org.orekit.attitudes.AttitudesSequence;

/** Attitude transition model whose duration is known before the switch event occurs.
 * <p>
 * The duration does not depend on the boundary attitudes: all the transitions built by
 * {@link #withBoundaries withBoundaries} last {@link #getTransitionDuration()}.
 * </p>
 * <p>
 * Only these models can be used in backward propagation by an {@link AttitudesSequence}. The switch event
 * defines the start of the transition, so the sequence needs the duration to detect the end of the
 * transition, which is reached first.
 * </p>
 * @author Vincent Cucchietti
 * @since 14.0
 * @see AbstractFixedDurationTransitionModel
 */
public interface FixedDurationTransitionModel extends AttitudeTransitionModel {

    /** Get the transition duration.
     * @return transition duration (s), strictly positive
     */
    double getTransitionDuration();

}
