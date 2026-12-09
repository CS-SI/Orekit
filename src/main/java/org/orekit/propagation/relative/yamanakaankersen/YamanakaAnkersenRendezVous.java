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

import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.SinCos;
import org.orekit.control.heuristics.lambert.LambertBoundaryVelocities;
import org.orekit.frames.LOF;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.OrbitParamsType;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.TimeStampedPVCoordinates;

/**
 * <p>
 * This class implements the solution to the Yamanaka-Ankersen equations for a two-impulse rendez-vous as presented in
 * Ankersen thesis: "Guidance, Navigation, Control and Relative Dynamics for Spacecraft Proximity Maneuvers", Ph.D
 * Thesis, Finn Ankersen, 2010, chapter 4.6. The local orbital frame of the Yamanaka-Ankersen equations is LVLH_CCSDS.
 * </p>
 * <p>
 * For more general rendez-vous transfer orbit computations, see
 * {@link org.orekit.control.heuristics.lambert.LambertSolver LambertSolver}.
 * </p>
 *
 * @author Romain Cuvillon
 * @since 14.0
 */
public class YamanakaAnkersenRendezVous {

    /**
     * Private constructor to prevent instantiation.
     */
    private YamanakaAnkersenRendezVous() {
    }

    /**
     * Computes the boundary velocities of a two-impulse transfer between an initial and final positions using the Yamanaka-Ankersen closed-form
     * solution.
     * <p>
     * The target is assumed on a Keplerian elliptic orbit, given by {@code targetOrbit}, which may be dated at any
     * epoch. Everything the computation needs from the target at the date of each PVT comes from one Keplerian shift
     * of {@code targetOrbit} to that date (the same shift as {@link Orbit#getPVCoordinates(AbsoluteDate,
     * org.orekit.frames.Frame)}): its position-velocity, used to convert the PVT from {@code waypointsLof} to the
     * target's LVLH_CCSDS local orbital frame (identity if {@code waypointsLof} is LVLH_CCSDS), and its true anomaly.
     * The semi-major axis, eccentricity and gravitational parameter are taken from the orbit shifted to the final
     * date. The target's true anomaly change over the transfer must not be a multiple of π (the out-of-plane system
     * is then singular), which excludes in particular a zero duration, and the in-plane system must be invertible.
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
     *         the target's LVLH_CCSDS local orbital frame
     * @throws MathIllegalArgumentException if the out-of-plane or in-plane system is exactly singular (a nearly
     *         singular one gives very large velocities)
     */
    public static LambertBoundaryVelocities computeRendezVous(final TimeStampedPVCoordinates chaserPVTInitial,
                                                              final TimeStampedPVCoordinates chaserPVTFinal,
                                                              final LOF waypointsLof,
                                                              final Orbit targetOrbit) {
        // Shift the target orbit to the dates of both PVTs
        final Orbit initialTarget = shiftedTarget(targetOrbit, chaserPVTInitial.getDate());
        final Orbit finalTarget   = shiftedTarget(targetOrbit, chaserPVTFinal.getDate());

        // Convert input PVTs from the waypoints' LOF to the target's LVLH CCSDS LOF
        final TimeStampedPVCoordinates chaserPVTInitialLof = toTargetLof(chaserPVTInitial, waypointsLof, initialTarget);
        final TimeStampedPVCoordinates chaserPVTFinalLof   = toTargetLof(chaserPVTFinal, waypointsLof, finalTarget);

        // Compute duration of the transfer from the initial and final states dates
        final double deltaT = chaserPVTFinalLof.getDate().durationFrom(chaserPVTInitialLof.getDate());

        final KeplerianOrbit initialTargetOrbit = (KeplerianOrbit) OrbitParamsType.KEPLERIAN.convertType(initialTarget);
        final double initialTrueAnomaly = initialTargetOrbit.getTrueAnomaly();
        final KeplerianOrbit finalTargetOrbit = (KeplerianOrbit) OrbitParamsType.KEPLERIAN.convertType(finalTarget);
        final double finalTrueAnomaly = finalTargetOrbit.getTrueAnomaly();
        final double e = finalTargetOrbit.getE();

        // Compute the Yamanaka-Ankersen matrices for the desired final time t
        final YamanakaAnkersenMatrices yaMatrices =
            YamanakaAnkersenEquations.computeMatrices(deltaT, finalTargetOrbit.getA(), e, initialTrueAnomaly,
                finalTrueAnomaly, finalTargetOrbit.getMu());

        // Compute out of plane and in plane transfer matrices from Time to True Anomaly
        // coordinates
        // ------

        // Intermediary quantities
        final double p = finalTargetOrbit.getA() * (1 - e * e);
        final double k2 = FastMath.sqrt(finalTargetOrbit.getMu() / (p * p * p));

        final SinCos sinCosNu = FastMath.sinCos(finalTrueAnomaly);
        final SinCos sinCosNu0 = FastMath.sinCos(initialTrueAnomaly);

        final double rho = 1 + e * sinCosNu.cos();
        final double rho0 = 1 + e * sinCosNu0.cos();

        final double k2rho = k2 * rho;
        final double k2rho0 = k2 * rho0;

        final double k2esinNu = k2 * e * sinCosNu.sin();

        final double esinNu0 = e * sinCosNu0.sin();

        // Compute outPlane transfer matrix for initialTrueAnomaly
        final double[][] outPlaneTransferMatrix = {
            {
                rho0, 0.
            }, {
                -esinNu0, 1 / k2rho0
            }
        };

        // Compute outPlane inverse transfer matrix for finalTrueAnomaly
        final double[][] outPlaneInvTransferMatrix = {
            {
                1 / rho, 0
            }, {
                k2esinNu, k2rho
            }
        };

        // Compute inPlane transfer matrix for initialTrueAnomaly
        final double[][] inPlaneTransferMatrix = {
            {
                rho0, 0., 0., 0.
            }, {
                0., rho0, 0., 0.
            }, {
                -esinNu0, 0., 1 / k2rho0, 0.
            }, {
                0., -esinNu0, 0., 1 / k2rho0
            }
        };

        // Compute inPlane inverse transfer matrix for finalTrueAnomaly
        final double[][] inPlaneInvTransferMatrix = {
            {
                1 / rho, 0., 0., 0.
            }, {
                0., 1 / rho, 0., 0.
            }, {
                k2esinNu, 0., k2rho, 0.
            }, {
                0., k2esinNu, 0., k2rho
            }
        };

        // Compute out of plane (y_axis) initial velocity required to reach desired
        // final position at t = Δt.
        final double sinDeltaNu = FastMath.sin(finalTrueAnomaly - initialTrueAnomaly);
        final double vy0 =
            k2rho0 *
                (rho * chaserPVTFinalLof.getPosition().getY() -
                    (FastMath.cos(finalTrueAnomaly - initialTrueAnomaly) + e * sinCosNu.cos()) *
                        chaserPVTInitialLof.getPosition().getY()) /
                sinDeltaNu;

        // Compute out of plane (y_axis) velocity at t = Δt on the transfer orbit.
        final RealVector yCoordsPostMan = MatrixUtils.createRealVector(new double[] {
            chaserPVTInitialLof.getPosition().getY(), vy0
        });
        final double vyf =
            MatrixUtils.createRealMatrix(outPlaneInvTransferMatrix).multiply(yaMatrices.getOutPlaneMatrix())
                .multiply(MatrixUtils.createRealMatrix(outPlaneTransferMatrix)).operate(yCoordsPostMan).getEntry(1);

        // Compute in plane (x and z axis) initial velocities required to reach desired
        // final position at t = Δt.
        final RealMatrix transferMatrix =
            MatrixUtils.createRealMatrix(inPlaneInvTransferMatrix)
                .multiply(yaMatrices.getInPlaneMatrix().multiply(MatrixUtils.createRealMatrix(inPlaneTransferMatrix)));
        final double d11 = transferMatrix.getEntry(0, 0);
        final double d12 = transferMatrix.getEntry(0, 1);
        final double d13 = transferMatrix.getEntry(0, 2);
        final double d14 = transferMatrix.getEntry(0, 3);
        final double d21 = transferMatrix.getEntry(1, 0);
        final double d22 = transferMatrix.getEntry(1, 1);
        final double d23 = transferMatrix.getEntry(1, 2);
        final double d24 = transferMatrix.getEntry(1, 3);

        final double x0 = chaserPVTInitialLof.getPosition().getX();
        final double z0 = chaserPVTInitialLof.getPosition().getZ();
        final double xf = chaserPVTFinalLof.getPosition().getX();
        final double zf = chaserPVTFinalLof.getPosition().getZ();
        final double inPlaneDeterminant = d23 * d14 - d24 * d13;

        // Check that the out-of-plane and in-plane systems are not singular
        if (sinDeltaNu == 0. || inPlaneDeterminant == 0.) {
            throw new MathIllegalArgumentException(LocalizedCoreFormats.SINGULAR_MATRIX);
        }
        final double vx0 =
            (d14 * zf + (d24 * d11 - d21 * d14) * x0 + (d24 * d12 - d22 * d14) * z0 - d24 * xf) / inPlaneDeterminant;
        final double vz0 =
            (d23 * xf - d13 * zf + (d13 * d21 - d11 * d23) * x0 + (d13 * d22 - d12 * d23) * z0) / inPlaneDeterminant;

        // Compute in plane (x and z axis) velocities at t = Δt on the transfer orbit.
        final RealVector xzCoordsPostMan = MatrixUtils.createRealVector(new double[] {
            x0, z0, vx0, vz0
        });
        final double vxf = transferMatrix.operate(xzCoordsPostMan).getEntry(2);
        final double vzf = transferMatrix.operate(xzCoordsPostMan).getEntry(3);

        // Return boundary velocities of the transfer in target's LVLH CCSDS
        return new LambertBoundaryVelocities(new Vector3D(vx0, vy0, vz0), new Vector3D(vxf, vyf, vzf));
    }

