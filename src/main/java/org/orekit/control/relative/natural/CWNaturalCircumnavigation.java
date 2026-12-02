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

import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.geometry.euclidean.threed.RotationConvention;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.SinCos;
import org.orekit.frames.LOFType;
import org.orekit.orbits.CartesianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.TimeStampedPVCoordinates;

/**
 * Natural circumnavigation around a target in a <b>circular</b> orbit, based on the Clohessy-Wiltshire theory.
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class CWNaturalCircumnavigation extends AbstractNaturalCircumnavigation {

    /**
     * Computes the injection PVT for a natural circumnavigation around a target in a <b>circular</b> orbit.
     * <p>
     * The inclination must be in the range ]-90° ; +90°[.
     * </p>
     * <p>
     * For i = ±60°, the circumnavigation orbit is circular. Otherwise, it is an ellipse.
     * </p>
     * <p>
     * The chaser is injected on the -vBar axis, at {@code distanceAlongVBar} from the target. The injection velocity is
     * computed in QSW with the Clohessy-Wiltshire theory, from the Keplerian mean motion of {@code targetOrbit}, then
     * converted to an absolute chaser orbit.
     * </p>
     *
     * @param targetOrbit Orbit of the target spacecraft.
     * @param startDate   Date of the injection into the natural circumnavigation orbit.
     * @param distanceAlongVBar Distance between the target and the point of the relative orbit lying on vBar.
     * @param inclination Inclination of the relative orbit (rotation about the vBar axis).
     */
    public CWNaturalCircumnavigation(final Orbit targetOrbit,
                                     final AbsoluteDate startDate,
                                     final double distanceAlongVBar,
                                     final double inclination) {
        super(targetOrbit, computeChaserOrbit(targetOrbit, startDate, distanceAlongVBar, inclination));
    }

    /**
     * Computes the chaser's orbit at injection, in the target's frame.
     *
     * @param targetOrbit orbit of the target spacecraft
     * @param startDate date of the injection
     * @param distanceAlongVBar distance between the target and the point of the relative orbit lying on vBar
     * @param inclination inclination of the relative orbit
     * @return chaser's orbit, dated at the injection date
     */
    private static Orbit computeChaserOrbit(final Orbit targetOrbit,
                                            final AbsoluteDate startDate,
                                            final double distanceAlongVBar,
                                            final double inclination) {
        final Vector3D rBar = Vector3D.PLUS_I;
        final Vector3D vBar = Vector3D.PLUS_J;
        final TimeStampedPVCoordinates injectionPoint =
            new TimeStampedPVCoordinates(startDate, vBar.scalarMultiply(-distanceAlongVBar), Vector3D.ZERO);
        final double deltaV = distanceAlongVBar / 2. * targetOrbit.getKeplerianMeanMotion();

        // Create the impulse vector along rBar to perform the NaturalCircumnavigation.
        final Vector3D delta = rBar.scalarMultiply(-deltaV);
        Vector3D velocityAfterMan = injectionPoint.getVelocity().add(delta);
        if (inclination != 0.0) {
            // Compute sine and cosine of the relative inclination
            final SinCos sci = FastMath.sinCos(inclination);

            // Compute the rotation of the inclination around the vBar axis of the target's LOF
            // The scale factor 1/cos(i) ensures that the starting distance is the one specified when the object was
            // constructed
            final Rotation rotation = new Rotation(vBar, inclination, RotationConvention.VECTOR_OPERATOR);
            velocityAfterMan = rotation.applyTo(velocityAfterMan).scalarMultiply(1.0 / sci.cos());
        }

        final TimeStampedPVCoordinates relativeChaserPVT =
            new TimeStampedPVCoordinates(startDate, injectionPoint.getPosition(), velocityAfterMan);

        // Convert relative chaser PVT to absolute orbit in the target's frame, at the injection date
        final TimeStampedPVCoordinates targetPV = targetOrbit.getPVCoordinates(startDate, targetOrbit.getFrame());
        return new CartesianOrbit(
            LOFType.QSW.transformToInertial(startDate, targetPV).transformPVCoordinates(relativeChaserPVT),
            targetOrbit.getFrame(),
            targetOrbit.getMu());
    }
}
