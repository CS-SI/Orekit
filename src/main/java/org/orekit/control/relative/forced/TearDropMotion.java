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

import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.LOFType;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the waypoints of a teardrop relative orbit around a target in a circular orbit.
 * <p>
 * The native local orbital frame of this motion is always {@link LOFType#QSW QSW}: the turn-around and maneuver
 * distances are radial (along +I). {@link #waypoints()} are expressed in QSW; use
 * {@link #waypoints(org.orekit.frames.LOF, org.orekit.orbits.Orbit) waypoints(LOF, Orbit)} to retrieve them in
 * another local orbital frame. The waypoints are all located at the maneuver point and spaced in time by the duration of one teardrop motion. Their velocity
 * is not computed here.
 * </p>
 * <p>
 * See {@link FieldTearDropMotion} for the field equivalent of this class.
 * </p>
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class TearDropMotion extends AbstractForcedMotion {

    /** Real part of t*, the complex critical point of the seed approximant in the variable t = 1 / (2 - v). */
    static final double SEED_T_RE = 0.3954048238996641;

    /** Magnitude of the imaginary part of t* (t* = SEED_T_RE - i SEED_T_IM). */
    static final double SEED_T_IM = 0.06640133543139791;

    /**
     * Coefficients of the seed approximant: 3 for the smooth family, 4 for the Re(sqrt(t - t*)) family and 4 for
     * the Im(sqrt(t - t*)) family, each family being a polynomial in t.
     */
    static final double[] SEED_COEFFICIENTS = {
        1.3087603139825785, -60.84018940252832, 160.95745117258443,
        20.5790812735028, -61.64023550271561, -99.43665102189645, 12.858975326155097,
        10.217479701595186, 114.96040302455361, -97.54013557842165, -36.94864934754643
    };

    /** Default tolerance on the Newton iterations. */
    static final double DEFAULT_TOLERANCE = 1.0e-12;

    /** Default maximum number of Newton iterations. */
    static final int DEFAULT_MAX_ITERATIONS = 1000;

    /** Number of teardrop orbits to consider (at least 1). */
    private final int numberOfOrbits;

    /** Mean motion of the target orbit, in rad/s. */
    private final double targetMeanMotion;

    /**
     * Turn-around distance of the teardrop orbit. This is the "round" end of the orbit. This distance is signed :
     * negative means below the target spacecraft, positive means above it.
     */
    private final double turnAroundDistance;

    /**
     * Maneuver distance of the teardrop orbit. This is the "pointy" end of the orbit. This distance is signed :
     * negative means below the target spacecraft, positive means above it.
     */
    private final double maneuverDistance;

    /** Date of the first waypoint. */
    private final AbsoluteDate injectionDate;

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
     * @throws OrekitException if the maneuver distance is zero, the number of teardrops is below 1, or the turn-around
     *                         distance is not lower than the maneuver distance while having the
     *                         same sign (it is unbounded if the signs are opposite)
     */
    public TearDropMotion(final double targetMeanMotion,
                          final double turnAroundDistance,
                          final double maneuverDistance,
                          final int numberOfTearDrops,
                          final AbsoluteDate injectionDate) {
        this(targetMeanMotion, turnAroundDistance, maneuverDistance, numberOfTearDrops, injectionDate,
             DEFAULT_TOLERANCE, DEFAULT_MAX_ITERATIONS);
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
    private TearDropMotion(final double targetMeanMotion,
                           final double turnAroundDistance,
                           final double maneuverDistance,
                           final int numberOfTearDrops,
                           final AbsoluteDate injectionDate,
                           final double tolerance,
                           final int maxIterations) {
        super(LOFType.QSW);
        checkParameters(turnAroundDistance, maneuverDistance, numberOfTearDrops);
        this.targetMeanMotion = targetMeanMotion;
        this.turnAroundDistance = turnAroundDistance;
        this.maneuverDistance = maneuverDistance;
        this.numberOfOrbits = numberOfTearDrops;
        this.injectionDate = injectionDate;
        this.tolerance = tolerance;
        this.maxIterations = maxIterations;
    }

    /**
     * Checks that the maneuver distance is not zero, that the number of teardrops is at least 1, and that the ratio
     * turnAroundDistance / maneuverDistance lies in ]-∞, 1[.
     *
     * @param turnAroundDistance turn-around distance, signed.
     * @param maneuverDistance   maneuver distance, signed.
     * @param numberOfTearDrops  number of teardrop orbits to perform.
     * @throws OrekitException if the maneuver distance is zero, if the number of teardrops is below 1, or if both
     *                         distances have the same sign and the turn-around distance is not lower than the
     *                         maneuver distance in magnitude (it is unbounded if the signs are opposite)
     */
    static void checkParameters(final double turnAroundDistance, final double maneuverDistance,
                                final int numberOfTearDrops) {
        if (maneuverDistance == 0.) {
            throw new OrekitException(OrekitMessages.NULL_TEARDROP_MANEUVER_DISTANCE);
        }
        if (numberOfTearDrops < 1) {
            throw new OrekitException(OrekitMessages.NOT_STRICTLY_POSITIVE, numberOfTearDrops);
        }
        if (turnAroundDistance * maneuverDistance > 0. &&
            FastMath.abs(turnAroundDistance) >= FastMath.abs(maneuverDistance)) {
            throw new OrekitException(OrekitMessages.INVALID_TEARDROP_TURN_AROUND_DISTANCE,
                                      turnAroundDistance, maneuverDistance);
        }
    }

    /**
     * Returns a new instance, identical to this one except for the Newton tolerance.
     *
     * @param newTolerance tolerance on the Newton iterations, on the angle n·T (rad).
     * @return a new instance with the updated tolerance.
     */
    public TearDropMotion withTolerance(final double newTolerance) {
        return new TearDropMotion(targetMeanMotion, turnAroundDistance, maneuverDistance, numberOfOrbits,
                                  injectionDate, newTolerance, maxIterations);
    }

    /**
     * Returns a new instance, identical to this one except for the maximum number of Newton iterations.
     *
     * @param newMaxIterations maximum number of Newton iterations.
     * @return a new instance with the updated maximum number of iterations.
     */
    public TearDropMotion withMaxIterations(final int newMaxIterations) {
        return new TearDropMotion(targetMeanMotion, turnAroundDistance, maneuverDistance, numberOfOrbits,
                                  injectionDate, tolerance, newMaxIterations);
    }

    /**
     * Computes the duration of one teardrop motion.
     * <p>
     * The angle {@code a = n·T} is found with Newton's method as the root of the Clohessy-Wiltshire condition on
     * the relative abscissa. The iterations are seeded with {@link #seed(double)}.
     * </p>
     *
     * @return duration T of the teardrop motion, in seconds.
     */
    public double computeRelativeOrbitalPeriod() {
        final double xTarget = turnAroundDistance / maneuverDistance;
        double a = seed(xTarget);
        for (int i = 0; i < maxIterations; i++) {
            final double step = function(a, xTarget) / derivative(a);
            a -= step;
            if (FastMath.abs(step) <= tolerance) {
                return a / targetMeanMotion;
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
     * @return approximate angle n·T, or π if v is not below 1 (no teardrop, fit not defined)
     */
    private double seed(final double v) {
        if (!(v < 1.0)) {
            return FastMath.PI;
        }
        final double t = 1.0 / (2.0 - v);
        final double x = t - SEED_T_RE;
        final double modulus = FastMath.hypot(x, SEED_T_IM);
        final double reSqrt = FastMath.sqrt((modulus + x) / 2);
        final double imSqrt = FastMath.sqrt((modulus - x) / 2);
        double power = 1.0;
        double smooth = 0.0;
        double real = 0.0;
        double imaginary = 0.0;
        for (int k = 0; k < 4; k++) {
            if (k < 3) {
                smooth += SEED_COEFFICIENTS[k] * power;
            }
            real += SEED_COEFFICIENTS[3 + k] * power;
            imaginary += SEED_COEFFICIENTS[7 + k] * power;
            power *= t;
        }
        return FastMath.sqrt(1.0 - t) * (smooth + real * reSqrt + imaginary * imSqrt);
    }

    /**
     * Function whose root is the angle n·T.
     * <p>
     * This is f(a) - xTarget, with f(a) = 2 (3a sin(a/2) + 4cos(a) - 4) / (3a sin(a) + 8cos(a) - 8). Using
     * 1 - cos(a) = 2 sin²(a/2) and cancelling the common factor sin(a/2), f(a) = (3a - 8 sin(a/2)) /
     * (3a cos(a/2) - 8 sin(a/2)), which avoids the catastrophic cancellation of the original form for small a.
     * </p>
     *
     * @param a       angle n·T.
     * @param xTarget turn-around distance divided by maneuver distance.
     * @return function value.
     */
    private double function(final double a, final double xTarget) {
        final double sin = FastMath.sin(a / 2);
        final double cos = FastMath.cos(a / 2);
        return (3 * a - 8 * sin) / (3 * a * cos - 8 * sin) - xTarget;
    }

    /**
     * Derivative of {@link #function(double, double)} with respect to the angle.
     *
     * @param a angle n·T.
     * @return derivative value.
     */
    private double derivative(final double a) {
        final double sin = FastMath.sin(a / 2);
        final double cos = FastMath.cos(a / 2);
        final double numerator = 3 * a - 8 * sin;
        final double denominator = 3 * a * cos - 8 * sin;
        final double numeratorDerivative = 3 - 4 * cos;
        final double denominatorDerivative = -cos - 1.5 * a * sin;
        return (numeratorDerivative * denominator - numerator * denominatorDerivative) / (denominator * denominator);
    }

    /** {@inheritDoc} */
    @Override
    public List<TimeStampedPVCoordinates> waypoints() {
        // Compute relative orbital period from input parameters
        final double period = computeRelativeOrbitalPeriod();

        // Position of the chaser at the maneuver point, expressed in QSW (native LOF)
        final Vector3D position = new Vector3D(maneuverDistance, 0.0, 0.0);

        // Build the list of waypoints, all located at the maneuver point and spaced in time by the duration of one
        // teardrop motion
        final List<TimeStampedPVCoordinates> waypoints = new ArrayList<>();
        for (int i = 0; i <= numberOfOrbits; i++) {
            waypoints.add(new TimeStampedPVCoordinates(injectionDate.shiftedBy(i * period), position, Vector3D.ZERO));
        }
        return waypoints;
    }
}
