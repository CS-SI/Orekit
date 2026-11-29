/* Copyright 2026 Mark Rutten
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
package org.orekit.estimation.iod;

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.Pair;

/**
 * Interface for providing initial range guesses for the Gooding IOD algorithm.
 * @author Mark Rutten
 */
@FunctionalInterface
public interface IodGoodingRangeGuess {

    /**
     * Compute initial range guesses for rho1 and rho3.
     *
     * @param observer1    observer position 1
     * @param observer2    observer position 2
     * @param observer3    observer position 3
     * @param lineOfSight1 line of sight 1
     * @param lineOfSight2 line of sight 2
     * @param lineOfSight3 line of sight 3
     * @return pair containing (rho1, rho3) initial guesses in meters
     */
    Pair<Double, Double> getRangeGuess(Vector3D observer1,
                                       Vector3D observer2,
                                       Vector3D observer3,
                                       Vector3D lineOfSight1,
                                       Vector3D lineOfSight2,
                                       Vector3D lineOfSight3);
}