    /**
     * Shifts the target orbit to a date, as {@link Orbit#getPVCoordinates(AbsoluteDate, org.orekit.frames.Frame)}
     * does.
     *
     * @param targetOrbit target orbit
     * @param date        date to shift to
     * @return target orbit at {@code date}
     */
    private static Orbit shiftedTarget(final Orbit targetOrbit, final AbsoluteDate date) {
        return targetOrbit.shiftedBy(date.accurateDurationFrom(targetOrbit.getDate()));
    }

    /**
     * Converts a PVT from a local orbital frame of the target to the target's LVLH_CCSDS local orbital frame.
     * <p>
     * Both frames are centered on the target, so the conversion is the identity if they are the same.
     * </p>
     *
     * @param pvt           PVT expressed in {@code waypointsLof}
     * @param waypointsLof  local orbital frame in which {@code pvt} is expressed
     * @param shiftedTarget target orbit at the date of {@code pvt}
     * @return PVT expressed in the target's LVLH_CCSDS local orbital frame
     */
    private static TimeStampedPVCoordinates toTargetLof(final TimeStampedPVCoordinates pvt, final LOF waypointsLof,
                                                        final Orbit shiftedTarget) {
        if (waypointsLof.equals(YamanakaAnkersenProvider.LOF_TYPE)) {
            return pvt;
        }
        return LOF.transformFromLOFInToLOFOut(waypointsLof, YamanakaAnkersenProvider.LOF_TYPE, pvt.getDate(),
                                              shiftedTarget.getPVCoordinates())
                  .transformPVCoordinates(pvt);
    }
}
