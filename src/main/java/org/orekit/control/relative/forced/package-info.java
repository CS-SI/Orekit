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
 * This package provides forced motions: builders of the waypoints of a relative trajectory of the chaser around the
 * target.
 * <p>
 * A {@link org.orekit.control.relative.forced.ForcedMotion ForcedMotion} only defines where and when the chaser must
 * be. The relative maneuvers connecting its waypoints are computed by
 * {@link org.orekit.control.relative.RelativeManeuverComputer RelativeManeuverComputer} with a relative motion theory
 * of package {@link org.orekit.control.relative.theories}. Waypoints are expressed in the native local orbital frame
 * of the motion ({@link org.orekit.control.relative.forced.ForcedMotion#getLOF() getLOF()}) and can be retrieved in
 * any other one; {@link org.orekit.control.relative.forced.AbstractForcedMotion AbstractForcedMotion} handles this
 * conversion for all implementations.
 * </p>
 * <p>
 * Available motions:
 * </p>
 * <ul>
 * <li>{@link org.orekit.control.relative.forced.LinearMotion LinearMotion}: straight line between two points.</li>
 * <li>{@link org.orekit.control.relative.forced.CircularMotion CircularMotion}: forced circle around the target,
 * natively in {@link org.orekit.frames.LOFType#QSW QSW}.</li>
 * <li>{@link org.orekit.control.relative.forced.TearDropMotion TearDropMotion}: teardrop relative orbit around a
 * target on a circular orbit, natively in {@link org.orekit.frames.LOFType#QSW QSW}.</li>
 * <li>{@link org.orekit.control.relative.forced.CustomMotion CustomMotion}: user-provided waypoints, typically used to
 * chain several motions expressed in a common local orbital frame.</li>
 * </ul>
 * <p>
 * Each class has a field counterpart prefixed with {@code Field} (e.g.
 * {@link org.orekit.control.relative.forced.FieldForcedMotion FieldForcedMotion}).
 * </p>
 */
package org.orekit.control.relative.forced;
