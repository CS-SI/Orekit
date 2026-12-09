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

package org.orekit.propagation.relative.clohessywiltshire;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.linear.FieldQRDecomposition;
import org.hipparchus.linear.MatrixUtils;
import org.orekit.control.heuristics.lambert.FieldLambertBoundaryVelocities;
import org.orekit.frames.LOF;
import org.orekit.orbits.FieldOrbit;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

/**
 * <p>
 * This class implements the solution to the Clohessy-Wiltshire equations for a two-impulse rendez-vous.
 * The Clohessy-Wiltshire equations have a closed-form solution which enables extremely fast rendez-vous computations
 * for circular target orbits, as long as the chaser is not too far from the target.
 * </p>
 * <p>
 * For more general rendez-vous transfer orbit computations, see
 * {@link org.orekit.control.heuristics.lambert.LambertSolver LambertSolver}.
 * </p>
 *
 * @param <T> Any scalar field.
 * @author Romain Cuvillon
 * @since 14.0
 */
public class FieldClohessyWiltshireRendezVous<T extends CalculusFieldElement<T>> {

    /** Empty constructor. */
    public FieldClohessyWiltshireRendezVous() {
    }

    /**
     * Computes the boundary velocities of a two-impulse transfer between an initial and final positions using the Clohessy-Wiltshire closed-form
     * solution.
     * <p>
     * The target is assumed on a circular Keplerian orbit, given by {@code targetOrbit}, which may be dated at any
     * epoch. Its mean motion is taken from {@code targetOrbit}. Both PVTs are converted from {@code waypointsLof} to
     * the target's QSW local orbital frame with the target position-velocity at their dates, obtained by Keplerian
     * shift of {@code targetOrbit} ({@link FieldOrbit#getPVCoordinates(org.orekit.time.FieldAbsoluteDate,
     * org.orekit.frames.Frame)}), so derivatives with respect to the target orbit are kept; the conversion is the
     * identity if {@code waypointsLof} is QSW. The transfer duration is the time between the dates of both PVTs. It must make the velocity-to-position block of the state transition matrix
     * invertible, which excludes in particular multiples of half the target's orbital period.
     * </p>
     * <p>
     * Only the dates and positions of both PVTs define the transfer; their velocities are ignored. The ΔV of the
     * maneuvers are the differences between the returned velocities and the chaser's velocities before the first and
     * after the second maneuver.
     * </p>
     *
     * @param chaserPVTInitial Initial chaser PVT, expressed in {@code waypointsLof}
     * @param chaserPVTFinal   Final chaser PVT, expressed in {@code waypointsLof}
     * @param waypointsLof     Local orbital frame of the target in which both PVTs are expressed
     * @param targetOrbit      Target spacecraft's orbit
     * @return velocities of the chaser just after the first maneuver and just before the second one, expressed in
     *         the target's QSW local orbital frame
     */
    public FieldLambertBoundaryVelocities<T> computeRendezVous(final TimeStampedFieldPVCoordinates<T> chaserPVTInitial,
                                                               final TimeStampedFieldPVCoordinates<T> chaserPVTFinal,
                                                               final LOF waypointsLof,
                                                               final FieldOrbit<T> targetOrbit) {
        // Convert input PVTs from the waypoints' LOF to the target's QSW LOF
        final TimeStampedFieldPVCoordinates<T> chaserPVTInitialLOF =
                        toTargetLof(chaserPVTInitial, waypointsLof, targetOrbit);
        final TimeStampedFieldPVCoordinates<T> chaserPVTFinalLOF =
                        toTargetLof(chaserPVTFinal, waypointsLof, targetOrbit);

        // Compute target's mean motion
        final T meanMotion = targetOrbit.getKeplerianMeanMotion();

        // Compute duration of the transfer from the initial and final states dates
        final T deltaT = chaserPVTFinalLOF.getDate().durationFrom(chaserPVTInitialLOF.getDate());

        // Compute the Clohessy-Wiltshire matrices for the desired final time t
        final FieldClohessyWiltshireMatrices<T> cwMatrices =
                        (new FieldClohessyWiltshireEquations<T>()).computeMatrices(deltaT, meanMotion);
        final FieldMatrix<T> phi_rv = cwMatrices.getPhiRV();
        final FieldQRDecomposition<T> qrDecomposition = new FieldQRDecomposition<>(phi_rv);
        final FieldMatrix<T> phi_rv_inv = qrDecomposition.getSolver().getInverse();

        // Compute initial velocity required to reach desired final position at t = Δt.
        // v0_chaser_post_man = Φrv^(-1) * (final_chaser_pos - Φrr * initial_chaser_pos)
        final FieldMatrix<T> initialChaserPos =
                        MatrixUtils.createColumnFieldMatrix(chaserPVTInitialLOF.getPosition().toArray());
        final FieldMatrix<T> finalChaserPos =
                        MatrixUtils.createColumnFieldMatrix(chaserPVTFinalLOF.getPosition().toArray());
        final FieldMatrix<T> subtract = finalChaserPos.subtract(cwMatrices.getPhiRR().multiply(initialChaserPos));
        final FieldVector3D<T> v0PostMan = new FieldVector3D<>(phi_rv_inv.multiply(subtract).getColumn(0));

        // Compute velocity at t = Δt on the transfer orbit.
        // Φvr * initial_chaser_pos + Φvv * initial_chaser_vel_post_man
        final FieldMatrix<T> chaserV = MatrixUtils.createColumnFieldMatrix(v0PostMan.toArray());
        final FieldVector3D<T> v1PreMan = new FieldVector3D<>(cwMatrices.getPhiVR().multiply(initialChaserPos)
                                                                        .add(cwMatrices.getPhiVV().multiply(chaserV))
                                                                        .getColumn(0));

        // Return boundary velocities of the transfer in target's QSW LOF
        return new FieldLambertBoundaryVelocities<>(v0PostMan, v1PreMan);
    }

    /**
     * Converts a PVT from a local orbital frame of the target to the target's QSW local orbital frame.
     * <p>
     * Both frames are centered on the target, so the conversion is the identity if they are the same.
     * </p>
     *
     * @param pvt          PVT expressed in {@code waypointsLof}
     * @param waypointsLof local orbital frame in which {@code pvt} is expressed
     * @param targetOrbit  target orbit, shifted to the date of {@code pvt} to get the target position-velocity
     * @return PVT expressed in the target's QSW local orbital frame
     */
    private TimeStampedFieldPVCoordinates<T> toTargetLof(final TimeStampedFieldPVCoordinates<T> pvt,
                                                         final LOF waypointsLof, final FieldOrbit<T> targetOrbit) {
        if (waypointsLof.equals(ClohessyWiltshireProvider.LOF_TYPE)) {
            return pvt;
        }
        return LOF.transformFromLOFInToLOFOut(waypointsLof, ClohessyWiltshireProvider.LOF_TYPE, pvt.getDate(),
                                              targetOrbit.getPVCoordinates(pvt.getDate(), targetOrbit.getFrame()))
                  .transformPVCoordinates(pvt);
    }

}
