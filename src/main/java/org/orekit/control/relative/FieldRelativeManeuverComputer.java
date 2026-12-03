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

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.orekit.attitudes.AttitudeProvider;
import org.orekit.attitudes.FrameAlignedProvider;
import org.orekit.control.heuristics.lambert.FieldLambertBoundaryVelocities;
import org.orekit.control.relative.forced.FieldForcedMotion;
import org.orekit.control.relative.theories.FieldRPOTheory;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.forces.maneuvers.FieldImpulseManeuver;
import org.orekit.frames.Frame;
import org.orekit.frames.LOF;
import org.orekit.orbits.FieldOrbit;
import org.orekit.propagation.events.FieldDateDetector;
import org.orekit.propagation.events.FieldEventDetector;
import org.orekit.propagation.relative.FieldRelativeProvider;
import org.orekit.propagation.relative.maneuver.FieldRelativeManeuver;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.time.FieldTimeStamped;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.FieldPVCoordinatesProvider;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Field counterpart of {@link RelativeManeuverComputer}.
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldRelativeManeuverComputer {

    /** Private constructor for utility class. */
    private FieldRelativeManeuverComputer() { }

    /**
     * Computes the relative maneuvers realizing the forced trajectory defined by the waypoints.
     * <p>
     * The waypoints of {@code forcedMotion}, expressed in {@link FieldForcedMotion#getLOF()}, are connected two by two
     * by {@link FieldRPOTheory#rendezVous(TimeStampedFieldPVCoordinates, TimeStampedFieldPVCoordinates, LOF,
     * FieldOrbit)}, which works in {@link FieldRPOTheory#getLOF()}.
     * </p>
     * <p>
     * The chaser is assumed at the first waypoint, with velocity {@code initialVelocity}, at the date of that waypoint.
     * Each maneuver is triggered by a {@link FieldDateDetector} at the date of its waypoint. The ΔV are computed
     * assuming the chaser follows the transfers of the theory, i.e. its provider uses the same dynamics.
     * </p>
     *
     * @param initialVelocity initial velocity of the chaser, expressed in {@code lofIn}.
     * @param lofIn           local orbital frame of the target in which {@code initialVelocity} is expressed.
     * @param targetOrbit     orbit of the target.
     * @param rpoTheory       relative motion theory used to connect the waypoints.
     * @param forcedMotion    relative trajectory to realize.
     * @param <T>             field type.
     * @return list of relative maneuvers, one per waypoint but the last, whose Δv are expressed in
     *         {@link FieldRPOTheory#getLOF() rpoTheory.getLOF()}.
     */
    public static <T extends CalculusFieldElement<T>> List<FieldRelativeManeuver<T>> forcedManeuvers(
                    final FieldVector3D<T> initialVelocity,
                    final LOF lofIn,
                    final FieldOrbit<T> targetOrbit,
                    final FieldRPOTheory<T> rpoTheory,
                    final FieldForcedMotion<T> forcedMotion) {

        final List<TimeStampedFieldPVCoordinates<T>> waypoints = forcedMotion.waypoints();
        final LOF waypointsLof = forcedMotion.getLOF();
        final List<FieldRelativeManeuver<T>> maneuvers = new ArrayList<>();

        // compute velocity before maneuver by changing lof, with the target PV at the first waypoint date (Keplerian
        // shift of the target orbit, as in the rendezvous computations). The chaser position is needed to account for
        // the rotation rate between the two LOF, so the full PV is transformed.
        final FieldAbsoluteDate<T> firstDate = waypoints.getFirst().getDate();
        final FieldPVCoordinates<T> pvTarget = targetOrbit.getPVCoordinates(firstDate, targetOrbit.getFrame());
        final FieldVector3D<T> positionIn = LOF.transformFromLOFInToLOFOut(waypointsLof, lofIn, firstDate, pvTarget)
            .transformPosition(waypoints.getFirst().getPosition());
        FieldVector3D<T> velocityBeforeManeuver =
            LOF.transformFromLOFInToLOFOut(lofIn, rpoTheory.getLOF(), firstDate, pvTarget)
                .transformPVCoordinates(new FieldPVCoordinates<>(positionIn, initialVelocity)).getVelocity();

        for (int i = 0; i < waypoints.size() - 1; i++) {
            // Transfer from the current waypoint to the next one, expressed in the theory's LOF.
            final FieldLambertBoundaryVelocities<T> boundaryVelocities =
                rpoTheory.rendezVous(waypoints.get(i), waypoints.get(i + 1), waypointsLof, targetOrbit);

            // Define Date Detector to trigger the maneuver at the current waypoint.
            final FieldEventDetector<T> firstImpulseTrigger = new FieldDateDetector<>(waypoints.get(i).getDate());

            // Compute the impulsion at the current waypoint to reach the next waypoint.
            final FieldVector3D<T> deltaV = boundaryVelocities.getInitialVelocity().subtract(velocityBeforeManeuver);
            maneuvers.add(rpoTheory.getManeuver(firstImpulseTrigger, deltaV));

            // Velocity reached by coasting from the current waypoint to the next one.
            velocityBeforeManeuver = boundaryVelocities.getTerminalVelocity();
        }
        return maneuvers;
    }

    /**
     * Convert the relative maneuvers into impulse maneuvers whose ΔV are expressed in {@code inertialFrame}.
     * <p>
     * The ΔV of each maneuver is rotated once and for all from the {@link FieldRelativeProvider#getLOF() local
     * orbital frame of its relative provider} into {@code inertialFrame}, using the trajectory of the
     * target that frame is attached to. The returned maneuvers are meant to be added to the
     * chaser's propagator, the only one they make physical sense on.
     * </p>
     *
     * @param maneuvers     Relative maneuvers.
     * @param inertialFrame inertial frame the ΔV are expressed in.
     * @param target        trajectory of the target, defining the local orbital frames the ΔV are expressed in.
     * @param isp           specific impulse of the chaser.
     * @param <T>           field type.
     * @return list of impulse maneuvers.
     * @throws OrekitException if {@code inertialFrame} is not pseudo-inertial, or a maneuver is not triggered by a
     *         single-date {@link FieldDateDetector}.
     */
    public static <T extends CalculusFieldElement<T>> List<FieldImpulseManeuver<T>> convertToImpulseManeuver(
        final List<FieldRelativeManeuver<T>> maneuvers, final Frame inertialFrame,
        final FieldPVCoordinatesProvider<T> target, final T isp) {

        if (!inertialFrame.isPseudoInertial()) {
            throw new OrekitException(OrekitMessages.NON_PSEUDO_INERTIAL_FRAME, inertialFrame.getName());
        }

        // The ΔV are rotated to inertialFrame below, so an attitude aligned with it leaves them as they are
        final AttitudeProvider inertialAttitude = new FrameAlignedProvider(inertialFrame);

        final List<FieldImpulseManeuver<T>> impulseManeuvers = new ArrayList<>();
        for (final FieldRelativeManeuver<T> maneuver : maneuvers) {
            final FieldAbsoluteDate<T> date = maneuverDate(maneuver.getDetector());
            // Rotation from the target's local orbital frame to the inertial frame, built on the target's position
            // and velocity at the maneuver date
            final FieldVector3D<T> deltaV = maneuver.getRelativeProvider().getLOF()
                            .transformToInertial(date, target.getPVCoordinates(date, inertialFrame))
                            .transformVector(maneuver.getDeltaV());
            impulseManeuvers.add(new FieldImpulseManeuver<>(maneuver.getDetector(), inertialAttitude, deltaV, isp));
        }
        return impulseManeuvers;
    }

    /**
     * Extract the single date at which a trigger fires.
     *
     * @param trigger trigger of a relative maneuver
     * @param <T>     field type
     * @return date of the trigger's only event
     */
    private static <T extends CalculusFieldElement<T>> FieldAbsoluteDate<T> maneuverDate(
        final FieldEventDetector<T> trigger) {
        if (!(trigger instanceof FieldDateDetector)) {
            throw new OrekitException(OrekitMessages.NON_DATE_RELATIVE_MANEUVER_TRIGGER,
                                      trigger.getClass().getSimpleName());
        }
        // getDates rather than getDate, which would hide a trigger carrying several of them
        final List<FieldTimeStamped<T>> dates = ((FieldDateDetector<T>) trigger).getDates();
        if (dates.size() != 1) {
            throw new OrekitException(OrekitMessages.MULTI_DATE_RELATIVE_MANEUVER_TRIGGER, dates.size());
        }
        return dates.getFirst().getDate();
    }

}
