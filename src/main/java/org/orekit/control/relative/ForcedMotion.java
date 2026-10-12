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
import org.orekit.control.relative.theories.RPOTheory;
import org.orekit.control.relative.waypoints.RPOType;
import org.orekit.forces.maneuvers.ImpulseManeuver;
import org.orekit.frames.LOF;
import org.orekit.frames.Transform;
import org.orekit.orbits.Orbit;
import org.orekit.propagation.analytical.KeplerianPropagator;
import org.orekit.propagation.events.DateDetector;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.relative.TwoImpulseTransfer;
import org.orekit.propagation.relative.maneuver.RelativeManeuver;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.PVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Computes the relative maneuvers realizing a forced trajectory defined by the
 * waypoints of a {@link RPOType}.
 * <p>
 * Successive waypoints are connected two by two using the two-impulse transfers
 * computed by the {@link RPOTheory}, so
 * this single class supports any combination of waypoints builder (linear,
 * circular, teardrop...) and relative motion
 * theory (Clohessy-Wiltshire, Yamanaka-Ankersen...).
 * </p>
 * <p>
 * <b>Note</b>: when the waypoints builder already embeds the maneuver
 * velocities (e.g. a teardrop relative orbit), the first computed maneuver has
 * a near-zero Δv, since no maneuver is
 * actually needed to reach the first waypoint (it is assumed to already be the
 * chaser's state at the given
 * {@code initialVelocity}).
 * </p>
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class ForcedMotion {

    /**
     * Relative motion theory used to connect the waypoints.
     */
    private final RPOTheory rpoTheory;

    /**
     * Builder of the waypoints of the relative trajectory.
     */
    private final RPOType wayPointsBuilder;

    /**
     * Simple constructor.
     *
     * @param rpoTheory        relative motion theory used to connect the waypoints.
     * @param wayPointsBuilder builder of the waypoints of the relative trajectory.
     */
    public ForcedMotion(final RPOTheory rpoTheory, final RPOType wayPointsBuilder) {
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
     *         local orbital frame corresponding to
     *         lofIn.
     */
    public List<RelativeManeuver> forcedManeuvers(final Vector3D initialVelocity, final LOF lofIn,
            final Orbit targetOrbit) {
        final List<TimeStampedPVCoordinates> waypoints = wayPointsBuilder.waypoints();
        final List<TwoImpulseTransfer> transfers = wayPointsBuilder.transfer(rpoTheory, targetOrbit);
        final List<RelativeManeuver> maneuvers = new ArrayList<>();
        final LOF lofTheory = this.rpoTheory.getLOFTheory();

        // Define propagator to compute the target LOF at WP date
        final KeplerianPropagator targetPropagator = new KeplerianPropagator(targetOrbit);
        // compute velocity before maneuver by changing lof
        final PVCoordinates pvTarget = targetPropagator.propagate(waypoints.get(0).getDate()).getPVCoordinates();
        Vector3D velocityBeforeManeuver = LOF
                .transformFromLOFInToLOFOut(lofIn, lofTheory, waypoints.get(0).getDate(), pvTarget)
                .transformVector(initialVelocity);

        for (int i = 0; i < transfers.size(); i++) {
            // Define Date Detector to trigger the maneuver at the current

            final EventDetector firstImpulseTrigger = new DateDetector(waypoints.get(i).getDate());

            // Compute the impulsion at the current waypoint to reach the next waypoint.
            final Vector3D velocityAfterManeuver = transfers.get(i).getPvt1().getVelocity();
            final Vector3D deltaV = velocityAfterManeuver.subtract(velocityBeforeManeuver);

            maneuvers.add(rpoTheory.getManeuver(firstImpulseTrigger, deltaV));

            // Velocity reached by coasting from the current waypoint to the next one.
            velocityBeforeManeuver = transfers.get(i).getPvt2().getVelocity();
        }
        return maneuvers;
    }

    /**
     * Convert the relative maneuvers into Impulse maneuvers in the targetOrbit
     * frame.
     * <p>
     * <b>Warning</b>: EventDetector of the maneuvers must be DateDetector.
     * </p>
     *
     * @param maneuvers   Relative maneuvers.
     * @param targetOrbit orbit of the target.
     * @param isp         specific impulse of the chaser.
     * @param lof         local orbital frame of the maneuvers.
     * @return list of impulse maneuvers in target's orbit frame.
     */
    public static List<ImpulseManeuver> convertToImpulseManeuver(final List<RelativeManeuver> maneuvers,
            final Orbit targetOrbit, final double isp, final LOF lof) {

        final List<ImpulseManeuver> impulseManeuvers = new ArrayList<>();
        final KeplerianPropagator targetPropagator = new KeplerianPropagator(targetOrbit);

        for (final RelativeManeuver maneuver : maneuvers) {
            final AbsoluteDate maneuverDate = ((DateDetector) maneuver.getDetector()).getDate();
            final PVCoordinates pvTarget = targetPropagator.propagate(maneuverDate).getPVCoordinates();
            final Transform lofToInertial = lof.transformFromInertial(maneuverDate, pvTarget).getInverse();
            final Vector3D deltaVInertial = lofToInertial.transformVector(maneuver.getDeltaV());
            impulseManeuvers.add(new ImpulseManeuver(maneuver.getDetector(), deltaVInertial, isp));
        }
        return impulseManeuvers;
    }

}
