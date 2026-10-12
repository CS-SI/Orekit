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

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.hipparchus.analysis.differentiation.Derivative;
import org.hipparchus.analysis.differentiation.UnivariateDifferentiableFunction;
import org.hipparchus.analysis.solvers.NewtonRaphsonSolver;
import org.hipparchus.analysis.solvers.UnivariateDifferentiableSolver;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.util.FastMath;
import org.orekit.control.relative.theories.FieldRPOTheory;
import org.orekit.frames.LOFType;
import org.orekit.frames.LocalOrbitalFrame;
import org.orekit.orbits.FieldOrbit;
import org.orekit.propagation.relative.FieldTwoImpulseTransfer;
import org.orekit.propagation.relative.clohessywiltshire.FieldClohessyWiltshireEquations;
import org.orekit.propagation.relative.clohessywiltshire.FieldClohessyWiltshireMatrices;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the waypoints of a teardrop relative orbit around a target in a circular orbit.
 * <p>
 * The waypoints already embed the chaser's velocity after each maneuver (computed in closed-form with the
 * Clohessy-Wiltshire equations), so {@link #transfer(FieldRPOTheory, FieldOrbit)} is overridden to bypass the given
 * theory entirely.
 * </p>
 * <p>
 * See {@link TearDropRPO} for the non-field equivalent of this class.
 * </p>
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldTearDropRPO<T extends CalculusFieldElement<T>>
    implements
    FieldRPOType<T> {

    /**
     * Number of orbits to consider. Must be ≥ 1.
     */
    private final int numberOfOrbits;

    /**
     * Mean motion of the target orbit.
     */
    private final T targetMeanMotion;

    /**
     * Turn-around distance of the teardrop orbit. This is the "round" end of the orbit. Note that this distance is
     * signed : negative means below the target spacecraft (in between the planet and the target), while positive means
     * above the target (target is in between the chaser and the planet).
     */
    private final T turnAroundDistance;

    /**
     * Maneuver distance of the teardrop orbit. This is the "pointy" end of the orbit. Note that this distance is signed
     * : negative means below the target spacecraft (in between the planet and the target), while positive means above
     * the target (target is in between the chaser and the planet).
     */
    private final T maneuverDistance;

    /** Date of the first waypoint, which corresponds to the injection point. */
    private final FieldAbsoluteDate<T> injectionDate;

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
     * @param numberOfTearDrops Number of teardrop orbits to perform. Must be ≥ 1.
     * @param targetMeanMotion Target spacecraft's orbital mean motion, in rad/s.
     * @param turnAroundDistance Turn-around distance. This is the "round" end of the orbit. Note that this distance is
     *        signed : negative means below the target spacecraft (in between the planet and the
     *        target), while positive means above the target (target is in between the chaser and the
     *        planet).
     * @param maneuverDistance Maneuver distance of the teardrop orbit. This is the "pointy" end of the orbit. Note
     *        that this distance is signed : negative means below the target spacecraft (in between
     *        the planet and the target), while positive means above the target (target is in between
     *        the chaser and the planet).
     * @param injectionDate Date of the first waypoint, which corresponds to the injection point of the teardrop
     *        orbit.
     */
    public FieldTearDropRPO(final int numberOfTearDrops, final T targetMeanMotion, final T turnAroundDistance,
        final T maneuverDistance, final FieldAbsoluteDate<T> injectionDate) {
        this.numberOfOrbits = FastMath.max(1, numberOfTearDrops);
        this.targetMeanMotion = targetMeanMotion;
        this.turnAroundDistance = turnAroundDistance;
        this.maneuverDistance = maneuverDistance;
        this.injectionDate = injectionDate;
        this.solver = new NewtonRaphsonSolver();
        this.minValue = 1.e-12;
        // Computed after targetMeanMotion is assigned, since
        // getTargetKeplerianPeriod() depends on it.
        this.maxValue = getTargetKeplerianPeriod().getReal();
        this.startValue = 1.;
        this.maxEval = 1000;
    }

    /**
     * Creates a new teardrop relative orbit calculator, with a custom solver used to find the relative orbit's period
     * in {@link #computeRelativeOrbitalPeriod()}.
     *
     * @param numberOfTearDrops Number of teardrop orbits to perform. Must be ≥ 1.
     * @param targetMeanMotion Target spacecraft's orbital mean motion, in rad/s.
     * @param turnAroundDistance Turn-around distance. This is the "round" end of the orbit. Note that this distance is
     *        signed : negative means below the target spacecraft (in between the planet and the
     *        target), while positive means above the target (target is in between the chaser and the
     *        planet).
     * @param maneuverDistance Maneuver distance of the teardrop orbit. This is the "pointy" end of the orbit. Note
     *        that this distance is signed : negative means below the target spacecraft (in between
     *        the planet and the target), while positive means above the target (target is in between
     *        the chaser and the planet).
     * @param injectionDate Date of the first waypoint, which corresponds to the injection point of the teardrop
     *        orbit.
     * @param solver solver used to find the relative orbit's period.
     * @param minValue lower bound of the search interval given to {@code solver}.
     * @param maxValue upper bound of the search interval given to {@code solver}.
     * @param startValue initial guess given to {@code solver}.
     * @param maxEval maximum number of evaluations allowed to {@code solver}.
     */
    public FieldTearDropRPO(final int numberOfTearDrops, final T targetMeanMotion, final T turnAroundDistance,
        final T maneuverDistance, final FieldAbsoluteDate<T> injectionDate, final UnivariateDifferentiableSolver solver,
        final double minValue, final double maxValue, final double startValue, final int maxEval) {
        this.numberOfOrbits = FastMath.max(1, numberOfTearDrops);
        this.targetMeanMotion = targetMeanMotion;
        this.turnAroundDistance = turnAroundDistance;
        this.maneuverDistance = maneuverDistance;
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
    public T computeRelativeOrbitalPeriod() {
        // Solve the Clohessy-Wiltshire equations to acquire the value of the
        // time so that the Y coordinate is zero while the X coordinate is
        // maneuverDistance
        // The function looks like a tangent function with f(0) -> -∞ and
        // f(orbital period) -> +∞.
        // It happens that it has exactly one root in t ∈ ]0 ; orbital period[,
        // and a mirrored root in t ∈ ]-orbital period ; 0[.
        // If the solver jumps to the negative side, the root can still be used.
        return targetMeanMotion.getField().getOne().multiply(2.0 *
            FastMath.abs(solver.solve(maxEval, new yEquation(targetMeanMotion, maneuverDistance, turnAroundDistance),
                minValue, maxValue, startValue)));
    }

    /**
     * Returns a new instance, identical to this one except for the solver used to find the relative orbit's period.
     *
     * @param newSolver solver used to find the relative orbit's period.
     * @return a new instance with the updated solver.
     */
    public FieldTearDropRPO<T> withSolver(final UnivariateDifferentiableSolver newSolver) {
        return new FieldTearDropRPO<>(
            numberOfOrbits,
            targetMeanMotion,
            turnAroundDistance,
            maneuverDistance,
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
    public FieldTearDropRPO<T> withMinValue(final double newMinValue) {
        return new FieldTearDropRPO<>(
            numberOfOrbits,
            targetMeanMotion,
            turnAroundDistance,
            maneuverDistance,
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
    public FieldTearDropRPO<T> withMaxValue(final double newMaxValue) {
        return new FieldTearDropRPO<>(
            numberOfOrbits,
            targetMeanMotion,
            turnAroundDistance,
            maneuverDistance,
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
    public FieldTearDropRPO<T> withMaxEval(final int newMaxEval) {
        return new FieldTearDropRPO<>(
            numberOfOrbits,
            targetMeanMotion,
            turnAroundDistance,
            maneuverDistance,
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
    public FieldTearDropRPO<T> withStartValue(final double newStartValue) {
        return new FieldTearDropRPO<>(
            numberOfOrbits,
            targetMeanMotion,
            turnAroundDistance,
            maneuverDistance,
            injectionDate,
            solver,
            minValue,
            maxValue,
            newStartValue,
            maxEval);
    }

    /**
     * Equation to solve to find the relative orbital period.
     * <p>
     * Here the "value(double)" method may lose the "fielded" part of the computation. This is done so as Hipparchus
     * does not have fielded version of UnivariateDifferentiableFunction.
     * </p>
     */
    private class yEquation
        implements
        UnivariateDifferentiableFunction {

        /**
         * targetMeanMotion to compute tearDrop relative Orbital Period.
         */
        private final T targetMeanMotion;

        /**
         * maneuverDistance to compute tearDrop relative Orbital Period.
         */
        private final T maneuverDistance;

        /**
         * turnAroundDistance to compute tearDrop relative Orbital Period.
         */
        private final T turnAroundDistance;

        private yEquation(final T targetMeanMotion, final T maneuverDistance, final T turnAroundDistance) {
            this.targetMeanMotion = targetMeanMotion;
            this.maneuverDistance = maneuverDistance;
            this.turnAroundDistance = turnAroundDistance;
        }

        public double value(final double t) {
            final double maneuverDistanceReal = maneuverDistance.getReal();
            final double targetMeanMotionReal = targetMeanMotion.getReal();
            final double turnAroundDistanceReal = turnAroundDistance.getReal();
            return (3 * maneuverDistanceReal * targetMeanMotionReal * t -
                3 * targetMeanMotionReal * t * turnAroundDistanceReal * FastMath.cos(targetMeanMotionReal * t) -
                4 * (maneuverDistanceReal - turnAroundDistanceReal) * FastMath.sin(targetMeanMotionReal * t)) /
                (2. * (-1 + FastMath.cos(targetMeanMotionReal * t)));
        }

        public <M extends Derivative<M>> M value(final M t) {
            final double maneuverDistanceReal = maneuverDistance.getReal();
            final double targetMeanMotionReal = targetMeanMotion.getReal();
            final double turnAroundDistanceReal = turnAroundDistance.getReal();
            return (t.multiply(3 * maneuverDistanceReal * targetMeanMotionReal)
                .subtract(t.multiply(3 * targetMeanMotionReal * turnAroundDistanceReal)
                    .multiply(t.multiply(targetMeanMotionReal).cos()))
                .subtract(t.multiply(targetMeanMotionReal).sin()
                    .multiply(4 * (maneuverDistanceReal - turnAroundDistanceReal))))
                        .divide(t.multiply(targetMeanMotionReal).cos().add(-1).multiply(2));

        }
    }

    /**
     * Computes and returns the target's Keplerian period, in seconds.
     *
     * @return The target's Keplerian period, in seconds.
     */
    private T getTargetKeplerianPeriod() {
        final T pi = targetMeanMotion.getPi();
        return pi.multiply(2).divide(targetMeanMotion);
    }

    /**
     * Computes the waypoints of the teardrop relative orbit in QSW Local Orbital Frame to use them with
     * Clohessy-Wiltshire maneuvers.
     * <p>
     * The injection point is the turn-around point of the teardrop (the round end).
     * </p>
     * <p>
     * All maneuvers happen at the pointy end of the teardrop.
     * </p>
     *
     * @return List of waypoints in time. Date, position, and velocity are non-zero.
     */
    @Override
    public List<TimeStampedFieldPVCoordinates<T>> waypoints() {
        final Field<T> field = injectionDate.getField();
        // Define start and end points of the first arc (from turn-around to
        // maneuver point)
        final FieldVector3D<T> posTurnAround =
            new FieldVector3D<>(turnAroundDistance, field.getZero(), field.getZero());

        // Compute the relative orbit's period
        final T halfRelativePeriod = computeRelativeOrbitalPeriod().divide(2.0);

        // Compute the norm of Y-axis aligned initial velocity v0 to reach the
        // desired target X value at a given time using the Clohessy-Wiltshire
        // equations
        final T v0Xtgt =
            targetMeanMotion
                .multiply(maneuverDistance
                    .add(turnAroundDistance.multiply(3).multiply(targetMeanMotion.multiply(halfRelativePeriod).cos()))
                    .subtract(turnAroundDistance.multiply(4)))
                .divide(targetMeanMotion.multiply(halfRelativePeriod).cos().subtract(1).multiply(2));

        final TimeStampedFieldPVCoordinates<T> pvtInjection =
            new TimeStampedFieldPVCoordinates<>(
                injectionDate,
                new FieldPVCoordinates<>(
                    posTurnAround,
                    new FieldVector3D<>(field.getZero(), v0Xtgt.negate(), field.getZero())));

        // Propagate chaser motion using Clohessy-Wiltshire equations and
        // initial conditions for t = halfRelativePeriod
        final FieldClohessyWiltshireMatrices<T> cwMatrices =
            (new FieldClohessyWiltshireEquations<T>()).computeMatrices(halfRelativePeriod, targetMeanMotion);
        final TimeStampedFieldPVCoordinates<T> pvtBeforeMan = cwMatrices.transform(pvtInjection);

        // Compute the PVT at maneuver point after the maneuver : same velocity
        // along the Y axis, but reversed velocity along the X axis. The Z
        // velocity is zero for a circular Keplerian orbit (Clohessy-Wiltshire
        // theory).
        final TimeStampedFieldPVCoordinates<T> pvtAfterMan =
            new TimeStampedFieldPVCoordinates<>(
                pvtBeforeMan.getDate(),
                new FieldPVCoordinates<>(
                    pvtBeforeMan.getPosition(),
                    new FieldVector3D<>(
                        pvtBeforeMan.getVelocity().getX().negate(),
                        pvtBeforeMan.getVelocity().getY(),
                        pvtBeforeMan.getVelocity().getZ())));

        // Generate waypoints for each maneuver with the correct post-maneuver
        // velocity
        final List<TimeStampedFieldPVCoordinates<T>> waypoints = new ArrayList<>();
        waypoints.add(pvtInjection);

        // Add one extra waypoint (on top of the one needed per teardrop bounce)
        // so that the last bounce maneuver can be connected to a "next"
        // waypoint by computeTransfers, just like every other one.
        for (int orbitNumber = 0; orbitNumber < numberOfOrbits + 2; orbitNumber++) {
            waypoints.add(new TimeStampedFieldPVCoordinates<>(
                pvtInjection.getDate().shiftedBy(halfRelativePeriod.multiply((2 * orbitNumber) + 1)),
                new FieldPVCoordinates<>(pvtAfterMan.getPosition(), pvtAfterMan.getVelocity())));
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
    public List<FieldTwoImpulseTransfer<T>> transfer(final FieldRPOTheory<T> theory, final FieldOrbit<T> targetOrbit) {
        final List<TimeStampedFieldPVCoordinates<T>> waypoints = waypoints();
        final LocalOrbitalFrame targetLof =
            new LocalOrbitalFrame(targetOrbit.getFrame(), LOFType.QSW, targetOrbit.toOrbit(), LOFType.QSW.getName());

        final List<FieldTwoImpulseTransfer<T>> transfers = new ArrayList<>();
        for (int i = 0; i < waypoints.size() - 1; i++) {
            final TimeStampedFieldPVCoordinates<T> current = waypoints.get(i);
            final TimeStampedFieldPVCoordinates<T> next = waypoints.get(i + 1);

            // Velocity after the maneuver at the current waypoint is already
            // embedded in the waypoint itself.
            final TimeStampedFieldPVCoordinates<T> pvt1AfterMan =
                new TimeStampedFieldPVCoordinates<>(
                    current.getDate(),
                    new FieldPVCoordinates<>(current.getPosition(), current.getVelocity()));

            // Velocity arriving at the next waypoint, before its own bounce
            // maneuver : the bounce only reverses the radial (X) component of
            // the velocity, so the incoming velocity is the mirror image of
            // the embedded (post-maneuver) one.
            final FieldVector3D<T> nextVelocity = next.getVelocity();
            final FieldVector3D<T> velocityBeforeNextManeuver =
                new FieldVector3D<>(nextVelocity.getX().negate(), nextVelocity.getY(), nextVelocity.getZ());
            final TimeStampedFieldPVCoordinates<T> pvt2BeforeMan =
                new TimeStampedFieldPVCoordinates<>(
                    next.getDate(),
                    new FieldPVCoordinates<>(next.getPosition(), velocityBeforeNextManeuver));

            transfers.add(new FieldTwoImpulseTransfer<>(
                pvt1AfterMan,
                pvt2BeforeMan,
                FieldVector3D.getZero(field()),
                FieldVector3D.getZero(field()),
                targetLof));
        }
        return transfers;
    }

    /**
     * Returns the field of the quantities manipulated by this instance.
     *
     * @return the field of {@link #targetMeanMotion}.
     */
    private Field<T> field() {
        return targetMeanMotion.getField();
    }

}
