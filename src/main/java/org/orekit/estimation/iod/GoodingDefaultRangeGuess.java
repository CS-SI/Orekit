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
 * Range guess using Gooding's original heuristic.
 * <p>
 * This strategy uses twice the sum of the three observer position norms
 * as the initial guess for both rho1 and rho3. This is the default
 * suggestion from Gooding's original paper.
 * </p>
 * <p>
 * Reference: Gooding, R.H., A New Procedure for Orbit Determination Based
 * on Three Lines of Sight (Angles only), Technical Report 93004, April 1993
 * </p>
 * @author Mark Rutten
 */
public class GoodingDefaultRangeGuess implements IodGoodingRangeGuess {

    /** Empty constructor.
     * <p>
     * This constructor is not strictly necessary, but it prevents spurious
     * javadoc warnings with JDK 18 and later.
     * </p>
     * @since 14.0
     */
    public GoodingDefaultRangeGuess() {
        // nothing to do
    }

    @Override
    public Pair<Double, Double> getRangeGuess(final Vector3D observer1,
                                              final Vector3D observer2,
                                              final Vector3D observer3,
                                              final Vector3D lineOfSight1,
                                              final Vector3D lineOfSight2,
                                              final Vector3D lineOfSight3) {
        // Gooding's suggestion: use twice the sum of observer distances
        final double rhoInit = 2.0 * (observer1.getNorm() +
                observer2.getNorm() +
                observer3.getNorm());

        return new Pair<>(rhoInit, rhoInit);
    }
}
