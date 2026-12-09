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
 * This package provides the relative motion theories used to turn the waypoints of a forced motion into relative
 * maneuvers.
 * <p>
 * An {@link org.orekit.control.relative.theories.RPOTheory RPOTheory} connects two waypoints with a two-impulse
 * transfer and builds the relative maneuver corresponding to an impulse, applied to a chaser modeled by the matching
 * relative provider of package {@link org.orekit.propagation.relative}. Waypoints are converted to the local orbital
 * frame of the theory ({@link org.orekit.control.relative.theories.RPOTheory#getLOF() getLOF()}), in which transfers
 * and maneuvers are expressed. The target is assumed on a Keplerian orbit.
 * </p>
 * <p>
 * Available theories:
 * </p>
 * <ul>
 * <li>{@link org.orekit.control.relative.theories.CWTheory CWTheory}: Clohessy-Wiltshire dynamics, for circular
 * target orbits, in {@link org.orekit.frames.LOFType#QSW QSW}.</li>
 * <li>{@link org.orekit.control.relative.theories.YATheory YATheory}: Yamanaka-Ankersen dynamics, for elliptic target
 * orbits, in {@link org.orekit.frames.LOFType#LVLH_CCSDS LVLH_CCSDS}.</li>
 * </ul>
 * <p>
 * Each class has a field counterpart prefixed with {@code Field} (e.g.
 * {@link org.orekit.control.relative.theories.FieldRPOTheory FieldRPOTheory}).
 * </p>
 */
package org.orekit.control.relative.theories;
