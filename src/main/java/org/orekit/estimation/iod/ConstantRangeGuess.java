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
 * Range guess using constant values.
 * @author Mark Rutten
 */
public class ConstantRangeGuess implements IodGoodingRangeGuess {

    /**
     * Range 1.
     */
    private final double rho1;

    /**
     * Range 3.
     */
    private final double rho3;

    /**
     * Constructor.
     *
     * @param rho1 range 1
     * @param rho3 range 3
     */
    public ConstantRangeGuess(final double rho1, final double rho3) {
        this.rho1 = rho1;
        this.rho3 = rho3;
    }

    @Override
    public Pair<Double, Double> getRangeGuess(final Vector3D observer1,
                                              final Vector3D observer2,
                                              final Vector3D observer3,
                                              final Vector3D lineOfSight1,
                                              final Vector3D lineOfSight2,
                                              final Vector3D lineOfSight3) {
        return new Pair<>(rho1, rho3);
    }
}
