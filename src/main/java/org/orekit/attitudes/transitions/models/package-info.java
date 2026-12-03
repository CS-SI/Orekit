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
/**
 *
 * This package provides the attitude transition models used by
 * {@link org.orekit.attitudes.AttitudesSequence AttitudesSequence} to slew between two attitude laws.
 *
 * <p>
 * A transition model is a reusable template: it carries only the parameters of the transition. When a
 * switch event occurs, the sequence binds it to the surrounding laws and to the spacecraft state with
 * {@link org.orekit.attitudes.transitions.models.AttitudeTransitionModel#withBoundaries withBoundaries},
 * which returns a bounded {@link org.orekit.attitudes.transitions.providers.AttitudeTransitionProvider
 * AttitudeTransitionProvider} covering the transition window.
 * </p>
 *
 * <p>
 * Fixed-duration models extend {@link org.orekit.attitudes.transitions.models.AbstractFixedDurationTransitionModel
 * AbstractFixedDurationTransitionModel}:
 * {@link org.orekit.attitudes.transitions.models.TanyginTransitionModel TanyginTransitionModel} (rotation-vector
 * Hermite interpolation, the legacy behaviour of the sequence).
 * </p>
 * <img src="doc-files/attitude_transition_model-class-diagram.png" alt="class diagram">
 *
 * @author Thomas Mounigan
 * @author Jérôme Tabeaud
 * @since 14.0
 *
 */
package org.orekit.attitudes.transitions.models;
