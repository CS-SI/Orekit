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
package org.orekit.control.relative.forced;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.LOF;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Field counterpart of {@link LinearMotion}.
 * <p>
 * The initial and final points, as well as the computed waypoints, are expressed in the local orbital frame of the
 * target given at construction. The waypoints are evenly spaced in time and position between both points; the initial
 * and final points are returned as given, intermediate waypoints have a zero velocity.
 * </p>
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldLinearMotion<T extends CalculusFieldElement<T>> extends FieldAbstractForcedMotion<T> {

    /** Initial point of the chaser. */
    private final TimeStampedFieldPVCoordinates<T> initialPVT;

    /** Number of waypoints of the linear path, including the initial and final points. */
    private final int numberOfPoints;

    /** Final point of the chaser. */
    private final TimeStampedFieldPVCoordinates<T> finalPVT;

    /**
     * Simple constructor.
     *
     * @param initialPVT     initial point of the chaser, expressed in {@code lof}.
     * @param numberOfPoints number of waypoints of the linear path, including the initial and final points; must be
     *                       strictly positive, a value of 1 gives only the initial and final points.
     * @param finalPVT       final point of the chaser, expressed in {@code lof}.
     * @param lof            local orbital frame of the target in which the initial and final points are expressed.
     */
    public FieldLinearMotion(final TimeStampedFieldPVCoordinates<T> initialPVT,
                             final int numberOfPoints,
                             final TimeStampedFieldPVCoordinates<T> finalPVT,
                             final LOF lof) {
        super(lof);
        if (numberOfPoints < 1) {
            throw new OrekitException(OrekitMessages.NOT_STRICTLY_POSITIVE, numberOfPoints);
        }
        this.initialPVT = initialPVT;
        this.numberOfPoints = numberOfPoints;
        this.finalPVT = finalPVT;
    }

    /** {@inheritDoc} */
    @Override
    public List<TimeStampedFieldPVCoordinates<T>> waypoints() {
        // Create a list of waypoints.
        final List<TimeStampedFieldPVCoordinates<T>> waypointsList = new ArrayList<>();

        // Add the initial TimeStampedPVCoordinates of the chaser to the list.
        waypointsList.add(initialPVT);

        if (numberOfPoints > 1) {
            final T timeStep = (finalPVT.getDate().durationFrom(initialPVT.getDate())).divide(numberOfPoints - 1);
            final FieldVector3D<T> zeroVector = FieldVector3D.getZero(finalPVT.getDate().getField());

            final FieldVector3D<T> hopLength =
                finalPVT.getPosition().subtract(initialPVT.getPosition()).scalarMultiply(1. / (numberOfPoints - 1));

            // Compute the waypoints along the linear path.
            for (int i = 1; i < numberOfPoints - 1; i++) {

                final TimeStampedFieldPVCoordinates<T> waypoint = new TimeStampedFieldPVCoordinates<>(
                                initialPVT.getDate().shiftedBy(timeStep.multiply(i)),
                                new FieldPVCoordinates<>(
                                                initialPVT.getPosition().add(hopLength.scalarMultiply(i)),
                                                zeroVector));
                waypointsList.add(waypoint);
            }
        }

        waypointsList.add(finalPVT);
        return waypointsList;
    }
}
