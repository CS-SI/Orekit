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
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class CoEllipticNaturalCircumnavigation
    extends
    AbstractNaturalCircumnavigation {

    public CoEllipticNaturalCircumnavigation(final KeplerianOrbit targetOrbit, final double semiMinorAxis,
        final double xPlaneOffset, final double vBarOffset, final double driftPerOrbit,
        final double xPlaneIVectorPhase) {
        super(targetOrbit, computeChaserOrbit(targetOrbit, semiMinorAxis, xPlaneOffset, vBarOffset, driftPerOrbit,
            xPlaneIVectorPhase));
    }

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

        // Make sure theta is in [0, 2π]
        final double thetaSwitch = MathUtils.normalizeAngle(theta, FastMath.PI);

        // Parameters B, C, gamma and alpha as in Generating Orbital Elements
        // for Natural Motion Circumnavigation Guidance,
        // Donald Tong, April 2024., §4.
        if (thetaSwitch < MathUtils.SEMI_PI) {
            final double B = targetOrbit.getI();
            final double C =
                FastMath.acos(FastMath.sin(deltaI) * FastMath.sin(B) * FastMath.cos(theta) -
                    FastMath.cos(deltaI) * FastMath.cos(B));
            chaserI = FastMath.PI - C;
            final double alpha = FastMath.asin(FastMath.sin(deltaI) * FastMath.sin(theta) / FastMath.sin(C));
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode() + alpha;

        } else if (thetaSwitch < FastMath.PI) {
            final double gamma = FastMath.PI - theta;
            final double B = FastMath.PI - targetOrbit.getI();
            final double C =
                FastMath.acos(FastMath.sin(deltaI) * FastMath.sin(B) * FastMath.cos(gamma) -
                    FastMath.cos(deltaI) * FastMath.cos(B));
            chaserI = C;
            final double alpha = FastMath.asin(FastMath.sin(deltaI) * FastMath.sin(gamma) / FastMath.sin(C));
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode() + alpha;

        } else if (thetaSwitch < 1.5 * FastMath.PI) {
            final double gamma = theta - FastMath.PI;
            final double B = FastMath.PI - targetOrbit.getI();
            final double C =
                FastMath.acos(FastMath.sin(deltaI) * FastMath.sin(B) * FastMath.cos(gamma) -
                    FastMath.cos(deltaI) * FastMath.cos(B));
            chaserI = C;
            final double alpha = FastMath.asin(FastMath.sin(deltaI) * FastMath.sin(gamma) / FastMath.sin(C));
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode() - alpha;

        } else if (thetaSwitch <= MathUtils.TWO_PI) {
            final double gamma = 2 * FastMath.PI - theta;
            final double B = targetOrbit.getI();
            final double C =
                FastMath.acos(FastMath.sin(deltaI) * FastMath.sin(B) * FastMath.cos(gamma) -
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
