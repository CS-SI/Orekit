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
import org.hipparchus.geometry.euclidean.threed.FieldRotation;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.RotationConvention;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.LOFType;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Field counterpart of {@link CircularMotion}.
 * <p>
 * The native local orbital frame of this motion is always {@link LOFType#QSW QSW}: {@link #waypoints()} and the
 * center offset are expressed in QSW; use
 * {@link #waypoints(org.orekit.frames.LOF, org.orekit.orbits.FieldOrbit) waypoints(LOF, FieldOrbit)} to retrieve the
 * waypoints in another local orbital frame.
 * </p>
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldCircularMotion<T extends CalculusFieldElement<T>> extends FieldAbstractForcedMotion<T> {

    /** Date of the first waypoint. */
    private final FieldAbsoluteDate<T> startDate;

    /** Offset of the center of the circle from the target, in QSW. */
    private final FieldVector3D<T> centerOffset;

    /** Radius of the circle. */
    private final T radius;

    /** Inclination of the circle: rotation about the -vBar axis. */
    private final T inclination;

    /** Raan of the circle: rotation about the orbital momentum axis, applied after the inclination. */
    private final T raan;

    /** Duration of one revolution on the circle, in seconds. */
    private final T orbitDuration;

    /** Number of waypoints per revolution. */
    private final int pointsOnOrbit;

    /** Number of revolutions. */
    private final int numberOfRevolutions;

    /** Injection angle, measured from the -vBar axis towards the +rBar axis (before inclination and raan rotations). */
    private final T startAngle;

    /** Whether the waypoints are travelled in reverse order (dates unchanged). */
    private final boolean retrograde;

    /**
     * Simple constructor.
     *
     * @param startDate     date of the first waypoint.
     * @param centerOffset  offset of the center of the circle from the target, expressed in
     *                      {@link LOFType#QSW QSW}.
     * @param radius        radius of the circle.
     * @param inclination   inclination of the circle: rotation about the -vBar axis.
     * @param raan          raan of the circle: rotation about the orbital momentum axis, applied after the inclination.
     * @param orbitDuration duration of one revolution on the circle, in seconds.
     * @param pointsOnOrbit number of waypoints per revolution; the first one is repeated to close each revolution.
     * @param numberOfRevolutions number of revolutions.
     * @param startAngle    injection angle, measured from the -vBar axis towards the +rBar axis (before inclination
     *                      and raan rotations).
     * @param retrograde    whether the waypoints are travelled in reverse order (dates unchanged).
     */
    public FieldCircularMotion(final FieldAbsoluteDate<T> startDate,
                               final FieldVector3D<T> centerOffset,
                               final T radius,
                               final T inclination,
                               final T raan,
                               final T orbitDuration,
                               final int pointsOnOrbit,
                               final int numberOfRevolutions,
                               final T startAngle,
                               final boolean retrograde) {
        super(LOFType.QSW);
        if (radius.getReal() <= 0.) {
            throw new OrekitException(OrekitMessages.NOT_STRICTLY_POSITIVE, radius.getReal());
        }
        if (orbitDuration.getReal() <= 0.) {
            throw new OrekitException(OrekitMessages.NOT_STRICTLY_POSITIVE, orbitDuration.getReal());
        }
        if (pointsOnOrbit < 1) {
            throw new OrekitException(OrekitMessages.NOT_STRICTLY_POSITIVE, pointsOnOrbit);
        }
        if (numberOfRevolutions < 1) {
            throw new OrekitException(OrekitMessages.NOT_STRICTLY_POSITIVE, numberOfRevolutions);
        }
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

    /** {@inheritDoc} */
    @Override
    public List<TimeStampedFieldPVCoordinates<T>> waypoints() {
        final T angleStep = radius.getPi().multiply(2).divide(pointsOnOrbit);
        final T timeStep = orbitDuration.divide(pointsOnOrbit);
        final List<FieldPVCoordinates<T>> points = new ArrayList<>();

        // Compute the rotation depending on the set of equations used.
        final FieldRotation<T> rotation = rotationInLof(inclination, raan);
        for (int i = 0; i < pointsOnOrbit; i++) {

            // Computes the point position in plane, accounting for injection
            // angle. (0 on the -vBar axis)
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
                    final FieldAbsoluteDate<T> waypointDate =
                        revolutionWaypoint.getDate().shiftedBy(orbitDuration.multiply(i));
                    final TimeStampedFieldPVCoordinates<T> waypoint =
                        new TimeStampedFieldPVCoordinates<>(
                                        waypointDate,
                                        new FieldPVCoordinates<>(
                                                        revolutionWaypoint.getPosition(),
                                                        revolutionWaypoint.getVelocity()));
                    revPoints.add(waypoint);
                }
            }
            waypoints.addAll(revPoints);
        }
        return waypoints;
    }

    /**
     * Computes the coordinates of a point on the in-plane circle, in QSW.
     *
     * @param pointRadius radius of the circle.
     * @param angle       angle of the point, 0 on the -vBar axis and π/2 on the +rBar axis.
     * @return position of the circle point, in QSW.
     */
    public FieldVector3D<T> circularPosition(final T pointRadius,
                                             final T angle) {

        final FieldVector3D<T> rBar = FieldVector3D.getPlusI(pointRadius.getField());
        final FieldVector3D<T> vBar = FieldVector3D.getPlusJ(pointRadius.getField());
        return vBar.scalarMultiply(pointRadius.negate().multiply(angle.cos()))
            .add(rBar.scalarMultiply(pointRadius.multiply(angle.sin())));
    }

    /**
     * Get the rotation, in QSW, applied to the in-plane circle by {@link #waypoints()}.
     *
     * @param pointInclination inclination of the circle: rotation about the -vBar axis.
     * @param pointRaan        raan of the circle: rotation about the orbital momentum axis, applied after the inclination.
     * @return rotation to be applied to the waypoints.
     */
    public FieldRotation<T> rotationInLof(final T pointInclination,
                                          final T pointRaan) {

        final FieldVector3D<T> vBar = FieldVector3D.getPlusJ(pointInclination.getField());
        final FieldVector3D<T> localVerticalDirection = FieldVector3D.getPlusK(pointInclination.getField());

        // Create rotation for the waypoints.
        final FieldRotation<T> inclinationRotation =
            new FieldRotation<>(vBar.scalarMultiply(-1), pointInclination, RotationConvention.VECTOR_OPERATOR);
        final FieldRotation<T> raanRotation =
            new FieldRotation<>(localVerticalDirection, pointRaan, RotationConvention.VECTOR_OPERATOR);
        return raanRotation.compose(inclinationRotation, RotationConvention.VECTOR_OPERATOR);
    }
}
