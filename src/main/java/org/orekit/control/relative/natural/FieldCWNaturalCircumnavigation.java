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
import org.hipparchus.geometry.euclidean.threed.FieldRotation;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.RotationConvention;
import org.orekit.frames.LOFType;
import org.orekit.orbits.FieldCartesianOrbit;
import org.orekit.orbits.FieldOrbit;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

/**
 * Natural circumnavigation around a target in a <b>circular</b> orbit, based on the Clohessy-Wiltshire theory.
 *
 * @param <T> type of the field elements
 * @see CWNaturalCircumnavigation
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldCWNaturalCircumnavigation<T extends CalculusFieldElement<T>>extends FieldAbstractNaturalCircumnavigation<T> {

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
    public FieldCWNaturalCircumnavigation(final FieldOrbit<T> targetOrbit,
                                          final FieldAbsoluteDate<T> startDate,
                                          final T distanceAlongVBar,
                                          final T inclination) {
        super(targetOrbit, computeChaserOrbit(targetOrbit, startDate, distanceAlongVBar, inclination));
    }

    /**
     * Computes the chaser's orbit at injection, in the target's frame.
     *
     * @param targetOrbit orbit of the target spacecraft
     * @param startDate   date of the injection
     * @param distanceAlongVBar distance between the target and the point of the relative orbit lying on vBar
     * @param inclination inclination of the relative orbit
     * @param <T> type of the field elements
     * @return chaser's orbit, dated at the injection date
     */
    private static <T extends CalculusFieldElement<T>> FieldOrbit<T> computeChaserOrbit(final FieldOrbit<T> targetOrbit,
                                                                                        final FieldAbsoluteDate<T> startDate,
                                                                                        final T distanceAlongVBar,
                                                                                        final T inclination) {
        final Field<T> field = startDate.getField();
        final FieldVector3D<T> rBar = FieldVector3D.getPlusI(field);
        final FieldVector3D<T> vBar = FieldVector3D.getPlusJ(field);
        final FieldVector3D<T> injectionPosition = vBar.scalarMultiply(distanceAlongVBar.negate());
        final T deltaV = distanceAlongVBar.divide(2.).multiply(targetOrbit.getKeplerianMeanMotion());

        // Create the impulse vector along rBar to perform the NaturalCircumnavigation.
        FieldVector3D<T> velocityAfterMan = rBar.scalarMultiply(deltaV.negate());
        if (inclination.getReal() != 0.0) {
            // Compute the rotation of the inclination around the vBar axis of the target's LOF
            // The scale factor 1/cos(i) ensures that the starting distance is the one specified when the object was
            // constructed
            final FieldRotation<T> rotation =
                new FieldRotation<>(vBar, inclination, RotationConvention.VECTOR_OPERATOR);
            velocityAfterMan = rotation.applyTo(velocityAfterMan).scalarMultiply(inclination.cos().reciprocal());
        }

        final TimeStampedFieldPVCoordinates<T> relativeChaserPVT =
            new TimeStampedFieldPVCoordinates<>(
                startDate,
                new FieldPVCoordinates<>(injectionPosition, velocityAfterMan));

        // Convert relative chaser PVT to absolute orbit in the target's frame, at the injection date
        final TimeStampedFieldPVCoordinates<T> targetPV =
            targetOrbit.getPVCoordinates(startDate, targetOrbit.getFrame());
        return new FieldCartesianOrbit<>(
            LOFType.QSW.transformToInertial(startDate, targetPV).transformPVCoordinates(relativeChaserPVT),
            targetOrbit.getFrame(),
            targetOrbit.getMu());
    }
}
