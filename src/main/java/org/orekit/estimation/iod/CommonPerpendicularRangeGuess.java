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
 * Range guess using common-perpendicular starters.
 * This corresponds to Gooding's second restart method.
 * @author Mark Rutten
 */
public class CommonPerpendicularRangeGuess implements IodGoodingRangeGuess {

    /** Empty constructor.
     * <p>
     * This constructor is not strictly necessary, but it prevents spurious
     * javadoc warnings with JDK 18 and later.
     * </p>
     * @since 14.0
     */
    public CommonPerpendicularRangeGuess() {
        // nothing to do
    }

    @Override
    public Pair<Double, Double> getRangeGuess(final Vector3D observer1,
                                              final Vector3D observer2,
                                              final Vector3D observer3,
                                              final Vector3D lineOfSight1,
                                              final Vector3D lineOfSight2,
                                              final Vector3D lineOfSight3) {
        final Vector3D R13 = observer3.subtract(observer1);
        final double D1 = R13.dotProduct(lineOfSight1);
        final double D3 = R13.dotProduct(lineOfSight3);
        final double D2 = lineOfSight1.dotProduct(lineOfSight3);
        final double D4 = 1. - D2 * D2;
        final double rho1 = (D1 - D3 * D2) / D4;
        final double rho3 = (D1 * D2 - D3) / D4;
        return new Pair<>(rho1, rho3);
    }
}
