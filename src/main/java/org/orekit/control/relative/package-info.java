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
 * Package relative provides classes to compute typical maneuvers of rendezvous and proximity operations (RPO).
 * <p>
 * In this package:
 * </p>
 * <ul>
 * <li>{@link org.orekit.control.relative.forced.ForcedMotion ForcedMotion} Builds the
 * waypoints of a relative trajectory
 * ({@link org.orekit.control.relative.forced.LinearMotion LinearMotion},
 * {@link org.orekit.control.relative.forced.CircularMotion CircularMotion},
 * {@link org.orekit.control.relative.forced.TearDropMotion TearDropMotion},
 * {@link org.orekit.control.relative.forced.CustomMotion CustomMotion}).</li>
 * <li>{@link org.orekit.control.relative.theories.RPOTheory RPOTheory} Relative motion
 * theory ({@link org.orekit.control.relative.theories.CWTheory CWTheory},
 * {@link org.orekit.control.relative.theories.YATheory YATheory}) used to solve the
 * two-impulse transfer between two waypoints, and to build the corresponding
 * relative maneuver.</li>
 * <li>{@link org.orekit.control.relative.RelativeManeuverComputer RelativeManeuverComputer} Computes
 * the relative maneuvers realizing a forced trajectory defined by a
 * {@link org.orekit.control.relative.forced.ForcedMotion ForcedMotion} and an
 * {@link org.orekit.control.relative.theories.RPOTheory RPOTheory}.</li>
 * <li>{@link org.orekit.control.relative.natural.NaturalCircumnavigation NaturalCircumnavigation} Chaser orbit and
 * injection conditions of a natural circumnavigation around a target
 * ({@link org.orekit.control.relative.natural.CWNaturalCircumnavigation CWNaturalCircumnavigation},
 * {@link org.orekit.control.relative.natural.CoEllipticNaturalCircumnavigation
 * CoEllipticNaturalCircumnavigation}).</li>
 * </ul>
 * <p>
 * Relative positions and velocities are always associated with a local orbital frame of the target. Each forced
 * motion declares the one of its waypoints ({@link org.orekit.control.relative.forced.ForcedMotion#getLOF()}) and can
 * return them in any other one; each theory solves the transfers in its own
 * ({@link org.orekit.control.relative.theories.RPOTheory#getLOF()}), in which the computed maneuvers are expressed.
 * Natural circumnavigations return the chaser's relative state in the requested local orbital frame. The target is
 * assumed on a Keplerian orbit.
 * </p>
 * <p>
 * Each of these classes has a field counterpart (e.g.
 * {@link org.orekit.control.relative.forced.FieldForcedMotion FieldForcedMotion},
 * {@link org.orekit.control.relative.theories.FieldRPOTheory FieldRPOTheory},
 * {@link org.orekit.control.relative.FieldRelativeManeuverComputer FieldRelativeManeuverComputer}),
 * prefixed with {@code Field}.
 * </p>
 */
package org.orekit.control.relative;
