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
package org.orekit.control.relative.waypoints;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.geometry.euclidean.threed.FieldRotation;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.RotationConvention;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Field counterpart of {@link CircularRPO}.
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldCircularWaypoints<T extends CalculusFieldElement<T>>
        implements FieldRPOType<T> {

    /** Date of the first waypoint. */
    private final FieldAbsoluteDate<T> startDate;

    /**
     * Offset of the center of the circle from the origin of the local orbital
     * frame.
     */
    private final FieldVector3D<T> centerOffset;

    /** Radius of the circle. */
    private final T radius;

    /** Inclination of the relative orbit. */
    private final T inclination;

    /** Raan of the relative orbit. */
    private final T raan;

    /** Duration of one orbit. */
    private final T orbitDuration;

    /** Number of points on one orbit. */
    private final int pointsOnOrbit;

    /** Number of revolutions. */
    private final int numberOfRevolutions;

    /** Injection angle, measured from the v-bar axis. */
    private final T startAngle;

    /** Whether the motion is retrograde. */
    private final boolean retrograde;

    /**
     * Simple constructor.
     * <p>
     * The waypoints are expressed with the standard convention rBar =
     * {@link Vector3D#PLUS_I +I}, vBar = {@link Vector3D#PLUS_J +J}, outOfPlane
     * = {@link Vector3D#PLUS_K +K} (i.e. the
     * {@link org.orekit.frames.LOFType#QSW QSW} convention). A relative motion
     * theory using a different local orbital frame convention (e.g.
     * {@link org.orekit.control.relative.theories.FieldYATheory FieldYATheory})
     * is responsible for adapting these waypoints to its own convention.
     * </p>
     *
     * @param startDate           date of the first waypoint.
     * @param centerOffset        offset of the center of the circle from the origin
     *                            of the local orbital frame.
     * @param radius              radius of the circle.
     * @param inclination         inclination of the relative orbit.
     * @param raan                raan of the relative orbit.
     * @param orbitDuration       duration of one orbit.
     * @param pointsOnOrbit       number of points on one orbit.
     * @param numberOfRevolutions number of revolutions.
     * @param startAngle          injection angle, measured from the v-bar axis.
     * @param retrograde          whether the motion is retrograde.
     */
    public FieldCircularWaypoints(final FieldAbsoluteDate<T> startDate,
            final FieldVector3D<T> centerOffset,
            final T radius, final T inclination,
            final T raan, final T orbitDuration,
            final int pointsOnOrbit,
            final int numberOfRevolutions,
            final T startAngle,
            final boolean retrograde) {
        this.startDate = startDate;
        this.centerOffset = centerOffset;
        this.radius = radius;
        this.inclination = inclination;
        this.raan = raan;
        this.orbitDuration = orbitDuration;
        this.pointsOnOrbit = pointsOnOrbit;
        this.numberOfRevolutions = numberOfRevolutions;
        this.startAngle = startAngle;
        this.retrograde = retrograde;

    }

    @Override
    public List<TimeStampedFieldPVCoordinates<T>> waypoints() {
        final T angleStep = radius.getPi().multiply(2).divide(pointsOnOrbit);
        final T timeStep = orbitDuration.divide(pointsOnOrbit);
        final List<FieldPVCoordinates<T>> points = new ArrayList<>();

        // Compute the rotation depending on the set of equations used.
        final FieldRotation<T> rotation = rotationInLof(inclination, raan);
        for (int i = 0; i < pointsOnOrbit; i++) {

            // Computes the point position in plane, accounting for injection
            // angle. (0° aligned with vBar)
            final FieldVector3D<T> position = circularPosition(radius, angleStep.multiply(i).add(startAngle));

            // Rotate the point using inclination and raan and add orbit center
            // offset
            final FieldVector3D<T> finalPosition = rotation.applyTo(position).add(centerOffset);
            points.add(new FieldPVCoordinates<>(finalPosition, FieldVector3D.getZero(startDate.getDate().getField())));
        }

        // Add the first waypoint of the circle to the end in order to close the
        // path.
        points.add(points.getFirst());
        if (retrograde) {
            Collections.reverse(points);
        }
        final List<TimeStampedFieldPVCoordinates<T>> waypoints = new ArrayList<>();

        // Reorder the waypoints on the circular path. The first waypoint is the
        // previous closest waypoint.
        for (int i = 0; i < points.size(); i++) {
            final TimeStampedFieldPVCoordinates<T> pvt = new TimeStampedFieldPVCoordinates<>(
                    startDate.shiftedBy(timeStep.multiply(i)), points.get(i));
            waypoints.add(pvt);
        }

        // Add the waypoints with modified date for the successive orbits.
        if (numberOfRevolutions > 1) {

            // Extract the waypoints circle excluding the first to avoid having
            // twice this point at the beginning of each revolution.
            final List<TimeStampedFieldPVCoordinates<T>> revolutionWaypoints = waypoints.subList(1, waypoints.size());
            final List<TimeStampedFieldPVCoordinates<T>> revPoints = new ArrayList<>();
            for (int i = 1; i < numberOfRevolutions; i++) {
                for (TimeStampedFieldPVCoordinates<T> revolutionWaypoint : revolutionWaypoints) {
                    final FieldAbsoluteDate<T> waypointDate = revolutionWaypoint.getDate()
                            .shiftedBy(orbitDuration.multiply(i));
                    final TimeStampedFieldPVCoordinates<T> waypoint = new TimeStampedFieldPVCoordinates<>(waypointDate,
                            new FieldPVCoordinates<>(revolutionWaypoint.getPosition(),
                                    revolutionWaypoint.getVelocity()));
                    revPoints.add(waypoint);
                }
            }
            waypoints.addAll(revPoints);
        }
        return waypoints;
    }

    /**
     * Computes the coordinates of a point on inPlane circle in the associated
     * LocalOrbitalFrame.
     *
     * @param pointRadius radius of the circle.
     * @param angle       angle of the point relative to the inPlane axis of the
     *                    LocalOrbitalFrame.
     * @return position of the circle point in the related LocalOrbitalFrame.
     */
    public FieldVector3D<T> circularPosition(final T pointRadius, final T angle) {

        final FieldVector3D<T> rBar = FieldVector3D.getPlusI(pointRadius.getField());
        final FieldVector3D<T> vBar = FieldVector3D.getPlusJ(pointRadius.getField());
        return vBar.scalarMultiply(pointRadius.negate().multiply(angle.cos()))
                .add(rBar.scalarMultiply(pointRadius.multiply(angle.sin())));
    }

    /**
     * Get the rotation for the waypoint in the local orbital frame to be used in
     * the computeWayPoints method.
     *
     * @param pointInclination inclination of the relative orbit.
     * @param pointRaan        raan of the relative orbit.
     * @return rotation to be applied to the waypoints.
     */
    public FieldRotation<T> rotationInLof(final T pointInclination, final T pointRaan) {

        final FieldVector3D<T> vBar = FieldVector3D.getPlusJ(pointInclination.getField());
        final FieldVector3D<T> localVerticalDirection = FieldVector3D.getPlusK(pointInclination.getField());

        // Create rotation for the waypoints.
        final FieldRotation<T> inclinationRotation = new FieldRotation<>(vBar.scalarMultiply(-1), pointInclination,
                RotationConvention.VECTOR_OPERATOR);
        final FieldRotation<T> raanRotation = new FieldRotation<>(localVerticalDirection, pointRaan,
                RotationConvention.VECTOR_OPERATOR);
        return raanRotation.compose(inclinationRotation, RotationConvention.VECTOR_OPERATOR);
    }
}
