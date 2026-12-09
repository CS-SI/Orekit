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
package org.orekit.control.relative;

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.orekit.attitudes.AttitudeProvider;
import org.orekit.attitudes.FrameAlignedProvider;
import org.orekit.control.heuristics.lambert.LambertBoundaryVelocities;
import org.orekit.control.relative.forced.ForcedMotion;
import org.orekit.control.relative.theories.RPOTheory;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.forces.maneuvers.ImpulseManeuver;
import org.orekit.frames.Frame;
import org.orekit.frames.LOF;
import org.orekit.orbits.Orbit;
import org.orekit.propagation.events.DateDetector;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.relative.RelativeProvider;
import org.orekit.propagation.relative.maneuver.RelativeManeuver;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeStamped;
import org.orekit.utils.PVCoordinates;
import org.orekit.utils.PVCoordinatesProvider;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Computes the relative maneuvers realizing a forced trajectory defined by the
 * waypoints of a {@link ForcedMotion}.
 * <p>
 * Successive waypoints are connected two by two using the two-impulse transfers
 * computed by the {@link RPOTheory}, which converts the waypoints from the local orbital frame of the
 * {@link ForcedMotion} to its own, so
 * this single class supports any combination of waypoints builder (linear,
 * circular, teardrop...) and relative motion
 * theory (Clohessy-Wiltshire, Yamanaka-Ankersen...).
 * </p>
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class RelativeManeuverComputer {

    /** Private constructor for utility class. */
    private RelativeManeuverComputer() { }

    /**
     * Computes the relative maneuvers realizing the forced trajectory defined by the waypoints.
     * <p>
     * The waypoints of {@code forcedMotion}, expressed in {@link ForcedMotion#getLOF()}, are connected two by two by
     * {@link RPOTheory#rendezVous(TimeStampedPVCoordinates, TimeStampedPVCoordinates, LOF, Orbit)}, which works in
     * {@link RPOTheory#getLOF()}.
     * </p>
     * <p>
     * The chaser is assumed at the first waypoint, with velocity {@code initialVelocity}, at the date of that waypoint.
     * Each maneuver is triggered by a {@link DateDetector} at the date of its waypoint. The ΔV are computed assuming the
     * chaser follows the transfers of the theory, i.e. its provider uses the same dynamics.
     * </p>
     *
     * @param initialVelocity initial velocity of the chaser, expressed in {@code lofIn}.
     * @param lofIn           local orbital frame of the target in which {@code initialVelocity} is expressed.
     * @param targetOrbit     orbit of the target.
     * @param rpoTheory       relative motion theory used to connect the waypoints.
     * @param forcedMotion    relative trajectory to realize.
     * @return list of relative maneuvers, one per waypoint but the last, whose Δv are expressed in
     *         {@link RPOTheory#getLOF() rpoTheory.getLOF()}.
     */
    public static List<RelativeManeuver> forcedManeuvers(final Vector3D initialVelocity,
                                                         final LOF lofIn,
                                                         final Orbit targetOrbit,
                                                         final RPOTheory rpoTheory,
                                                         final ForcedMotion forcedMotion) {

        final List<TimeStampedPVCoordinates> waypoints = forcedMotion.waypoints();
        final LOF waypointsLof = forcedMotion.getLOF();
        final List<RelativeManeuver> maneuvers = new ArrayList<>();

        // Compute velocity before maneuver by changing lof, with the target PV at the first waypoint date (Keplerian
        // shift of the target orbit, as in the rendezvous computations). The chaser position is needed to account for
        // the rotation rate between the two LOF, so the full PV is transformed.
        final AbsoluteDate firstDate = waypoints.getFirst().getDate();
        final PVCoordinates pvTarget = targetOrbit.getPVCoordinates(firstDate, targetOrbit.getFrame());
        final Vector3D positionIn = LOF.transformFromLOFInToLOFOut(waypointsLof, lofIn, firstDate, pvTarget)
            .transformPosition(waypoints.getFirst().getPosition());
        Vector3D velocityBeforeManeuver =
            LOF.transformFromLOFInToLOFOut(lofIn, rpoTheory.getLOF(), firstDate, pvTarget)
                .transformPVCoordinates(new PVCoordinates(positionIn, initialVelocity)).getVelocity();

        for (int i = 0; i < waypoints.size() - 1; i++) {
            // Transfer from the current waypoint to the next one, expressed in the theory's LOF.
            final LambertBoundaryVelocities boundaryVelocities =
                    rpoTheory.rendezVous(waypoints.get(i), waypoints.get(i + 1), waypointsLof, targetOrbit);

            // Define Date Detector to trigger the maneuver at the current waypoint.
            final EventDetector firstImpulseTrigger = new DateDetector(waypoints.get(i).getDate());

            // Compute the impulsion at the current waypoint to reach the next waypoint.
            final Vector3D deltaV = boundaryVelocities.getInitialVelocity().subtract(velocityBeforeManeuver);
            maneuvers.add(rpoTheory.getManeuver(firstImpulseTrigger, deltaV));

            // Velocity reached by coasting from the current waypoint to the next one.
            velocityBeforeManeuver = boundaryVelocities.getTerminalVelocity();
        }
        return maneuvers;
    }

    /**
     * Convert the relative maneuvers into impulse maneuvers whose ΔV are expressed in {@code inertialFrame}.
     * <p>
     * The ΔV of each maneuver is rotated once and for all from the {@link RelativeProvider#getLOF() local orbital
     * frame of its relative provider} into {@code inertialFrame}, using the trajectory of the target that
     * frame is attached to. The returned maneuvers are meant to be added to the chaser's propagator, the
     * only one they make physical sense on.
     * </p>
     * <p>
     * The rotation being frozen at the date of the trigger, only a single-date {@link DateDetector} is supported.
     * </p>
     *
     * @param maneuvers     relative maneuvers
     * @param inertialFrame inertial frame the ΔV are expressed in
     * @param target        trajectory of the target, defining the local orbital frames the ΔV are expressed in
     * @param isp           specific impulse of the chaser
     * @return list of impulse maneuvers
     */
    public static List<ImpulseManeuver> convertToImpulseManeuver(final List<RelativeManeuver> maneuvers,
                                                                 final Frame inertialFrame,
                                                                 final PVCoordinatesProvider target,
                                                                 final double isp) {

        if (!inertialFrame.isPseudoInertial()) {
            throw new OrekitException(OrekitMessages.NON_PSEUDO_INERTIAL_FRAME, inertialFrame.getName());
        }

        // The ΔV are rotated to inertialFrame below, so an attitude aligned with it leaves them as they are
        final AttitudeProvider inertialAttitude = new FrameAlignedProvider(inertialFrame);

        final List<ImpulseManeuver> impulseManeuvers = new ArrayList<>();
        for (final RelativeManeuver maneuver : maneuvers) {
            final AbsoluteDate date = maneuverDate(maneuver.getDetector());
            final LOF lof = maneuver.getRelativeProvider().getLOF();
            // Rotation from the target's local orbital frame to the inertial frame, built on the target's position
            // and velocity at the maneuver date
            final Vector3D deltaV = lof.transformToInertial(date, target.getPVCoordinates(date, inertialFrame))
                            .transformVector(maneuver.getDeltaV());
            impulseManeuvers.add(new ImpulseManeuver(maneuver.getDetector(), inertialAttitude, deltaV, isp));
        }
        return impulseManeuvers;
    }

    /**
     * Extract the single date at which a trigger fires.
     *
     * @param trigger trigger of a relative maneuver
     * @return date of the trigger's only event
     */
    private static AbsoluteDate maneuverDate(final EventDetector trigger) {
        if (!(trigger instanceof DateDetector)) {
            throw new OrekitException(OrekitMessages.NON_DATE_RELATIVE_MANEUVER_TRIGGER,
                                      trigger.getClass().getSimpleName());
        }
        // getDates rather than getDate, which would hide a trigger carrying several of them
        final List<TimeStamped> dates = ((DateDetector) trigger).getDates();
        if (dates.size() != 1) {
            throw new OrekitException(OrekitMessages.MULTI_DATE_RELATIVE_MANEUVER_TRIGGER, dates.size());
        }
        return dates.getFirst().getDate();
    }
}
