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

import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.geometry.euclidean.threed.RotationConvention;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.SinCos;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.PVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Builds the waypoints of a forced circular relative trajectory.
 * <p>
 * See {@link FieldCircularWaypoints} for the field equivalent of this class.
 * </p>
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class CircularRPO
        implements RPOType {

    /** Date of the first waypoint. */
    private final AbsoluteDate startDate;

    /**
     * Offset of the center of the circle from the origin of the local orbital
     * frame.
     */
    private final Vector3D centerOffset;

    /** Radius of the circle. */
    private final double radius;

    /** Inclination of the relative orbit. */
    private final double inclination;

    /** Raan of the relative orbit. */
    private final double raan;

    /** Duration of one orbit. */
    private final double orbitDuration;

    /** Number of points on one orbit. */
    private final int pointsOnOrbit;

    /** Number of revolutions. */
    private final int numberOfRevolutions;

    /** Injection angle, measured from the v-bar axis. */
    private final double startAngle;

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
     * {@link org.orekit.control.relative.theories.YATheory YATheory}) is
     * responsible for adapting these waypoints to its own convention.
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
    public CircularRPO(final AbsoluteDate startDate,
            final Vector3D centerOffset, final double radius,
            final double inclination, final double raan,
            final double orbitDuration, final int pointsOnOrbit,
            final int numberOfRevolutions, final double startAngle,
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
    public List<TimeStampedPVCoordinates> waypoints() {
        final double angleStep = 2 * FastMath.PI / pointsOnOrbit;
        final double timeStep = orbitDuration / pointsOnOrbit;
        final List<PVCoordinates> points = new ArrayList<>();

        // Compute the rotation depending on the set of equations used.
        final Rotation rotation = rotationInLof(inclination, raan);
        for (int i = 0; i < pointsOnOrbit; i++) {

            // Computes the point position in plane, accounting for injection
            // angle. (0° aligned with vBar)
            final Vector3D position = circularPosition(radius, i * angleStep + startAngle);

            // Rotate the point using inclination and raan and add orbit center
            // offset
            final Vector3D finalPosition = rotation.applyTo(position).add(centerOffset);
            points.add(new PVCoordinates(finalPosition, Vector3D.ZERO));
        }

        // Add the first waypoint of the circle to the end in order to close the
        // path.
        points.add(points.getFirst());
        if (retrograde) {
            Collections.reverse(points);
        }
        final List<TimeStampedPVCoordinates> waypoints = new ArrayList<>();

        // Reorder the waypoints on the circular path. The first waypoint is the
        // previous closest waypoint.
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
                    final TimeStampedPVCoordinates waypoint = new TimeStampedPVCoordinates(waypointDate,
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
     * Computes the coordinates of a point on inPlane circle in the associated
     * LocalOrbitalFrame.
     *
     * @param pointRadius radius of the circle.
     * @param angle       angle of the point relative to the inPlane axis of the
     *                    LocalOrbitalFrame.
     * @return position of the circle point in the related LocalOrbitalFrame.
     */
    public Vector3D circularPosition(final double pointRadius, final double angle) {

        final SinCos scAngle = FastMath.sinCos(angle);
        return Vector3D.PLUS_J.scalarMultiply(-pointRadius * scAngle.cos())
                .add(Vector3D.PLUS_I.scalarMultiply(pointRadius * scAngle.sin()));
    }

    /**
     * Get the rotation for the waypoint in the local orbital frame to be used in
     * the computeWayPoints method.
     *
     * @param pointInclination inclination of the relative orbit.
     * @param pointRaan        raan of the relative orbit.
     * @return rotation to be applied to the waypoints.
     */
    public Rotation rotationInLof(final double pointInclination, final double pointRaan) {

        // Create rotation for the waypoints.
        final Rotation inclinationRotation = new Rotation(Vector3D.MINUS_J, pointInclination,
                RotationConvention.VECTOR_OPERATOR);
        final Rotation raanRotation = new Rotation(Vector3D.PLUS_K, pointRaan,
                RotationConvention.VECTOR_OPERATOR);
        return raanRotation.compose(inclinationRotation,
                RotationConvention.VECTOR_OPERATOR);
    }
}
