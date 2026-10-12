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
import org.orekit.control.relative.theories.FieldRPOTheory;
import org.orekit.control.relative.waypoints.FieldRPOType;
import org.orekit.forces.maneuvers.FieldImpulseManeuver;
import org.orekit.frames.FieldTransform;
import org.orekit.frames.LOF;
import org.orekit.orbits.FieldOrbit;
import org.orekit.propagation.analytical.FieldKeplerianPropagator;
import org.orekit.propagation.events.FieldDateDetector;
import org.orekit.propagation.events.FieldEventDetector;
import org.orekit.propagation.relative.FieldTwoImpulseTransfer;
import org.orekit.propagation.relative.maneuver.FieldRelativeManeuver;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Field counterpart of {@link ForcedMotion}.
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldForcedMotion<T extends CalculusFieldElement<T>> {

    /** Relative motion theory used to connect the waypoints. */
    private final FieldRPOTheory<T> rpoTheory;

    /** Builder of the waypoints of the relative trajectory. */
    private final FieldRPOType<T> wayPointsBuilder;

    /**
     * Simple constructor.
     *
     * @param rpoTheory        relative motion theory used to connect the waypoints.
     * @param wayPointsBuilder builder of the waypoints of the relative trajectory.
     */
    public FieldForcedMotion(final FieldRPOTheory<T> rpoTheory, final FieldRPOType<T> wayPointsBuilder) {
        this.rpoTheory = rpoTheory;
        this.wayPointsBuilder = wayPointsBuilder;
    }

    /**
     * Computes the relative maneuvers realizing the forced trajectory defined by
     * the waypoints.
     *
     * @param initialVelocity initial velocity of the chaser, in the local orbital
     *                        frame.
     * @param lofIn           the local orbital frame in which the initialVelocity
     *                        is expressed.
     * @param targetOrbit     orbit of the target.
     * @return list of relative maneuvers, one per waypoint but the last, in the
     *         chosen local orbital frame.
     */
    public List<FieldRelativeManeuver<T>> forcedManeuvers(final FieldVector3D<T> initialVelocity, final LOF lofIn,
            final FieldOrbit<T> targetOrbit) {
        final List<TimeStampedFieldPVCoordinates<T>> waypoints = wayPointsBuilder.waypoints();
        final List<FieldTwoImpulseTransfer<T>> transfers = wayPointsBuilder.transfer(rpoTheory, targetOrbit);
        final List<FieldRelativeManeuver<T>> maneuvers = new ArrayList<>();
        final LOF lofTheory = this.rpoTheory.getLOFTheory();

        // Define propagator to compute the target LOF at WP date
        final FieldKeplerianPropagator<T> targetPropagator = new FieldKeplerianPropagator<>(targetOrbit);

        // compute velocity before maneuver by changing lof
        final FieldPVCoordinates<T> pvTarget = targetPropagator.propagate(waypoints.get(0).getDate())
                .getPVCoordinates();
        FieldVector3D<T> velocityBeforeManeuver = LOF
                .transformFromLOFInToLOFOut(lofIn, lofTheory, waypoints.get(0).getDate(), pvTarget)
                .transformVector(initialVelocity);

        for (int i = 0; i < transfers.size(); i++) {

            // Define Date Detector to trigger the maneuver at the current
            // waypoint.
            final FieldEventDetector<T> firstImpulseTrigger = new FieldDateDetector<>(waypoints.get(i).getDate());

            // Compute the impulsion at the current waypoint to reach the next
            // waypoint.
            final FieldVector3D<T> velocityAfterManeuver = transfers.get(i).getPvt1().getVelocity();
            final FieldVector3D<T> deltaV = velocityAfterManeuver.subtract(velocityBeforeManeuver);

            maneuvers.add(rpoTheory.getManeuver(firstImpulseTrigger, deltaV));

            // Velocity reached by coasting from the current waypoint to the
            // next one.
            velocityBeforeManeuver = transfers.get(i).getPvt2().getVelocity();
        }
        return maneuvers;
    }

    /**
     * Convert the relative maneuvers into Impulse maneuvers in the targetOrbit
     * frame.
     * <p>
     * <b>Warning</b>: EventDetector of the maneuvers must be FieldDateDetector.
     * </p>
     *
     * @param maneuvers   Relative maneuvers.
     * @param targetOrbit orbit of the target.
     * @param isp         specific impulse of the chaser.
     * @param lof         local orbital frame of the maneuvers.
     * @param <T>         field type.
     * @return list of impulse maneuvers in target's orbit frame.
     */
    public static <T extends CalculusFieldElement<T>> List<FieldImpulseManeuver<T>> convertToImpulseManeuver(
            final List<FieldRelativeManeuver<T>> maneuvers, final FieldOrbit<T> targetOrbit, final T isp,
            final LOF lof) {

        final List<FieldImpulseManeuver<T>> impulseManeuvers = new ArrayList<>();
        final FieldKeplerianPropagator<T> targetPropagator = new FieldKeplerianPropagator<>(targetOrbit);

        for (final FieldRelativeManeuver<T> maneuver : maneuvers) {
            final FieldAbsoluteDate<T> maneuverDate = ((FieldDateDetector<T>) maneuver.getDetector()).getDate();
            final FieldPVCoordinates<T> pvTarget = targetPropagator.propagate(maneuverDate).getPVCoordinates();
            final FieldTransform<T> lofToInertial = lof.transformFromInertial(maneuverDate, pvTarget).getInverse();
            final FieldVector3D<T> deltaVInertial = lofToInertial.transformVector(maneuver.getDeltaV());
            impulseManeuvers.add(new FieldImpulseManeuver<>(maneuver.getDetector(), deltaVInertial, isp));
        }
        return impulseManeuvers;
    }

}
