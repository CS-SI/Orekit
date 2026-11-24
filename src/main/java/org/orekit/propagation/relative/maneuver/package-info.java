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
 * This package implements relative impulse maneuver of a chaser spacecraft in regard to a target by extending
 * EventDetector interface.
 * <p>Relative maneuvers are added to the target S/C propagator, but applied to the chaser S/C whose trajectory is
 * modeled via a {@link org.orekit.propagation.relative.RelativeProvider RelativeProvider}. The provider must be added to
 * the same propagator; at each impulse, its initial chaser state is reset to the post-maneuver state.</p>
 */
package org.orekit.propagation.relative.maneuver;
