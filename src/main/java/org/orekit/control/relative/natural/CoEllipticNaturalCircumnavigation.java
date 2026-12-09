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
package org.orekit.control.relative.natural;

import org.hipparchus.util.FastMath;
import org.hipparchus.util.MathUtils;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;

/**
 * Natural circumnavigation around a target in an elliptic orbit, with a co-elliptic chaser orbit.
 * <p>
 * The chaser's Keplerian orbit is built at the date and in the frame of the target orbit, with the same argument of
 * periapsis, from first-order relations assuming relative distances small compared with the target's semi-major axis
 * (Donald Tong, Generating Orbital Elements for Natural Motion Circumnavigation Guidance, April 2024).
 * </p>
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class CoEllipticNaturalCircumnavigation extends AbstractNaturalCircumnavigation {

    /**
     * Constructor.
     *
     * @param targetOrbit   orbit of the target, whose date is the injection date
     * @param semiMinorAxis semi-minor axis of the relative circumnavigation orbit, i.e. its radial extent (expressed in
     *                      meters)
     * @param xPlaneOffset  cross plane extent due to tilting the relative orbit (expressed in meters)
     * @param vBarOffset    desired chaser ellipse offset from the target v-bar location (expressed in meters)
     * @param driftPerOrbit corkscrew v-bar motion, drift in meters per target orbit (positive along +vBar)
     * @param xPlaneIVectorPhase clockwise angle measured from the velocity vector in the radial-velocity plane, defines
     *        the tilt-axis of the cross plane
     */
    public CoEllipticNaturalCircumnavigation(final KeplerianOrbit targetOrbit,
                                             final double semiMinorAxis,
                                             final double xPlaneOffset,
                                             final double vBarOffset,
                                             final double driftPerOrbit,
                                             final double xPlaneIVectorPhase) {
        super(targetOrbit, computeChaserOrbit(targetOrbit, semiMinorAxis, xPlaneOffset, vBarOffset, driftPerOrbit,
            xPlaneIVectorPhase));
    }

    /**
     * Computes the chaser's orbit at injection, in the frame of the target orbit.
     *
     * @param targetOrbit   orbit of the target
     * @param semiMinorAxis semi-minor axis of the relative circumnavigation orbit
     * @param xPlaneOffset  cross plane extent due to tilting the relative orbit
     * @param vBarOffset    chaser ellipse offset from the target v-bar location
     * @param driftPerOrbit drift along v-bar per target orbit
     * @param xPlaneIVectorPhase tilt-axis angle of the cross plane
     * @return chaser's orbit, dated at the date of the target orbit
     */
    private static Orbit computeChaserOrbit(final KeplerianOrbit targetOrbit, final double semiMinorAxis,
        final double xPlaneOffset, final double vBarOffset, final double driftPerOrbit,
        final double xPlaneIVectorPhase) {
        final double deltaA = -driftPerOrbit / (3 * FastMath.PI);
        final double chaserA = targetOrbit.getA() + deltaA;

        final double deltaE = 2 * semiMinorAxis / (2 * targetOrbit.getA());
        final double chaserE = targetOrbit.getE() + deltaE;

        final double deltaI = xPlaneOffset / targetOrbit.getA();
        final double theta = xPlaneIVectorPhase + targetOrbit.getPeriapsisArgument();
        double chaserRaan = 0.;
        double chaserI = 0.;

        // Normalize theta in [0, 2π] to select the quadrant
        final double thetaSwitch = MathUtils.normalizeAngle(theta, FastMath.PI);

        // Parameters B, C, gamma and alpha as in Generating Orbital Elements
        // for Natural Motion Circumnavigation Guidance,
        // Donald Tong, April 2024., §4.
        if (thetaSwitch < MathUtils.SEMI_PI) {
            final double B = targetOrbit.getI();
            final double C = FastMath.acos(FastMath.sin(deltaI) * FastMath.sin(B) * FastMath.cos(theta) -
                    FastMath.cos(deltaI) * FastMath.cos(B));
            chaserI = FastMath.PI - C;
            final double alpha = FastMath.asin(FastMath.sin(deltaI) * FastMath.sin(theta) / FastMath.sin(C));
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode() + alpha;

        } else if (thetaSwitch < FastMath.PI) {
            final double gamma = FastMath.PI - theta;
            final double B = FastMath.PI - targetOrbit.getI();
            final double C = FastMath.acos(FastMath.sin(deltaI) * FastMath.sin(B) * FastMath.cos(gamma) -
                    FastMath.cos(deltaI) * FastMath.cos(B));
            chaserI = C;
            final double alpha = FastMath.asin(FastMath.sin(deltaI) * FastMath.sin(gamma) / FastMath.sin(C));
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode() + alpha;

        } else if (thetaSwitch < 1.5 * FastMath.PI) {
            final double gamma = theta - FastMath.PI;
            final double B = FastMath.PI - targetOrbit.getI();
            final double C = FastMath.acos(FastMath.sin(deltaI) * FastMath.sin(B) * FastMath.cos(gamma) -
                    FastMath.cos(deltaI) * FastMath.cos(B));
            chaserI = C;
            final double alpha = FastMath.asin(FastMath.sin(deltaI) * FastMath.sin(gamma) / FastMath.sin(C));
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode() - alpha;

        } else if (thetaSwitch <= MathUtils.TWO_PI) {
            final double gamma = 2 * FastMath.PI - theta;
            final double B = targetOrbit.getI();
            final double C = FastMath.acos(FastMath.sin(deltaI) * FastMath.sin(B) * FastMath.cos(gamma) -
                    FastMath.cos(deltaI) * FastMath.cos(B));
            chaserI = FastMath.PI - C;
            final double alpha = FastMath.asin(FastMath.sin(deltaI) * FastMath.sin(gamma) / FastMath.sin(C));
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode() - alpha;
        }

        final double chaserPeriapsisArgument = targetOrbit.getPeriapsisArgument();

        final double fxPlaneCenter =
            targetOrbit.getTrueAnomaly() -
                (chaserRaan - targetOrbit.getRightAscensionOfAscendingNode()) * FastMath.cos(targetOrbit.getI());
        final double deltaFinPlaneCenter = 2 * deltaE * FastMath.sin(targetOrbit.getTrueAnomaly());
        final double deltaFVBarOffset = vBarOffset / targetOrbit.getA();

        final double chaserTrueAnomaly = fxPlaneCenter + deltaFinPlaneCenter + deltaFVBarOffset;

        return new KeplerianOrbit(
            chaserA,
            chaserE,
            chaserI,
            chaserPeriapsisArgument,
            chaserRaan,
            chaserTrueAnomaly,
            PositionAngleType.TRUE,
            targetOrbit.getFrame(),
            targetOrbit.getDate(),
            targetOrbit.getMu());
    }
}
