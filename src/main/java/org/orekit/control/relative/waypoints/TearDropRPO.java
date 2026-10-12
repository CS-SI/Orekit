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

import org.hipparchus.analysis.differentiation.Derivative;
import org.hipparchus.analysis.differentiation.UnivariateDifferentiableFunction;
import org.hipparchus.analysis.solvers.NewtonRaphsonSolver;
import org.hipparchus.analysis.solvers.UnivariateDifferentiableSolver;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.orekit.control.relative.theories.RPOTheory;
import org.orekit.frames.LOFType;
import org.orekit.frames.LocalOrbitalFrame;
import org.orekit.orbits.Orbit;
import org.orekit.propagation.relative.TwoImpulseTransfer;
import org.orekit.propagation.relative.clohessywiltshire.ClohessyWiltshireEquations;
import org.orekit.propagation.relative.clohessywiltshire.ClohessyWiltshireMatrices;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the waypoints of a teardrop relative orbit around a target in a circular orbit.
 * <p>
 * The waypoints already embed the chaser's velocity after each maneuver (computed in closed-form with the
 * Clohessy-Wiltshire equations), so {@link #transfer(RPOTheory, Orbit)} is overridden to bypass the given theory
 * entirely.
 * </p>
 * <p>
 * See {@link FieldTearDropRPO} for the field equivalent of this class.
 * </p>
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class TearDropRPO
    implements
    RPOType {

    /**
     * Number of orbits to consider. Must be ≥ 1.
     */
    private final int numberOfOrbits;

    /**
     * Mean motion of the target orbit.
     */
    private final double targetMeanMotion;

    /**
     * Turn-around distance of the teardrop orbit. This is the "round" end of the orbit. Note that this distance is
     * signed : negative means below the target spacecraft (in between the planet and the target), while positive means
     * above the target (target is in between the chaser and the planet).
     */
    private final double turnAroundDistance;

    /**
     * Maneuver distance of the teardrop orbit. This is the "pointy" end of the orbit. Note that this distance is signed
     * : negative means below the target spacecraft (in between the planet and the target), while positive means above
     * the target (target is in between the chaser and the planet).
     */
    private final double maneuverDistance;

    /** Date of the first waypoint, which corresponds to the injection point. */
    private final AbsoluteDate injectionDate;

    /** Maximum number of evaluations allowed to {@link #solver}. */
    private final int maxEval;

    /**
     * Solver used to find the relative orbit's period in {@link #computeRelativeOrbitalPeriod()}.
     */
    private final UnivariateDifferentiableSolver solver;

    /** Lower bound of the search interval given to {@link #solver}. */
    private final double minValue;

    /** Upper bound of the search interval given to {@link #solver}. */
    private final double maxValue;

    /** Initial guess given to {@link #solver}. */
    private final double startValue;

    /**
     * Creates a new teardrop relative orbit calculator, using a default {@link NewtonRaphsonSolver} searching in
     * {@code ]0 ; targetKeplerianPeriod]} with an initial guess of 1 second and at most 1000 evaluations.
     *
     * @param targetMeanMotion Target spacecraft's orbital mean motion, in rad/s.
     * @param turnAroundDistance Turn-around distance. This is the "round" end of the orbit. Note that this distance is
     *        signed : negative means below the target spacecraft (in between the planet and the
     *        target), while positive means above the target (target is in between the chaser and the
     *        planet).
     * @param maneuverDistance Maneuver distance of the teardrop orbit. This is the "pointy" end of the orbit. Note
     *        that this distance is signed : negative means below the target spacecraft (in between
     *        the planet and the target), while positive means above the target (target is in between
     *        the chaser and the planet).
     * @param numberOfTearDrops Number of teardrop orbits to perform. Must be ≥ 1.
     * @param injectionDate Date of the first waypoint, which corresponds to the injection point of the teardrop
     *        orbit.
     */
    public TearDropRPO(final double targetMeanMotion, final double turnAroundDistance, final double maneuverDistance,
        final int numberOfTearDrops, final AbsoluteDate injectionDate) {
        this.targetMeanMotion = targetMeanMotion;
        this.turnAroundDistance = turnAroundDistance;
        this.maneuverDistance = maneuverDistance;
        this.numberOfOrbits = FastMath.max(1, numberOfTearDrops); // Ensure that
        // the number
        // of orbits
        // is ≥ 1.
        this.injectionDate = injectionDate;
        this.solver = new NewtonRaphsonSolver();
        this.minValue = 1.e-12;
        // Computed after targetMeanMotion is assigned, since
        // getTargetKeplerianPeriod() depends on it.
        this.maxValue = getTargetKeplerianPeriod();
        this.startValue = 1.;
        this.maxEval = 1000;
    }

    /**
     * Creates a new teardrop relative orbit calculator, with a custom solver used to find the relative orbit's period
     * in {@link #computeRelativeOrbitalPeriod()}.
     *
     * @param targetMeanMotion Target spacecraft's orbital mean motion, in rad/s.
     * @param turnAroundDistance Turn-around distance. This is the "round" end of the orbit. Note that this distance is
     *        signed : negative means below the target spacecraft (in between the planet and the
     *        target), while positive means above the target (target is in between the chaser and the
     *        planet).
     * @param maneuverDistance Maneuver distance of the teardrop orbit. This is the "pointy" end of the orbit. Note
     *        that this distance is signed : negative means below the target spacecraft (in between
     *        the planet and the target), while positive means above the target (target is in between
     *        the chaser and the planet).
     * @param numberOfTearDrops Number of teardrop orbits to perform. Must be ≥ 1.
     * @param injectionDate Date of the first waypoint, which corresponds to the injection point of the teardrop
     *        orbit.
     * @param solver solver used to find the relative orbit's period.
     * @param minValue lower bound of the search interval given to {@code solver}.
     * @param maxValue upper bound of the search interval given to {@code solver}.
     * @param startValue initial guess given to {@code solver}.
     * @param maxEval maximum number of evaluations allowed to {@code solver}.
     */
    public TearDropRPO(final double targetMeanMotion, final double turnAroundDistance, final double maneuverDistance,
        final int numberOfTearDrops, final AbsoluteDate injectionDate, final UnivariateDifferentiableSolver solver,
        final double minValue, final double maxValue, final double startValue, final int maxEval) {
        this.targetMeanMotion = targetMeanMotion;
        this.turnAroundDistance = turnAroundDistance;
        this.maneuverDistance = maneuverDistance;
        this.numberOfOrbits = FastMath.max(1, numberOfTearDrops); // Ensure that
        // the number
        // of orbits
        // is ≥ 1.
        this.injectionDate = injectionDate;
        this.solver = solver;
        this.minValue = minValue;
        this.maxValue = maxValue;
        this.startValue = startValue;
        this.maxEval = maxEval;
    }

    /**
     * Computes the relative orbit's period. Depends on the target's orbital pulsation and the geometry of the teardrop
     * relative orbit.
     *
     * @return Period of the relative orbit, in seconds.
     */
    public double computeRelativeOrbitalPeriod() {
        // Solve the Clohessy-Wiltshire equations to acquire the value of the
        // time so that the Y coordinate is zero while the X coordinate is
        // maneuverDistance
        // The function looks like a tangent function with f(0) -> -∞ and
        // f(orbital period) -> +∞.
        // It happens that it has exactly one root in t ∈ ]0 ; orbital period[,
        // and a mirrored root in t ∈ ]-orbital period ; 0[.
        // If the solver jumps to the negative side, the root can still be used.
        return 2.0 *
            FastMath.abs(solver.solve(maxEval, new yEquation(targetMeanMotion, maneuverDistance, turnAroundDistance),
                minValue, maxValue, startValue));
    }

    /**
     * Returns a new instance, identical to this one except for the solver used to find the relative orbit's period.
     *
     * @param newSolver solver used to find the relative orbit's period.
     * @return a new instance with the updated solver.
     */
    public TearDropRPO withSolver(final UnivariateDifferentiableSolver newSolver) {
        return new TearDropRPO(
            targetMeanMotion,
            turnAroundDistance,
            maneuverDistance,
            numberOfOrbits,
            injectionDate,
            newSolver,
            minValue,
            maxValue,
            startValue,
            maxEval);

    }

    /**
     * Returns a new instance, identical to this one except for the lower bound of the solver's search interval.
     *
     * @param newMinValue lower bound of the solver's search interval.
     * @return a new instance with the updated lower bound.
     */
    public TearDropRPO withMinValue(final double newMinValue) {
        return new TearDropRPO(
            targetMeanMotion,
            turnAroundDistance,
            maneuverDistance,
            numberOfOrbits,
            injectionDate,
            solver,
            newMinValue,
            maxValue,
            startValue,
            maxEval);
    }

    /**
     * Returns a new instance, identical to this one except for the upper bound of the solver's search interval.
     *
     * @param newMaxValue upper bound of the solver's search interval.
     * @return a new instance with the updated upper bound.
     */
    public TearDropRPO withMaxValue(final double newMaxValue) {
        return new TearDropRPO(
            targetMeanMotion,
            turnAroundDistance,
            maneuverDistance,
            numberOfOrbits,
            injectionDate,
            solver,
            minValue,
            newMaxValue,
            startValue,
            maxEval);
    }

    /**
     * Returns a new instance, identical to this one except for the maximum number of evaluations allowed to the
     * solver.
     *
     * @param newMaxEval maximum number of evaluations allowed to the solver.
     * @return a new instance with the updated maximum number of evaluations.
     */
    public TearDropRPO withMaxEval(final int newMaxEval) {
        return new TearDropRPO(
            targetMeanMotion,
            turnAroundDistance,
            maneuverDistance,
            numberOfOrbits,
            injectionDate,
            solver,
            minValue,
            maxValue,
            startValue,
            newMaxEval);
    }

    /**
     * Returns a new instance, identical to this one except for the solver's initial guess.
     *
     * @param newStartValue initial guess given to the solver.
     * @return a new instance with the updated initial guess.
     */
    public TearDropRPO withStartValue(final double newStartValue) {
        return new TearDropRPO(
            targetMeanMotion,
            turnAroundDistance,
            maneuverDistance,
            numberOfOrbits,
            injectionDate,
            solver,
            minValue,
            maxValue,
            newStartValue,
            maxEval);
    }

    /**
     * Equation to solve to find the relative orbital period.
     *
     * @param targetMeanMotion targetMeanMotion to compute tearDrop relative Orbital Period.
     * @param maneuverDistance maneuverDistance to compute tearDrop relative Orbital Period.
     * @param turnAroundDistance turnAroundDistance to compute tearDrop relative Orbital Period.
     */
    private record yEquation(double targetMeanMotion, double maneuverDistance, double turnAroundDistance)
        implements
        UnivariateDifferentiableFunction {

        public double value(final double t) {
            return (3 * maneuverDistance * targetMeanMotion * t -
                3 * targetMeanMotion * t * turnAroundDistance * FastMath.cos(targetMeanMotion * t) -
                4 * (maneuverDistance - turnAroundDistance) * FastMath.sin(targetMeanMotion * t)) /
                (2. * (-1 + FastMath.cos(targetMeanMotion * t)));
        }

        public <T extends Derivative<T>> T value(final T t) {
            return (t.multiply(3 * maneuverDistance * targetMeanMotion)
                .subtract(
                    t.multiply(3 * targetMeanMotion * turnAroundDistance).multiply(t.multiply(targetMeanMotion).cos()))
                .subtract(t.multiply(targetMeanMotion).sin().multiply(4 * (maneuverDistance - turnAroundDistance))))
                    .divide(t.multiply(targetMeanMotion).cos().add(-1).multiply(2));
        }
    }

    /**
     * Computes and returns the target's Keplerian period, in seconds.
     *
     * @return The target's Keplerian period, in seconds.
     */
    private double getTargetKeplerianPeriod() {
        return 2 * FastMath.PI / targetMeanMotion;
    }

    @Override
    public List<TimeStampedPVCoordinates> waypoints() {
        // Define start and end points of the first arc (from turn-around to
        // maneuver point)
        final Vector3D posTurnAround = new Vector3D(turnAroundDistance, 0.0, 0.0);

        // Compute the relative orbit's period
        final double halfRelativePeriod = computeRelativeOrbitalPeriod() / 2.0;

        // Compute the norm of Y-axis aligned initial velocity v0 to reach the
        // desired target X value at a given time using the Clohessy-Wiltshire
        // equations
        final double v0Xtgt =
            targetMeanMotion *
                (maneuverDistance +
                    3 * turnAroundDistance * FastMath.cos(targetMeanMotion * halfRelativePeriod) -
                    4 * turnAroundDistance) /
                (2 * (FastMath.cos(targetMeanMotion * halfRelativePeriod) - 1));

        final TimeStampedPVCoordinates pvtInjection =
            new TimeStampedPVCoordinates(injectionDate, posTurnAround, new Vector3D(0.0, -v0Xtgt, 0.0));

        // Propagate chaser motion using Clohessy-Wiltshire equations and
        // initial conditions for t = halfRelativePeriod
        final ClohessyWiltshireMatrices cwMatrices =
            ClohessyWiltshireEquations.computeMatrices(halfRelativePeriod, targetMeanMotion);
        final TimeStampedPVCoordinates pvtBeforeMan = cwMatrices.transform(pvtInjection);

        // Compute the PVT at maneuver point after the maneuver : same velocity
        // along the Y axis, but reversed velocity along the X axis. The Z
        // velocity is zero for a circular Keplerian orbit (Clohessy-Wiltshire
        // theory).
        final TimeStampedPVCoordinates pvtAfterMan =
            new TimeStampedPVCoordinates(
                pvtBeforeMan.getDate(),
                pvtBeforeMan.getPosition(),
                new Vector3D(
                    -pvtBeforeMan.getVelocity().getX(),
                    pvtBeforeMan.getVelocity().getY(),
                    pvtBeforeMan.getVelocity().getZ()));

        // Generate waypoints for each maneuver with the correct post-maneuver
        // velocity
        final List<TimeStampedPVCoordinates> waypoints = new ArrayList<>();
        waypoints.add(pvtInjection);

        // Add one extra waypoint (on top of the one needed per teardrop bounce)
        // so that the last bounce
        // maneuver can be connected to a "next" waypoint by computeTransfers,
        // just like every other one.
        for (int orbitNumber = 0; orbitNumber < numberOfOrbits + 2; orbitNumber++) {
            waypoints.add(new TimeStampedPVCoordinates(
                pvtInjection.getDate().shiftedBy(((2 * orbitNumber) + 1) * halfRelativePeriod),
                pvtAfterMan.getPosition(),
                pvtAfterMan.getVelocity()));
        }

        return waypoints;
    }

    /**
     * {@inheritDoc}
     * <p>
     * The teardrop waypoints already embed the chaser's velocity right after each maneuver (and, by symmetry of the
     * bounce at the "pointy" end, right before it as well), so the given {@code theory} and {@code targetOrbit} are
     * ignored : the two-impulse transfers are built directly from the waypoints.
     * </p>
     */
    @Override
    public List<TwoImpulseTransfer> transfer(final RPOTheory theory, final Orbit targetOrbit) {
        final List<TimeStampedPVCoordinates> waypoints = waypoints();
        final LocalOrbitalFrame targetLof =
            new LocalOrbitalFrame(targetOrbit.getFrame(), LOFType.QSW, targetOrbit, LOFType.QSW.getName());

        final List<TwoImpulseTransfer> transfers = new ArrayList<>();
        for (int i = 0; i < waypoints.size() - 1; i++) {
            final TimeStampedPVCoordinates current = waypoints.get(i);
            final TimeStampedPVCoordinates next = waypoints.get(i + 1);

            // Velocity after the maneuver at the current waypoint is already
            // embedded in the waypoint itself.
            final TimeStampedPVCoordinates pvt1AfterMan =
                new TimeStampedPVCoordinates(current.getDate(), current.getPosition(), current.getVelocity());

            // Velocity arriving at the next waypoint, before its own bounce
            // maneuver : the bounce only reverses
            // the radial (X) component of the velocity, so the incoming
            // velocity is the mirror image of the
            // embedded (post-maneuver) one.
            final Vector3D nextVelocity = next.getVelocity();
            final Vector3D velocityBeforeNextManeuver =
                new Vector3D(-nextVelocity.getX(), nextVelocity.getY(), nextVelocity.getZ());
            final TimeStampedPVCoordinates pvt2BeforeMan =
                new TimeStampedPVCoordinates(next.getDate(), next.getPosition(), velocityBeforeNextManeuver);

            transfers.add(new TwoImpulseTransfer(pvt1AfterMan, pvt2BeforeMan, Vector3D.ZERO, Vector3D.ZERO, targetLof));
        }
        return transfers;
    }

}
