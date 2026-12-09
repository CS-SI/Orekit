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

package org.orekit.propagation.relative.yamanakaankersen;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.linear.FieldVector;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.FieldSinCos;
import org.hipparchus.util.MathArrays;
import org.orekit.control.heuristics.lambert.FieldLambertBoundaryVelocities;
import org.orekit.frames.LOF;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.FieldOrbit;
import org.orekit.orbits.OrbitParamsType;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.time.TimeOffset;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

/**
 * <p>
 * This class implements the solution to the Yamanaka-Ankersen equations for a two-impulse rendez-vous as presented
 * in Ankersen thesis: "Guidance, Navigation, Control and Relative Dynamics for Spacecraft Proximity Maneuvers",
 * Ph.D Thesis, Finn Ankersen, 2010, chapter 4.6. The local orbital frame of the Yamanaka-Ankersen equations is
 * LVLH_CCSDS.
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
public class FieldYamanakaAnkersenRendezVous<T extends CalculusFieldElement<T>> {

    /** Empty constructor. */
    public FieldYamanakaAnkersenRendezVous() {
    }

    /**
     * Computes the boundary velocities of a two-impulse transfer between an initial and final positions using the Yamanaka-Ankersen closed-form
     * solution.
     * <p>
     * The target is assumed on a Keplerian elliptic orbit, given by {@code targetOrbit}, which may be dated at any
     * epoch. Everything the computation needs from the target at the date of each PVT comes from one Keplerian shift
     * of {@code targetOrbit} to that date (the same shift as {@link FieldOrbit#getPVCoordinates(FieldAbsoluteDate,
     * org.orekit.frames.Frame)}, so derivatives with respect to the target orbit and to the dates are kept): its
     * position-velocity, used to convert the PVT from {@code waypointsLof} to the target's LVLH_CCSDS local orbital
     * frame (identity if {@code waypointsLof} is LVLH_CCSDS), and its true anomaly. The semi-major axis, eccentricity
     * and gravitational parameter are taken from the orbit shifted to the final date. The target's true anomaly change
     * over the transfer must not be a multiple of π (the out-of-plane system is then singular), which excludes in
     * particular a zero duration, and the in-plane system must be invertible.
     * </p>
     * <p>
     * Only the dates and positions of both PVTs define the transfer; their velocities are ignored. The ΔV of the
     * maneuvers are the differences between the returned velocities and the chaser's velocities before the first and
     * after the second maneuver.
     * </p>
     *
     * @param chaserPVTInitial Initial chaser PVT, expressed in {@code waypointsLof}.
     * @param chaserPVTFinal   Final chaser PVT, expressed in {@code waypointsLof}.
     * @param waypointsLof     Local orbital frame of the target in which both PVTs are expressed.
     * @param targetOrbit      Target spacecraft's orbit.
     * @return velocities of the chaser just after the first maneuver and just before the second one, expressed in
     *         the target's LVLH_CCSDS local orbital frame
     * @throws MathIllegalArgumentException if the out-of-plane or in-plane system is exactly singular (a nearly
     *         singular one gives very large velocities)
     */
    public FieldLambertBoundaryVelocities<T> computeRendezVous(final TimeStampedFieldPVCoordinates<T> chaserPVTInitial,
                                                               final TimeStampedFieldPVCoordinates<T> chaserPVTFinal,
                                                               final LOF waypointsLof,
                                                               final FieldOrbit<T> targetOrbit) {
        // Shift the target orbit to the dates of both PVTs
        final FieldOrbit<T> initialTarget = shiftedTarget(targetOrbit, chaserPVTInitial.getDate());
        final FieldOrbit<T> finalTarget   = shiftedTarget(targetOrbit, chaserPVTFinal.getDate());

        // Convert input PVTs from the waypoints' LOF to the target's LVLH CCSDS LOF
        final TimeStampedFieldPVCoordinates<T> chaserPVTInitialLof =
                        toTargetLof(chaserPVTInitial, waypointsLof, initialTarget);
        final TimeStampedFieldPVCoordinates<T> chaserPVTFinalLof =
                        toTargetLof(chaserPVTFinal, waypointsLof, finalTarget);

        // Compute duration of the transfer from the initial and final states dates
        final T deltaT = chaserPVTFinalLof.getDate().durationFrom(chaserPVTInitialLof.getDate());

        final FieldKeplerianOrbit<T> initialTargetOrbit =
                        (FieldKeplerianOrbit<T>) OrbitParamsType.KEPLERIAN.convertType(initialTarget);
        final T initialTrueAnomaly = initialTargetOrbit.getTrueAnomaly();
        final FieldKeplerianOrbit<T> finalTargetOrbit =
                        (FieldKeplerianOrbit<T>) OrbitParamsType.KEPLERIAN.convertType(finalTarget);
        final T finalTrueAnomaly = finalTargetOrbit.getTrueAnomaly();

        final T e = finalTargetOrbit.getE();
        final T zero = e.getField().getZero();
        final T one = e.getField().getOne();

        // Compute the Yamanaka-Ankersen matrices for the desired final time t
        final FieldYamanakaAnkersenMatrices<T> yaMatrices =
                        (new FieldYamanakaAnkersenEquations<T>()).computeMatrices(deltaT, finalTargetOrbit.getA(), e,
                                                                                  initialTrueAnomaly, finalTrueAnomaly,
                                                                                  finalTargetOrbit.getMu());
        // Compute out of plane and in plane transfer matrices from Time to True Anomaly coordinates
        final T p = finalTargetOrbit.getA().multiply(finalTargetOrbit.getA().getField().getOne().subtract(e.pow(2)));
        final T k2 = finalTargetOrbit.getMu().divide(p.pow(3)).sqrt();

        // Intermediary quantities
        final FieldSinCos<T> sinCosNu  = FastMath.sinCos(finalTrueAnomaly);
        final FieldSinCos<T> sinCosNu0 = FastMath.sinCos(initialTrueAnomaly);

        final T rho = e.multiply(sinCosNu.cos()).add(1.);
        final T rho0 = e.multiply(sinCosNu0.cos()).add(1.);

        final T k2rho = k2.multiply(rho);
        final T k2rho0 = k2.multiply(rho0);

        final T k2esinNu = k2.multiply(e).multiply(sinCosNu.sin());

        final T esinNu0 = e.multiply(sinCosNu0.sin());

        // Compute outPlane transfer matrix for initialTrueAnomaly
        final T[][] outPlaneTransferMatrix = MathArrays.buildArray(e.getField(), 2, 2);
        outPlaneTransferMatrix[0][0] = rho0;
        outPlaneTransferMatrix[0][1] = zero;
        outPlaneTransferMatrix[1][0] = esinNu0.multiply(-1.);
        outPlaneTransferMatrix[1][1] = one.divide(k2rho0);

        // Compute outPlane inverse transfer matrix for finalTrueAnomaly
        final T[][] outPlaneInvTransferMatrix = MathArrays.buildArray(e.getField(), 2, 2);
        outPlaneInvTransferMatrix[0][0] = one.divide(rho);
        outPlaneInvTransferMatrix[0][1] = zero;
        outPlaneInvTransferMatrix[1][0] = k2esinNu;
        outPlaneInvTransferMatrix[1][1] = k2rho;

        // Compute inPlane transfer matrix for initialTrueAnomaly
        final T[][] inPlaneTransferMatrix = MathArrays.buildArray(e.getField(), 4, 4);
        inPlaneTransferMatrix[0][0] = rho0;
        inPlaneTransferMatrix[0][1] = zero;
        inPlaneTransferMatrix[0][2] = zero;
        inPlaneTransferMatrix[0][3] = zero;
        inPlaneTransferMatrix[1][0] = zero;
        inPlaneTransferMatrix[1][1] = rho0;
        inPlaneTransferMatrix[1][2] = zero;
        inPlaneTransferMatrix[1][3] = zero;
        inPlaneTransferMatrix[2][0] = esinNu0.multiply(-1.);
        inPlaneTransferMatrix[2][1] = zero;
        inPlaneTransferMatrix[2][2] = one.divide(k2rho0);
        inPlaneTransferMatrix[2][3] = zero;
        inPlaneTransferMatrix[3][0] = zero;
        inPlaneTransferMatrix[3][1] = esinNu0.multiply(-1.);
        inPlaneTransferMatrix[3][2] = zero;
        inPlaneTransferMatrix[3][3] = one.divide(k2rho0);

        // Compute inPlane inverse transfer matrix for finalTrueAnomaly
        final T[][] inPlaneInvTransferMatrix = MathArrays.buildArray(e.getField(), 4, 4);
        inPlaneInvTransferMatrix[0][0] = one.divide(rho);
        inPlaneInvTransferMatrix[0][1] = zero;
        inPlaneInvTransferMatrix[0][2] = zero;
        inPlaneInvTransferMatrix[0][3] = zero;
        inPlaneInvTransferMatrix[1][0] = zero;
        inPlaneInvTransferMatrix[1][1] = one.divide(rho);
        inPlaneInvTransferMatrix[1][2] = zero;
        inPlaneInvTransferMatrix[1][3] = zero;
        inPlaneInvTransferMatrix[2][0] = k2esinNu;
        inPlaneInvTransferMatrix[2][1] = zero;
        inPlaneInvTransferMatrix[2][2] = k2rho;
        inPlaneInvTransferMatrix[2][3] = zero;
        inPlaneInvTransferMatrix[3][0] = zero;
        inPlaneInvTransferMatrix[3][1] = k2esinNu;
        inPlaneInvTransferMatrix[3][2] = zero;
        inPlaneInvTransferMatrix[3][3] = k2rho;

        // Compute out of plane (y_axis) initial velocity required to reach desired final position at t = Δt.
        final T sinDeltaNu = finalTrueAnomaly.subtract(initialTrueAnomaly).sin();
        final T vy0 = k2rho0.multiply(rho.multiply(chaserPVTFinalLof.getPosition().getY())
                                         .subtract(finalTrueAnomaly.subtract(initialTrueAnomaly).cos()
                                                                   .add(e.multiply(sinCosNu.cos()))
                                                                   .multiply(chaserPVTInitialLof.getPosition()
                                                                                                .getY())))
                            .divide(sinDeltaNu);

        // Compute out of plane (y_axis) velocity at t = Δt on the transfer orbit.
        final T[] yCoordsPostManArray = MathArrays.buildArray(e.getField(), 2);
        yCoordsPostManArray[0] = chaserPVTInitialLof.getPosition().getY();
        yCoordsPostManArray[1] = vy0;
        final FieldVector<T> yCoordsPostMan = MatrixUtils.createFieldVector(yCoordsPostManArray);
        final T vyf = MatrixUtils.createFieldMatrix(outPlaneInvTransferMatrix).multiply(yaMatrices.getOutPlaneMatrix())
                                 .multiply(MatrixUtils.createFieldMatrix(outPlaneTransferMatrix))
                                 .operate(yCoordsPostMan).getEntry(1);

        // Compute in plane (x and z axis) initial velocities required to reach desired final position at t = Δt.
        final FieldMatrix<T> transferMatrix = MatrixUtils.createFieldMatrix(inPlaneInvTransferMatrix)
                                                         .multiply(yaMatrices.getInPlaneMatrix()
                                                                             .multiply(MatrixUtils.createFieldMatrix(
                                                                                             inPlaneTransferMatrix)));
        final T d11 = transferMatrix.getEntry(0, 0);
        final T d12 = transferMatrix.getEntry(0, 1);
        final T d13 = transferMatrix.getEntry(0, 2);
        final T d14 = transferMatrix.getEntry(0, 3);
        final T d21 = transferMatrix.getEntry(1, 0);
        final T d22 = transferMatrix.getEntry(1, 1);
        final T d23 = transferMatrix.getEntry(1, 2);
        final T d24 = transferMatrix.getEntry(1, 3);

        final T x0 = chaserPVTInitialLof.getPosition().getX();
        final T z0 = chaserPVTInitialLof.getPosition().getZ();
        final T xf = chaserPVTFinalLof.getPosition().getX();
        final T zf = chaserPVTFinalLof.getPosition().getZ();
        final T inPlaneDeterminant = d23.multiply(d14).subtract(d24.multiply(d13));

        // Check that the out-of-plane and in-plane systems are not singular
        if (sinDeltaNu.getReal() == 0. || inPlaneDeterminant.getReal() == 0.) {
            throw new MathIllegalArgumentException(LocalizedCoreFormats.SINGULAR_MATRIX);
        }
        final T vx0 = d14.multiply(zf).add(d24.multiply(d11).subtract(d21.multiply(d14)).multiply(x0)
                                              .add(d24.multiply(d12).subtract(d22.multiply(d14)).multiply(z0))
                                              .subtract(d24.multiply(xf)))
                         .divide(inPlaneDeterminant);
        final T vz0 = d23.multiply(xf).subtract(d13.multiply(zf))
                         .add(d13.multiply(d21).subtract(d11.multiply(d23)).multiply(x0))
                         .add(d13.multiply(d22).subtract(d12.multiply(d23)).multiply(z0))
                         .divide(inPlaneDeterminant);

        // Compute in plane (x and z axis) velocities at t = Δt on the transfer orbit.
        final T[] xzCoordsPostManArray = MathArrays.buildArray(e.getField(), 4);
        xzCoordsPostManArray[0] = x0;
        xzCoordsPostManArray[1] = z0;
        xzCoordsPostManArray[2] = vx0;
        xzCoordsPostManArray[3] = vz0;
        final FieldVector<T> xzCoordsPostMan = MatrixUtils.createFieldVector(xzCoordsPostManArray);
        final T vxf = transferMatrix.operate(xzCoordsPostMan).getEntry(2);
        final T vzf = transferMatrix.operate(xzCoordsPostMan).getEntry(3);

        // Return boundary velocities of the transfer in target's LVLH CCSDS
        return new FieldLambertBoundaryVelocities<>(new FieldVector3D<>(vx0, vy0, vz0),
                                                    new FieldVector3D<>(vxf, vyf, vzf));
    }

    /**
     * Shifts the target orbit to a date, as {@link FieldOrbit#getPVCoordinates(FieldAbsoluteDate,
     * org.orekit.frames.Frame)} does.
     *
     * @param targetOrbit target orbit
     * @param date        date to shift to
     * @return target orbit at {@code date}
     */
    private FieldOrbit<T> shiftedTarget(final FieldOrbit<T> targetOrbit, final FieldAbsoluteDate<T> date) {
        final TimeOffset timeOffset =
                        date.toAbsoluteDate().accurateDurationFrom(targetOrbit.getDate().toAbsoluteDate());
        final T fieldShift = date.durationFrom(targetOrbit.getDate()).subtract(timeOffset.toDouble());
        return targetOrbit.shiftedBy(timeOffset).shiftedBy(fieldShift);
    }

    /**
     * Converts a PVT from a local orbital frame of the target to the target's LVLH_CCSDS local orbital frame.
     * <p>
     * Both frames are centered on the target, so the conversion is the identity if they are the same and a pure
     * rotation if they are both (or both not) quasi-inertial (see {@link LOF#transformFromLOF(LOF, FieldAbsoluteDate,
     * org.orekit.utils.FieldPVCoordinates)}).
     * </p>
     *
     * @param pvt           PVT expressed in {@code waypointsLof}
     * @param waypointsLof  local orbital frame in which {@code pvt} is expressed
     * @param shiftedTarget target orbit at the date of {@code pvt}
     * @return PVT expressed in the target's LVLH_CCSDS local orbital frame
     */
    private TimeStampedFieldPVCoordinates<T> toTargetLof(final TimeStampedFieldPVCoordinates<T> pvt,
                                                         final LOF waypointsLof, final FieldOrbit<T> shiftedTarget) {
        if (waypointsLof.equals(YamanakaAnkersenProvider.LOF_TYPE)) {
            return pvt;
        }
        return LOF.transformFromLOFInToLOFOut(waypointsLof, YamanakaAnkersenProvider.LOF_TYPE, pvt.getDate(),
                                              shiftedTarget.getPVCoordinates())
                  .transformPVCoordinates(pvt);
    }

}
