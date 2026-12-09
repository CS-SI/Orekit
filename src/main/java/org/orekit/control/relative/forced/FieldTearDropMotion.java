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
package org.orekit.control.relative.forced;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.util.FastMath;
import org.orekit.frames.LOFType;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the waypoints of a teardrop relative orbit around a target in a circular orbit.
 * <p>
 * The native local orbital frame of this motion is always {@link LOFType#QSW QSW}: the turn-around and maneuver
 * distances are radial (along +I). {@link #waypoints()} are expressed in QSW; use
 * {@link #waypoints(org.orekit.frames.LOF, org.orekit.orbits.FieldOrbit) waypoints(LOF, FieldOrbit)} to retrieve
 * them in another local orbital frame. The waypoints are all located at the maneuver point and spaced in time by the duration of one teardrop motion. Their velocity
 * is not computed here.
 * </p>
 * <p>
 * See {@link TearDropMotion} for the non-field equivalent of this class.
 * </p>
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldTearDropMotion<T extends CalculusFieldElement<T>> extends FieldAbstractForcedMotion<T> {

    /** Number of teardrop orbits to consider (at least 1). */
    private final int numberOfOrbits;

    /** Mean motion of the target orbit, in rad/s. */
    private final T targetMeanMotion;

    /**
     * Turn-around distance of the teardrop orbit. This is the "round" end of the orbit. This distance is signed :
     * negative means below the target spacecraft, positive means above it.
     */
    private final T turnAroundDistance;

    /**
     * Maneuver distance of the teardrop orbit. This is the "pointy" end of the orbit. This distance is signed :
     * negative means below the target spacecraft, positive means above it.
     */
    private final T maneuverDistance;

    /** Date of the first waypoint. */
    private final FieldAbsoluteDate<T> injectionDate;

    /** Tolerance on the Newton iterations, on the angle n·T (rad). */
    private final double tolerance;

    /** Maximum number of Newton iterations. */
    private final int maxIterations;

    /**
     * Creates a new teardrop relative orbit calculator, with a default tolerance of 1e-12 and at most 1000 iterations.
     *
     * @param targetMeanMotion   target spacecraft's orbital mean motion, in rad/s.
     * @param turnAroundDistance turn-around distance (the "round" end of the orbit), signed.
     * @param maneuverDistance   maneuver distance (the "pointy" end of the orbit), signed.
     * @param numberOfTearDrops  number of teardrop orbits to perform, at least 1.
     * @param injectionDate      date of the first waypoint.
     * @throws org.orekit.errors.OrekitException if the maneuver distance is zero, the number of teardrops is below 1,
     *                                           or the turn-around distance is not lower than the maneuver distance
     *                                           while having the same sign (it is unbounded if the signs are opposite)
     */
    public FieldTearDropMotion(final T targetMeanMotion, final T turnAroundDistance, final T maneuverDistance,
                               final int numberOfTearDrops, final FieldAbsoluteDate<T> injectionDate) {
        this(targetMeanMotion, turnAroundDistance, maneuverDistance, numberOfTearDrops, injectionDate,
             TearDropMotion.DEFAULT_TOLERANCE, TearDropMotion.DEFAULT_MAX_ITERATIONS);
    }

    /**
     * Creates a new teardrop relative orbit calculator.
     *
     * @param targetMeanMotion   target spacecraft's orbital mean motion, in rad/s.
     * @param turnAroundDistance turn-around distance (the "round" end of the orbit), signed.
     * @param maneuverDistance   maneuver distance (the "pointy" end of the orbit), signed.
     * @param numberOfTearDrops  number of teardrop orbits to perform, at least 1.
     * @param injectionDate      date of the first waypoint.
     * @param tolerance          tolerance on the Newton iterations, on the angle n·T (rad).
     * @param maxIterations      maximum number of Newton iterations.
     */
    private FieldTearDropMotion(final T targetMeanMotion, final T turnAroundDistance, final T maneuverDistance,
                                final int numberOfTearDrops, final FieldAbsoluteDate<T> injectionDate,
                                final double tolerance, final int maxIterations) {
        super(LOFType.QSW);
        TearDropMotion.checkParameters(turnAroundDistance.getReal(), maneuverDistance.getReal(), numberOfTearDrops);
        this.targetMeanMotion = targetMeanMotion;
        this.turnAroundDistance = turnAroundDistance;
        this.maneuverDistance = maneuverDistance;
        this.numberOfOrbits = numberOfTearDrops;
        this.injectionDate = injectionDate;
        this.tolerance = tolerance;
        this.maxIterations = maxIterations;
    }

    /**
     * Returns a new instance, identical to this one except for the Newton tolerance.
     *
     * @param newTolerance tolerance on the Newton iterations, on the angle n·T (rad).
     * @return a new instance with the updated tolerance.
     */
    public FieldTearDropMotion<T> withTolerance(final double newTolerance) {
        return new FieldTearDropMotion<>(targetMeanMotion, turnAroundDistance, maneuverDistance, numberOfOrbits,
                                         injectionDate, newTolerance, maxIterations);
    }

    /**
     * Returns a new instance, identical to this one except for the maximum number of Newton iterations.
     *
     * @param newMaxIterations maximum number of Newton iterations.
     * @return a new instance with the updated maximum number of iterations.
     */
    public FieldTearDropMotion<T> withMaxIterations(final int newMaxIterations) {
        return new FieldTearDropMotion<>(targetMeanMotion, turnAroundDistance, maneuverDistance, numberOfOrbits,
                                         injectionDate, tolerance, newMaxIterations);
    }

    /**
     * Computes the duration of one teardrop motion.
     * <p>
     * The angle {@code a = n·T} is found with Newton's method as the root of the Clohessy-Wiltshire condition on
     * the relative abscissa. The iterations are seeded with {@link #seed(CalculusFieldElement)}.
     * </p>
     *
     * @return duration T of the teardrop motion, in seconds.
     */
    public T computeRelativeOrbitalPeriod() {
        final T xTarget = turnAroundDistance.divide(maneuverDistance);
        T a = seed(xTarget);
        for (int i = 0; i < maxIterations; i++) {
            final T step = function(a, xTarget).divide(derivative(a));
            a = a.subtract(step);
            if (FastMath.abs(step.getReal()) <= tolerance) {
                return a.divide(targetMeanMotion);
            }
        }
        throw new MathIllegalStateException(LocalizedCoreFormats.MAX_COUNT_EXCEEDED, maxIterations);
    }

    /**
     * Approximates the angle n·T from the ratio v = turnAroundDistance / maneuverDistance, to start Newton.
     * <p>
     * Let f(a) = 2 (3a sin(a/2) + 4cos(a) - 4) / (3a sin(a) + 8cos(a) - 8) be the ratio as a function of the angle.
     * It decreases from 1 (a = 0) to -∞ at its pole a ≈ 8.8387 (first root of tan(a/2) = 3a/8), so the angle is
     * the inverse a(v) over v ∈ (-∞, 1]. This inverse is approximated with a linear combination fitted offline
     * (minimax, by Lawson's iteration) on the whole range a ∈ (0, 8.8387), with a maximum error of about 1.2e-4 rad.
     * </p>
     * <p>
     * With t = 1 / (2 - v) ∈ (0, 1] (the pole becomes the regular point t = 0), a(t) is analytic except at square
     * root branch points: t = 1 (v = 1, where a ≈ sqrt(8/3 (1 - v))) and the complex conjugate pair t*, conj(t*)
     * (critical points of f) lying close to the real axis. The basis is therefore
     * sqrt(1 - t) · (P(t) + Q(t) Re sqrt(t - t*) + R(t) Im sqrt(t - t*)) with P, Q, R polynomials in t of degrees
     * 2, 3 and 3.
     * </p>
     *
     * @param v turn-around distance divided by maneuver distance
     * @return approximate angle n·T (with derivatives), or π if v is not below 1 (no teardrop, fit not defined)
     */
    private T seed(final T v) {
        if (!(v.getReal() < 1.0)) {
            return v.getPi();
        }
        final T t = v.negate().add(2.0).reciprocal();
        final T x = t.subtract(TearDropMotion.SEED_T_RE);
        final T modulus = x.square().add(TearDropMotion.SEED_T_IM * TearDropMotion.SEED_T_IM).sqrt();
        final T reSqrt = modulus.add(x).divide(2).sqrt();
        final T imSqrt = modulus.subtract(x).divide(2).sqrt();
        T power = v.getField().getOne();
        T smooth = v.getField().getZero();
        T real = v.getField().getZero();
        T imaginary = v.getField().getZero();
        for (int k = 0; k < 4; k++) {
            if (k < 3) {
                smooth = smooth.add(power.multiply(TearDropMotion.SEED_COEFFICIENTS[k]));
            }
            real = real.add(power.multiply(TearDropMotion.SEED_COEFFICIENTS[3 + k]));
            imaginary = imaginary.add(power.multiply(TearDropMotion.SEED_COEFFICIENTS[7 + k]));
            power = power.multiply(t);
        }
        return t.negate().add(1.0).sqrt().multiply(smooth.add(real.multiply(reSqrt)).add(imaginary.multiply(imSqrt)));
    }

    /**
     * Function whose root is the angle n·T, see {@link TearDropMotion}.
     *
     * @param a       angle n·T.
     * @param xTarget turn-around distance divided by maneuver distance.
     * @return function value.
     */
    private T function(final T a, final T xTarget) {
        final T sin = a.divide(2).sin();
        final T cos = a.divide(2).cos();
        return a.multiply(3).subtract(sin.multiply(8)).divide(a.multiply(3).multiply(cos).subtract(sin.multiply(8)))
            .subtract(xTarget);
    }

    /**
     * Derivative of {@link #function(CalculusFieldElement, CalculusFieldElement)} with respect to the angle.
     *
     * @param a angle n·T.
     * @return derivative value.
     */
    private T derivative(final T a) {
        final T sin = a.divide(2).sin();
        final T cos = a.divide(2).cos();
        final T numerator = a.multiply(3).subtract(sin.multiply(8));
        final T denominator = a.multiply(3).multiply(cos).subtract(sin.multiply(8));
        final T numeratorDerivative = cos.multiply(-4).add(3);
        final T denominatorDerivative = cos.negate().subtract(a.multiply(sin).multiply(1.5));
        return numeratorDerivative.multiply(denominator).subtract(numerator.multiply(denominatorDerivative))
            .divide(denominator.square());
    }

    /** {@inheritDoc} */
    @Override
    public List<TimeStampedFieldPVCoordinates<T>> waypoints() {

        final Field<T> field = injectionDate.getField();

        // Compute relative orbital period from input parameters
        final T period = computeRelativeOrbitalPeriod();

        // Position of the chaser at the maneuver point, expressed in QSW (native LOF)
        final FieldPVCoordinates<T> pv = new FieldPVCoordinates<>(
            new FieldVector3D<>(maneuverDistance, field.getZero(), field.getZero()), FieldVector3D.getZero(field));

        // Build the list of waypoints, all located at the maneuver point and spaced in time by the duration of one
        // teardrop motion
        final List<TimeStampedFieldPVCoordinates<T>> waypoints = new ArrayList<>();
        for (int i = 0; i <= numberOfOrbits; i++) {
            waypoints.add(new TimeStampedFieldPVCoordinates<>(injectionDate.shiftedBy(period.multiply(i)), pv));
        }
        return waypoints;
    }
}
