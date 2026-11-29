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
import org.orekit.frames.Frame;
import org.orekit.orbits.Orbit;
import org.orekit.propagation.analytical.KeplerianPropagator;
import org.orekit.time.AbsoluteDate;

/**
 * Range guess using Gauss IOD algorithm to estimate initial ranges.
 * <p>
 * This strategy first uses the Gauss IOD method to estimate an orbit,
 * then propagates that orbit to the first and third observation times
 * to compute range estimates.
 * </p>
 * @author Mark Rutten
 */
public class GaussRangeGuess implements IodGoodingRangeGuess {

    /**
     * Output frame.
     */
    private final Frame frame;

    /**
     * Gravitational constant.
     */
    private final double mu;

    /**
     * Date of observation 1.
     */
    private final AbsoluteDate date1;

    /**
     * Date of observation 2.
     */
    private final AbsoluteDate date2;

    /**
     * Date of observation 3.
     */
    private final AbsoluteDate date3;

    /**
     * Constructor.
     *
     * @param frame inertial frame for observer coordinates
     * @param mu gravitational parameter
     * @param date1 date of observation 1
     * @param date2 date of observation 2
     * @param date3 date of observation 3
     */
    public GaussRangeGuess(final Frame frame,
                           final double mu,
                           final AbsoluteDate date1,
                           final AbsoluteDate date2,
                           final AbsoluteDate date3) {
        this.frame = frame;
        this.mu = mu;
        this.date1 = date1;
        this.date2 = date2;
        this.date3 = date3;
    }

    @Override
    public Pair<Double, Double> getRangeGuess(final Vector3D observer1,
                                              final Vector3D observer2,
                                              final Vector3D observer3,
                                              final Vector3D lineOfSight1,
                                              final Vector3D lineOfSight2,
                                              final Vector3D lineOfSight3) {

        // Use Gauss IOD to estimate orbit at T2
        final IodGauss gaussIod = new IodGauss(mu);
        final Orbit estimatedOrbitAtT2 = gaussIod.estimate(frame,
                                                           observer1, date1, lineOfSight1,
                                                           observer2, date2, lineOfSight2,
                                                           observer3, date3, lineOfSight3);

        // Keplerian propagation to compute ranges at T1 and T3
        final KeplerianPropagator propagator = new KeplerianPropagator(estimatedOrbitAtT2);

        final double rho1 = computeDistance(propagator, date1, observer1);
        final double rho3 = computeDistance(propagator, date3, observer3);

        return new Pair<>(rho1, rho3);
    }

    /**
     * Compute the distance between the observer and the satellite at a given epoch.
     *
     * @param propagator       propagator used to compute the orbit at measurement epoch
     * @param measurementEpoch measurement epoch
     * @param observerPosition observer position in the output frame
     * @return the distance between the observer and the satellite
     */
    private static double computeDistance(final KeplerianPropagator propagator,
                                          final AbsoluteDate measurementEpoch,
                                          final Vector3D observerPosition) {
        final Orbit orbitAtMeasurementEpoch = propagator.propagate(measurementEpoch).getOrbit();
        return Vector3D.distance(observerPosition, orbitAtMeasurementEpoch.getPosition());
    }
}
