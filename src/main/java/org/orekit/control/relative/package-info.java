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
 * Package relative provides classes to compute typical maneuvers of relative proximity operations (RPO).
 * <p>
 * In this package:
 * </p>
 * <ul>
 * <li>{@link org.orekit.control.relative.waypoints.RPOType RPOType} Builds the
 * waypoints of a relative trajectory
 * ({@link org.orekit.control.relative.waypoints.LinearRPO LinearRPO},
 * {@link org.orekit.control.relative.waypoints.CircularRPO CircularRPO},
 * {@link org.orekit.control.relative.waypoints.TearDropRPO TearDropRPO}), and
 * the two-impulse transfers connecting them.</li>
 * <li>{@link org.orekit.control.relative.theories.RPOTheory RPOTheory} Relative motion
 * theory ({@link org.orekit.control.relative.theories.CWTheory CWTheory},
 * {@link org.orekit.control.relative.theories.YATheory YATheory}) used to solve the
 * two-impulse transfer between two waypoints, and to build the corresponding
 * relative maneuver.</li>
 * <li>{@link org.orekit.control.relative.ForcedMotion ForcedMotion} Computes
 * the relative maneuvers realizing a forced trajectory defined by an
 * {@link org.orekit.control.relative.waypoints.RPOType RPOType} and an
 * {@link org.orekit.control.relative.theories.RPOTheory RPOTheory}.</li>
 * <li>{@link org.orekit.control.relative.natural.NaturalCircumnavigation NaturalCircumnavigation} Chaser orbit and
 * injection conditions of a natural circumnavigation around a target
 * ({@link org.orekit.control.relative.natural.CWNaturalCircumnavigation CWNaturalCircumnavigation},
 * {@link org.orekit.control.relative.natural.CoEllipticNaturalCircumnavigation CoEllipticNaturalCircumnavigation}).</li>
 * </ul>
 * <p>
 * Waypoint builders ({@link org.orekit.control.relative.waypoints.CircularRPO
 * CircularRPO}) and {@link org.orekit.control.relative.NaturalMotion
 * NaturalMotion} always express positions and velocities with the standard
 * rBar/vBar/outOfPlane convention (i.e. the
 * {@link org.orekit.frames.LOFType#QSW QSW} convention). A theory using a
 * different local orbital frame convention (e.g.
 * {@link org.orekit.control.relative.theories.YATheory YATheory}, which works
 * in {@link org.orekit.frames.LOFType#LVLH_CCSDS LVLH_CCSDS}) is responsible
 * for adapting them to its own convention.
 * </p>
 * <p>
 * Each of these classes has a field counterpart (e.g.
 * {@link org.orekit.control.relative.waypoints.FieldRPOType FieldRPOType},
 * {@link org.orekit.control.relative.theories.FieldRPOTheory FieldRPOTheory},
 * {@link org.orekit.control.relative.FieldForcedMotion FieldForcedMotion}),
 * prefixed with {@code Field}.
 * </p>
 */
package org.orekit.control.relative;
