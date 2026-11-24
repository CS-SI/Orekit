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

import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.geometry.euclidean.threed.RotationConvention;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.SinCos;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.LOFType;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.PVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Builds the waypoints of a forced circular relative trajectory.
 * <p>
 * The geometry of the circle (center offset, inclination, raan, injection angle) is defined with respect to the
 * radial (rBar), along-track (vBar) and orbital momentum axes of the target, so the native local orbital frame of
 * this motion is always {@link LOFType#QSW QSW}: rBar = {@link Vector3D#PLUS_I +I}, vBar =
 * {@link Vector3D#PLUS_J +J}, outOfPlane = {@link Vector3D#PLUS_K +K}. {@link #waypoints()} are expressed in QSW;
 * use {@link #waypoints(org.orekit.frames.LOF, org.orekit.orbits.Orbit) waypoints(LOF, Orbit)} to retrieve them in
 * another local orbital frame.
 * </p>
 * <p>
 * See {@link FieldCircularMotion} for the field equivalent of this class.
 * </p>
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class CircularMotion extends AbstractForcedMotion {

    /** Date of the first waypoint. */
    private final AbsoluteDate startDate;

    /** Offset of the center of the circle from the target, in QSW. */
    private final Vector3D centerOffset;

    /** Radius of the circle. */
    private final double radius;

    /** Inclination of the circle: rotation about the -vBar axis. */
    private final double inclination;

    /** Raan of the circle: rotation about the orbital momentum axis, applied after the inclination. */
    private final double raan;

    /** Duration of one revolution on the circle, in seconds. */
    private final double orbitDuration;

    /** Number of waypoints per revolution. */
    private final int pointsOnOrbit;

    /** Number of revolutions. */
    private final int numberOfRevolutions;

    /** Injection angle, measured from the -vBar axis towards the +rBar axis (before inclination and raan rotations). */
    private final double startAngle;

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
     * @param retrograde    whether the waypoints are traveled in reverse order (dates unchanged).
     */
    public CircularMotion(final AbsoluteDate startDate,
                          final Vector3D centerOffset,
                          final double radius,
                          final double inclination,
                          final double raan,
                          final double orbitDuration,
                          final int pointsOnOrbit,
                          final int numberOfRevolutions,
                          final double startAngle,
                          final boolean retrograde) {
        super(LOFType.QSW);
        if (radius <= 0.) {
            throw new OrekitException(OrekitMessages.NOT_STRICTLY_POSITIVE, radius);
        }
        if (orbitDuration <= 0.) {
            throw new OrekitException(OrekitMessages.NOT_STRICTLY_POSITIVE, orbitDuration);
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
    public List<TimeStampedPVCoordinates> waypoints() {
        // Split the circle in pointsOnOrbit waypoints, with the first one at startAngle.
        final double angleStep = 2 * FastMath.PI / pointsOnOrbit;

        // Compute the time step between waypoints
        final double timeStep = orbitDuration / pointsOnOrbit;
        final List<PVCoordinates> points = new ArrayList<>();

        // Compute the rotation depending on the set of equations used.
        final Rotation rotation = rotationInLof(inclination, raan);
        for (int i = 0; i < pointsOnOrbit; i++) {

            // Computes the point position in plane, accounting for injection angle. (0 on the -vBar axis)
            final Vector3D position = circularPosition(radius, i * angleStep + startAngle);

            // Rotate the point using inclination and raan and add orbit center offset
            final Vector3D finalPosition = rotation.applyTo(position).add(centerOffset);
            points.add(new PVCoordinates(finalPosition, Vector3D.ZERO));
        }

        // Add the first waypoint of the circle to the end in order to close the path
        points.add(points.getFirst());
        if (retrograde) {
            Collections.reverse(points);
        }
        final List<TimeStampedPVCoordinates> waypoints = new ArrayList<>();

        // Reorder the waypoints on the circular path. The first waypoint is the previous closest waypoint
        for (int i = 0; i < points.size(); i++) {
            final TimeStampedPVCoordinates pvt = new TimeStampedPVCoordinates(startDate.shiftedBy(timeStep * i),
                                                                              points.get(i));
            waypoints.add(pvt);
        }

        // Add the waypoints with modified date for the successive orbits.
        if (numberOfRevolutions > 1) {

            // Extract the waypoints circle excluding the first to avoid having
            // twice this point at the beginning of each revolution.
            final List<TimeStampedPVCoordinates> revolutionWaypoints = waypoints.subList(1, waypoints.size());
            final List<TimeStampedPVCoordinates> revPoints = new ArrayList<>();
            for (int i = 1; i < numberOfRevolutions; i++) {
                for (TimeStampedPVCoordinates revolutionWaypoint : revolutionWaypoints) {
                    final AbsoluteDate waypointDate = revolutionWaypoint.getDate().shiftedBy(i * orbitDuration);
                    final TimeStampedPVCoordinates waypoint = new TimeStampedPVCoordinates(
                                    waypointDate,
                                    revolutionWaypoint.getPosition(),
                                    revolutionWaypoint.getVelocity());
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
    private Vector3D circularPosition(final double pointRadius,
                                      final double angle) {

        final SinCos scAngle = FastMath.sinCos(angle);
        return Vector3D.PLUS_J.scalarMultiply(-pointRadius * scAngle.cos())
                              .add(Vector3D.PLUS_I.scalarMultiply(pointRadius * scAngle.sin()));
    }

    /**
     * Get the rotation, in QSW, applied to the in-plane circle by {@link #waypoints()}.
     *
     * @param pointInclination inclination of the circle: rotation about the -vBar axis.
     * @param pointRaan raan of the circle: rotation about the orbital momentum axis, applied after the inclination.
     * @return rotation to be applied to the waypoints.
     */
    private Rotation rotationInLof(final double pointInclination,
                                   final double pointRaan) {

        // Create rotation for the waypoints.
        final Rotation inclinationRotation =
            new Rotation(Vector3D.MINUS_J, pointInclination, RotationConvention.VECTOR_OPERATOR);
        final Rotation raanRotation = new Rotation(Vector3D.PLUS_K, pointRaan, RotationConvention.VECTOR_OPERATOR);
        return raanRotation.compose(inclinationRotation, RotationConvention.VECTOR_OPERATOR);
    }
}
