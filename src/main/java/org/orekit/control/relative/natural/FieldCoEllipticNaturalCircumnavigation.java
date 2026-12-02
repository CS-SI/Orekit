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

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.MathUtils;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.FieldOrbit;
import org.orekit.orbits.PositionAngleType;

/**
 * Natural circumnavigation around a target in an elliptic orbit, with a co-elliptic chaser orbit.
 * <p>
 * The chaser's Keplerian orbit is built at the date and in the frame of the target orbit, with the same argument of
 * periapsis, from first-order relations assuming relative distances small compared with the target's semi-major axis
 * (Donald Tong, Generating Orbital Elements for Natural Motion Circumnavigation Guidance, April 2024).
 * </p>
 *
 * @param <T> type of the field elements
 * @see CoEllipticNaturalCircumnavigation
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldCoEllipticNaturalCircumnavigation<T extends CalculusFieldElement<T>> extends FieldAbstractNaturalCircumnavigation<T> {

    /**
     * Constructor.
     *
     * @param targetOrbit   orbit of the target, whose date is the injection date
     * @param semiMinorAxis semi-minor axis of the relative circumnavigation orbit, i.e. its radial extent (expressed in
     *        meters)
     * @param xPlaneOffset  cross plane extent due to tilting the relative orbit (expressed in meters)
     * @param vBarOffset    desired chaser ellipse offset from the target v-bar location (expressed in meters)
     * @param driftPerOrbit corkscrew v-bar motion, drift in meters per target orbit (positive along +vBar)
     * @param xPlaneIVectorPhase clockwise angle measured from the velocity vector in the radial-velocity plane, defines
     *        the tilt-axis of the cross plane
     */
    public FieldCoEllipticNaturalCircumnavigation(final FieldKeplerianOrbit<T> targetOrbit,
                                                  final T semiMinorAxis,
                                                  final T xPlaneOffset,
                                                  final T vBarOffset,
                                                  final T driftPerOrbit,
                                                  final T xPlaneIVectorPhase) {
        super(targetOrbit, computeChaserOrbit(targetOrbit, semiMinorAxis, xPlaneOffset, vBarOffset, driftPerOrbit,
            xPlaneIVectorPhase));
    }

    /**
     * Computes the chaser's orbit at injection, in the frame of the target orbit.
     *
     * @param targetOrbit orbit of the target
     * @param semiMinorAxis semi-minor axis of the relative circumnavigation orbit
     * @param xPlaneOffset cross plane extent due to tilting the relative orbit
     * @param vBarOffset chaser ellipse offset from the target v-bar location
     * @param driftPerOrbit drift along v-bar per target orbit
     * @param xPlaneIVectorPhase tilt-axis angle of the cross plane
     * @param <T> type of the field elements
     * @return chaser's orbit, dated at the date of the target orbit
     */
    private static <T extends CalculusFieldElement<T>> FieldOrbit<T> computeChaserOrbit(
                    final FieldKeplerianOrbit<T> targetOrbit,
                    final T semiMinorAxis,
                    final T xPlaneOffset,
                    final T vBarOffset,
                    final T driftPerOrbit,
                    final T xPlaneIVectorPhase) {
        final Field<T> field = targetOrbit.getA().getField();
        final T deltaA = driftPerOrbit.negate().divide(3 * FastMath.PI);
        final T chaserA = targetOrbit.getA().add(deltaA);

        final T deltaE = semiMinorAxis.multiply(2).divide(targetOrbit.getA().multiply(2));
        final T chaserE = targetOrbit.getE().add(deltaE);

        final T deltaI = xPlaneOffset.divide(targetOrbit.getA());
        final T theta = xPlaneIVectorPhase.add(targetOrbit.getPeriapsisArgument());
        T chaserRaan = field.getZero();
        T chaserI = field.getZero();
        final T pi = field.getOne().multiply(FastMath.PI);

        // Normalize theta in [0, 2π] to select the quadrant
        final double thetaSwitch = MathUtils.normalizeAngle(theta.getReal(), FastMath.PI);

        // Parameters B, C, gamma and alpha as in Generating Orbital Elements
        // for Natural Motion Circumnavigation Guidance,
        // Donald Tong, April 2024., §4.
        if (thetaSwitch < MathUtils.SEMI_PI) {
            final T B = targetOrbit.getI();
            final T C =
                (deltaI.sin().multiply(B.sin().multiply(theta.cos())).subtract(deltaI.cos().multiply(B.cos()))).acos();
            chaserI = pi.subtract(C);
            final T alpha = (deltaI.sin().multiply(theta.sin()).divide(C.sin())).asin();
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode().add(alpha);

        } else if (thetaSwitch < FastMath.PI) {
            final T gamma = pi.subtract(theta);
            final T B = pi.subtract(targetOrbit.getI());
            final T C =
                (deltaI.sin().multiply(B.sin()).multiply(gamma.cos()).subtract(deltaI.cos().multiply(B.cos()))).acos();
            chaserI = C;
            final T alpha = (deltaI.sin().multiply(gamma.sin()).divide(C.sin())).asin();
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode().add(alpha);

        } else if (thetaSwitch < 1.5 * FastMath.PI) {
            final T gamma = theta.subtract(pi);
            final T B = pi.subtract(targetOrbit.getI());
            final T C =
                (deltaI.sin().multiply(B.sin()).multiply(gamma.cos()).subtract(deltaI.cos().multiply(B.cos()))).acos();
            chaserI = C;
            final T alpha = (deltaI.sin().multiply(gamma.sin()).divide(C.sin())).asin();
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode().subtract(alpha);

        } else if (thetaSwitch <= MathUtils.TWO_PI) {
            final T gamma = pi.multiply(2).subtract(theta);
            final T B = targetOrbit.getI();
            final T C =
                (deltaI.sin().multiply(B.sin()).multiply(gamma.cos()).subtract(deltaI.cos().multiply(B.cos()))).acos();
            chaserI = pi.subtract(C);
            final T alpha = (deltaI.sin().multiply(gamma.sin()).divide(C.sin())).asin();
            chaserRaan = targetOrbit.getRightAscensionOfAscendingNode().subtract(alpha);
        }

        final T chaserPeriapsisArgument = targetOrbit.getPeriapsisArgument();

        final T fxPlaneCenter = targetOrbit.getTrueAnomaly().subtract(
                        chaserRaan.subtract(targetOrbit.getRightAscensionOfAscendingNode())
                                  .multiply(targetOrbit.getI().cos()));
        final T deltaFinPlaneCenter = deltaE.multiply(2).multiply(targetOrbit.getTrueAnomaly().sin());
        final T deltaFVBarOffset = vBarOffset.divide(targetOrbit.getA());

        final T chaserTrueAnomaly = fxPlaneCenter.add(deltaFinPlaneCenter).add(deltaFVBarOffset);

        return new FieldKeplerianOrbit<>(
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
