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
package org.orekit.estimation.iod;

import java.util.ArrayList;
import java.util.List;

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.Pair;
import org.orekit.control.heuristics.lambert.LambertBoundaryConditions;
import org.orekit.control.heuristics.lambert.LambertBoundaryVelocities;
import org.orekit.control.heuristics.lambert.LambertSolution;
import org.orekit.control.heuristics.lambert.LambertSolver;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.estimation.measurements.AngularAzEl;
import org.orekit.estimation.measurements.AngularRaDec;
import org.orekit.frames.Frame;
import org.orekit.orbits.CartesianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeOffset;
import org.orekit.utils.PVCoordinates;

/**
 * Gooding angles only Initial Orbit Determination (IOD) algorithm, assuming Keplerian motion.
 * <p>
 * An orbit is determined from three lines of sight w.r.t. their respective observers
 * inertial positions vectors. Gooding algorithm can handle multiple satellite's revolutions.
 * </p>
 * <p>
 * The algorithm uses a Newton-Raphson iterative process to solve the range problem, which requires
 * initial guesses for the ranges ρ₁ and ρ₃ (distances from observers to satellite at observations 1 and 3).
 * Because convergence depends heavily on the quality of these initial guesses, the algorithm uses
 * a restart strategy: if convergence fails with one initial guess, it automatically tries an alternative strategy.
 * </p>
 * <p>
 * Most {@code estimate()} methods use a default set of range guess strategies (see {@link #defaultRangeGuesses}).
 * The default sequence includes:
 * </p>
 * <ol>
 *   <li>{@link GoodingDefaultRangeGuess} - Gooding's original heuristic</li>
 *   <li>{@link ProjectionRangeGuess} - Observer projection method</li>
 *   <li>{@link CommonPerpendicularRangeGuess} - Common perpendicular approach</li>
 *   <li>{@link SmallValueRangeGuess} - Small scaled values</li>
 *   <li>{@link GaussRangeGuess} - Gauss IOD-based estimates</li>
 * </ol>
 * <p>
 * For advanced usage, custom range guess strategies can be provided by passing a {@code List<IodGoodingRangeGuess>}
 * to the appropriate {@code estimate()} method. Users can also use {@link ConstantRangeGuess} to specify
 * initial range values if desired.
 * </p>
 * <p>
 * Reference:
 *    Gooding, R.H., A New Procedure for Orbit Determination Based on Three Lines of Sight (Angles only),
 *    Technical Report 93004, April 1993
 * </p>
 * @author Joris Olympio
 * @author Bryan Cazabonne
 * @author Mark Rutten
 * @since 8.0
 */
public class IodGooding {

    /** Factor for finite differences. */
    private static final double FAC_FINITE_DIFF = 1e-6;

    /** Maximum number of iterations for Newton-Raphson optimisation. */
    private static final double MAX_ITERATIONS = 100;

    /** Convergence tolerance for Newton-Raphson optimisation. */
    private static final double CONVERGENCE_TOLERANCE = 1e-14;

    /** Gravitational constant. */
    private final double mu;

    /** observer position 1. */
    private Vector3D vObserverPosition1;

    /** observer position 2. */
    private Vector3D vObserverPosition2;

    /** observer position 3. */
    private Vector3D vObserverPosition3;

    /** Direction of observation 1. */
    private Vector3D lineOfSight1;

    /** Direction of observation 2. */
    private Vector3D lineOfSight2;

    /** Direction of observation 3. */
    private Vector3D lineOfSight3;

    /** The list of range guesses for the observations. */
    private List<IodGoodingRangeGuess> rangeGuesses;

    /** Date of the first observation. */
    private AbsoluteDate date1;

    /** Date of the third observation. */
    private AbsoluteDate date3;

    /** Range of point 1 (R1-O1). */
    private double rho1;

    /** Range of point 2 (R2-O2). */
    private double rho2;

    /** Range of point 3 (R3-O3). */
    private double rho3;

    /** Iterations of the Newton-Raphson optimisation. */
    private int iterationCount;

    /**  Number of tries with different starting configurations. */
    private int restartCount;

    /** Solution index to Lambert problem. */
    private int solutionToSelect;

    /**
     * Constructor.
     *
     * @param mu gravitational constant
     */
    public IodGooding(final double mu) {
        this.mu   = mu;
    }

    /** Get range for observation (1).
     *
     * @return the range for observation (1)
     */
    public double getRange1() {
        return rho1; // * R;
    }

    /** Get range for observation (2).
     *
     * @return the range for observation (2)
     */
    public double getRange2() {
        return rho2; // * R;
    }

    /** Get range for observation (3).
     *
     * @return the range for observation (3)
     */
    public double getRange3() {
        return rho3; // * R;
    }

    /** Get the Newton-Raphson iteration count.
     *
     * @return the number of iterations
     */
    public int getIterationCount() {
        return iterationCount;
    }


    /** Estimate orbit from three angular (i.e., azimuth - elevation) observations.
     * <p>
     *     This method uses the initial guesses of range values suggested by Gooding.
     * </p>
     *
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param azEl1 first angular observation
     * @param azEl2 second angular observation
     * @param azEl3 third angular observation
     * @return an estimate of the orbit at the central date (i.e., date of the second angular observation)
     * @since 13.0
     */
    public Orbit estimate(final Frame outputFrame, final AngularAzEl azEl1,
                          final AngularAzEl azEl2, final AngularAzEl azEl3) {
        return estimate(outputFrame, azEl1, azEl2, azEl3, 0, true);
    }

    /** Estimate orbit from three angular (i.e., azimuth - elevation) observations.
     * <p>
     *     This method uses the default initial guesses of range values.
     * </p>
     *
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param azEl1 first angular observation
     * @param azEl2 second angular observation
     * @param azEl3 third angular observation
     * @param nRev number of complete revolutions between observation 1 and 3
     * @param direction true if posigrade (short way)
     * @return an estimate of the orbit at the central date (i.e., date of the second angular observation)
     * @since 13.0
     */
    public Orbit estimate(final Frame outputFrame, final AngularAzEl azEl1,
                          final AngularAzEl azEl2, final AngularAzEl azEl3,
                          final int nRev, final boolean direction) {
        final List<IodGoodingRangeGuess> initialRangeGuesses = defaultRangeGuesses(outputFrame,
                                                                                   mu,
                                                                                   azEl1.getDate(),
                                                                                   azEl2.getDate(),
                                                                                   azEl3.getDate());
        return estimate(outputFrame, azEl1, azEl2, azEl3, initialRangeGuesses, nRev, direction);
    }

    /** Estimate orbit from three angular observations.
     * <p>
     * This signature assumes there was less than an half revolution between start and final date
     * </p>
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param azEl1 first angular observation
     * @param azEl2 second angular observation
     * @param azEl3 third angular observation
     * @param initialRangeGuesses initial guesses for the range problem
     * @return an estimate of the Keplerian orbit at the central date
     *         (i.e., date of the second angular observation)
     * @since 12.0
     */
    public Orbit estimate(final Frame outputFrame, final AngularAzEl azEl1,
                          final AngularAzEl azEl2, final AngularAzEl azEl3,
                          final List<IodGoodingRangeGuess> initialRangeGuesses) {
        return estimate(outputFrame, azEl1, azEl2, azEl3, initialRangeGuesses, 0, true);
    }

    /** Estimate orbit from three angular observations.
     *
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param azEl1 first angular observation
     * @param azEl2 second angular observation
     * @param azEl3 third angular observation
     * @param initialRangeGuesses initial guesses for the range problem
     * @param nRev number of complete revolutions between observation 1 and 3
     * @param direction true if posigrade (short way)
     * @return an estimate of the Keplerian orbit at the central date
     *         (i.e., date of the second angular observation)
     * @since 11.0
     */
    public Orbit estimate(final Frame outputFrame, final AngularAzEl azEl1,
                          final AngularAzEl azEl2, final AngularAzEl azEl3,
                          final List<IodGoodingRangeGuess> initialRangeGuesses,
                          final int nRev, final boolean direction) {
        return estimate(outputFrame,
                        azEl1.getStation().getPVCoordinatesProvider().getPosition(azEl1.getDate(), outputFrame),
                        azEl2.getStation().getPVCoordinatesProvider().getPosition(azEl2.getDate(), outputFrame),
                        azEl3.getStation().getPVCoordinatesProvider().getPosition(azEl3.getDate(), outputFrame),
                        azEl1.getObservedLineOfSight(outputFrame), azEl1.getDate(),
                        azEl2.getObservedLineOfSight(outputFrame), azEl2.getDate(),
                        azEl3.getObservedLineOfSight(outputFrame), azEl3.getDate(),
                        initialRangeGuesses, nRev, direction);
    }

    /** Estimate orbit from three angular (i.e., right ascension - declination) observations.
     * <p>
     *     This method uses the default initial guesses of range values.
     * </p>
     *
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param raDec1 first angular observation
     * @param raDec2 second angular observation
     * @param raDec3 third angular observation
     * @return an estimate of the orbit at the central date (i.e., date of the second angular observation)
     * @since 13.0
     */
    public Orbit estimate(final Frame outputFrame, final AngularRaDec raDec1,
                          final AngularRaDec raDec2, final AngularRaDec raDec3) {
        return estimate(outputFrame, raDec1, raDec2, raDec3, 0, true);
    }

    /** Estimate orbit from three angular (i.e., right ascension - declination) observations.
     * <p>
     *     This method uses the default initial guesses of range values.
     * </p>
     *
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param raDec1 first angular observation
     * @param raDec2 second angular observation
     * @param raDec3 third angular observation
     * @param nRev number of complete revolutions between observation 1 and 3
     * @param direction true if posigrade (short way)
     * @return an estimate of the orbit at the central date (i.e., date of the second angular observation)
     * @since 13.0
     */
    public Orbit estimate(final Frame outputFrame, final AngularRaDec raDec1,
                          final AngularRaDec raDec2, final AngularRaDec raDec3,
                          final int nRev, final boolean direction) {
        final List<IodGoodingRangeGuess> initialRangeGuesses = defaultRangeGuesses(outputFrame,
                                                                                   mu,
                                                                                   raDec1.getDate(),
                                                                                   raDec2.getDate(),
                                                                                   raDec3.getDate());
        return estimate(outputFrame, raDec1, raDec2, raDec3, initialRangeGuesses, nRev, direction);
    }

    /** Estimate orbit from three angular observations.
     * <p>
     * This signature assumes there was less than an half revolution between start and final date
     * </p>
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param raDec1 first angular observation
     * @param raDec2 second angular observation
     * @param raDec3 third angular observation
     * @param initialRangeGuesses initial guesses for the range problem
     * @return an estimate of the Keplerian orbit at the central date
     *         (i.e., date of the second angular observation)
     * @since 11.0
     */
    public Orbit estimate(final Frame outputFrame, final AngularRaDec raDec1,
                          final AngularRaDec raDec2, final AngularRaDec raDec3,
                          final List<IodGoodingRangeGuess> initialRangeGuesses) {
        return estimate(outputFrame, raDec1, raDec2, raDec3, initialRangeGuesses, 0, true);
    }

    /** Estimate orbit from three angular observations.
     *
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param raDec1 first angular observation
     * @param raDec2 second angular observation
     * @param raDec3 third angular observation
     * @param initialRangeGuesses initial guesses for the range problem
     * @param nRev number of complete revolutions between observation 1 and 3
     * @param direction true if posigrade (short way)
     * @return an estimate of the Keplerian orbit at the central date
     *         (i.e., date of the second angular observation)
     * @since 11.0
     */
    public Orbit estimate(final Frame outputFrame, final AngularRaDec raDec1,
                          final AngularRaDec raDec2, final AngularRaDec raDec3,
                          final List<IodGoodingRangeGuess> initialRangeGuesses,
                          final int nRev, final boolean direction) {
        return estimate(outputFrame,
                        raDec1.getObserver().getPVCoordinatesProvider().getPosition(raDec1.getDate(), outputFrame),
                        raDec2.getObserver().getPVCoordinatesProvider().getPosition(raDec2.getDate(), outputFrame),
                        raDec3.getObserver().getPVCoordinatesProvider().getPosition(raDec3.getDate(), outputFrame),
                        raDec1.getObservedLineOfSight(outputFrame), raDec1.getDate(),
                        raDec2.getObservedLineOfSight(outputFrame), raDec2.getDate(),
                        raDec3.getObservedLineOfSight(outputFrame), raDec3.getDate(),
                        initialRangeGuesses, nRev, direction);
    }

    /** Estimate orbit from three line of sight.
     * <p>
     * This signature assumes there was less than an half revolution between start and final date and uses
     * the default initial guesses for the range problem.
     * </p>
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param O1 Observer position 1
     * @param O2 Observer position 2
     * @param O3 Observer position 3
     * @param los1 line of sight 1
     * @param dateObs1 date of observation 1
     * @param los2 line of sight 2
     * @param dateObs2 date of observation 1
     * @param los3 line of sight 3
     * @param dateObs3 date of observation 1
     * @return an estimate of the Keplerian orbit at the central date
     *         (i.e., date of the second angular observation)
     */
    public Orbit estimate(final Frame outputFrame, final Vector3D O1, final Vector3D O2, final Vector3D O3,
                          final Vector3D los1, final AbsoluteDate dateObs1,
                          final Vector3D los2, final AbsoluteDate dateObs2,
                          final Vector3D los3, final AbsoluteDate dateObs3) {
        final List<IodGoodingRangeGuess> initialRangeGuesses = defaultRangeGuesses(outputFrame,
                                                                                   mu,
                                                                                   dateObs1,
                                                                                   dateObs2,
                                                                                   dateObs3);
        return this.estimate(outputFrame, O1, O2, O3, los1, dateObs1, los2, dateObs2,
                             los3, dateObs3, initialRangeGuesses, 0, true);
    }

    /** Estimate orbit from three line of sight.
     * <p>
     * This signature assumes there was less than an half revolution between start and final date
     * </p>
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param O1 Observer position 1
     * @param O2 Observer position 2
     * @param O3 Observer position 3
     * @param los1 line of sight 1
     * @param dateObs1 date of observation 1
     * @param los2 line of sight 2
     * @param dateObs2 date of observation 1
     * @param los3 line of sight 3
     * @param dateObs3 date of observation 1
     * @param initialRangeGuesses initial guesses for the range problem
     * @return an estimate of the Keplerian orbit at the central date
     *         (i.e., date of the second angular observation)
     */
    public Orbit estimate(final Frame outputFrame, final Vector3D O1, final Vector3D O2, final Vector3D O3,
                          final Vector3D los1, final AbsoluteDate dateObs1,
                          final Vector3D los2, final AbsoluteDate dateObs2,
                          final Vector3D los3, final AbsoluteDate dateObs3,
                          final List<IodGoodingRangeGuess> initialRangeGuesses) {
        return this.estimate(outputFrame, O1, O2, O3, los1, dateObs1, los2, dateObs2,
                             los3, dateObs3, initialRangeGuesses, 0, true);
    }

    /** Estimate orbit from three line of sight.
     *
     * @param outputFrame inertial frame for observer coordinates and orbit estimate
     * @param O1 Observer position 1
     * @param O2 Observer position 2
     * @param O3 Observer position 3
     * @param los1 line of sight 1
     * @param dateObs1 date of observation 1
     * @param los2 line of sight 2
     * @param dateObs2 date of observation 2
     * @param los3 line of sight 3
     * @param dateObs3 date of observation 3
     * @param initialRangeGuesses initial guesses for the range problem
     * @param nRev number of complete revolutions between observation1  and 3
     * @param direction true if posigrade (short way)
     * @return an estimate of the Keplerian orbit at the central date
     *         (i.e., date of the second angular observation)
     */
    public Orbit estimate(final Frame outputFrame,
                          final Vector3D O1, final Vector3D O2, final Vector3D O3,
                          final Vector3D los1, final AbsoluteDate dateObs1,
                          final Vector3D los2, final AbsoluteDate dateObs2,
                          final Vector3D los3, final AbsoluteDate dateObs3,
                          final List<IodGoodingRangeGuess> initialRangeGuesses, final int nRev,
                          final boolean direction) {
        // Initialise
        rho1 = 0.0;
        rho2 = 0.0;
        rho3 = 0.0;

        iterationCount = 0;
        restartCount = 0;
        solutionToSelect = 0;

        // Record observation dates
        date1 = dateObs1;
        date3 = dateObs3;

        // Observer locations
        vObserverPosition1 = O1;
        vObserverPosition2 = O2;
        vObserverPosition3 = O3;

        // Observation directions
        lineOfSight1 = los1.normalize();
        lineOfSight2 = los2.normalize();
        lineOfSight3 = los3.normalize();

        // Range guesses
        rangeGuesses = initialRangeGuesses;

        // Solve the range problem
        solveRangeProblem(outputFrame,
                          dateObs2.accurateDurationFrom(dateObs1),
                          nRev,
                          direction);

        // Use final ranges to get orbit
        return getOrbitOnLoS2(outputFrame, rho1, rho3,
                              dateObs2.accurateDurationFrom(dateObs1),
                              nRev, direction);
    }

    /** Solve the range problem when three line of sight are given.
     * @param frame frame to be used (orbit frame)
     * @param T12   time of flight 1->2, in seconds
     * @param nRev number of revolutions
     * @param direction  posigrade (true) or retrograde
     */
    private void solveRangeProblem(final Frame frame,
                                   final TimeOffset T12,
                                   final int nRev,
                                   final boolean direction) {
        // First range guess
        makeNextRangeGuess();

        iterationCount = 0;
        double stoppingCriterion = Double.POSITIVE_INFINITY;
        while (iterationCount < MAX_ITERATIONS && FastMath.abs(stoppingCriterion) > CONVERGENCE_TOLERANCE)  {

            // tentative position for R2
            final Vector3D P2;
            try {
                P2 = getOrbitOnLoS2(frame,
                                    rho1, rho3,
                                    T12, nRev,
                                    direction).getPosition();
            } catch (OrekitException oe) {
                // Lambert solver has failed
                makeNextRangeGuess();
                iterationCount = 0;
                continue;
            }

            // compute current line of sight for (2) and the associated range
            final Vector3D C = P2.subtract(vObserverPosition2);
            rho2 = C.getNorm();

            // indicate how close we are to the direction of sight for measurement (2)
            // for convergence test
            final double CR = lineOfSight2.dotProduct(C);

            // construct a basis and the function f and g.
            // Specifically, f is the P-coordinate and g the N-coordinate.
            // They should be zero when line of sight 2 and current direction for 2 from O2 are aligned.
            final Vector3D u = lineOfSight2.crossProduct(C);
            final Vector3D P = (u.crossProduct(lineOfSight2)).normalize();
            final Vector3D ENt = lineOfSight2.crossProduct(P);

            // if ENt is zero we have a solution!
            final double ENR = ENt.getNorm();
            if (ENR == 0.) {
                break;
            }

            //Normalize EN
            final Vector3D EN = ENt.normalize();

            // Coordinate along 'F function'
            final double Fc = P.dotProduct(C);

            // Now get partials, by finite differences
            final double[] FD = new double[2];
            final double[] GD = new double[2];
            computeDerivatives(frame,
                               rho1, rho3,
                               P, EN,
                               T12,
                               nRev,
                               direction,
                               FD, GD);

            // terms of the Jacobian
            final double fr1 = FD[0];
            final double fr3 = FD[1];
            final double gr1 = GD[0];
            final double gr3 = GD[1];

            // determinant of the Jacobian matrix
            final double detj = fr1 * gr3 - fr3 * gr1;

            // compute the Newton step
            final double D3 = -gr3 * Fc / detj;
            final double D1 = gr1 * Fc / detj;

            // update current values of ranges
            rho1 = rho1 + D3;
            rho3 = rho3 + D1;

            // convergence tests
            final double den = FastMath.max(CR, P2.getNorm());
            stoppingCriterion = Fc / den;

            iterationCount += 1;
        }

        if (iterationCount >= MAX_ITERATIONS) {
            throw new OrekitException(OrekitMessages.IOD_GOODING_ITERATION_LIMIT_EXCEEDED, MAX_ITERATIONS);
        }
    }

    /** Make a guess at the initial ranges based on available options.
     */
    private void makeNextRangeGuess() {
        if (restartCount >= rangeGuesses.size() && solutionToSelect == 1) {
            throw new OrekitException(OrekitMessages.IOD_GOODING_TOO_MANY_RESTARTS);
        } else if (restartCount >= rangeGuesses.size()) {
            restartCount = 0;
            solutionToSelect = 1;
        }

        final Pair<Double, Double> pair = rangeGuesses.get(restartCount)
                                                      .getRangeGuess(vObserverPosition1,
                                                                     vObserverPosition3,
                                                                     vObserverPosition3,
                                                                     lineOfSight1,
                                                                     lineOfSight2,
                                                                     lineOfSight3);
        rho1 = pair.getFirst();
        rho3 = pair.getSecond();

        restartCount += 1;
    }

    /** Compute the derivatives by finite-differences for the range problem.
     * Specifically, we are trying to solve the problem:
     *      f(x, y) = 0
     *      g(x, y) = 0
     * So, in a Newton-Raphson process, we would need the derivatives:
     *  fx, fy, gx, gy
     * Eventually,
     *    dx =-f*gy / D
     *    dy = f*gx / D
     * where D is the determinant of the Jacobian matrix.
     *
     * @param frame frame to be used (orbit frame)
     * @param x    current range 1
     * @param y    current range 3
     * @param Pin   basis vector
     * @param Ein   basis vector
     * @param T12   time of flight 1->2, in seconds
     * @param nRev  number of revolutions
     * @param direction direction of motion
     * @param FD    derivatives of f wrt (rho1, rho3) by finite differences
     * @param GD    derivatives of g wrt (rho1, rho3) by finite differences
     */
    private void computeDerivatives(final Frame frame,
                                    final double x, final double y,
                                    final Vector3D Pin,
                                    final Vector3D Ein,
                                    final TimeOffset T12,
                                    final int nRev,
                                    final boolean direction,
                                    final double[] FD, final double[] GD) {

        final Vector3D P = Pin.normalize();
        final Vector3D EN = Ein.normalize();

        // Now get partials, by finite differences
        // steps for the differentiation
        final double dx = FAC_FINITE_DIFF * x;
        final double dy = FAC_FINITE_DIFF * y;

        final Vector3D Cm1 = getOrbitOnLoS2(frame,
                                            x - dx, y,
                                            T12, nRev,
                                            direction)
                .getPosition()
                .subtract(vObserverPosition2);

        final double Fm1 = P.dotProduct(Cm1);
        final double Gm1 = EN.dotProduct(Cm1);

        final Vector3D Cp1 = getOrbitOnLoS2(frame,
                                            x + dx, y,
                                            T12, nRev,
                                            direction)
                .getPosition()
                .subtract(vObserverPosition2);

        final double Fp1  = P.dotProduct(Cp1);
        final double Gp1 = EN.dotProduct(Cp1);

        // derivatives df/drho1 and dg/drho1
        final double Fx = (Fp1 - Fm1) / (2. * dx);
        final double Gx = (Gp1 - Gm1) / (2. * dx);

        final Vector3D Cm3 = getOrbitOnLoS2(frame,
                                            x, y - dy,
                                            T12, nRev,
                                            direction)
                .getPosition()
                .subtract(vObserverPosition2);

        final double Fm3 = P.dotProduct(Cm3);
        final double Gm3 = EN.dotProduct(Cm3);

        final Vector3D Cp3 = getOrbitOnLoS2(frame,
                                            x, y + dy,
                                            T12, nRev,
                                            direction)
                .getPosition()
                .subtract(vObserverPosition2);

        final double Fp3 = P.dotProduct(Cp3);
        final double Gp3 = EN.dotProduct(Cp3);

        // derivatives df/drho3 and dg/drho3
        final double Fy = (Fp3 - Fm3) / (2. * dy);
        final double Gy = (Gp3 - Gm3) / (2. * dy);

        // Coefficients for the classical Newton-Raphson iterative method
        FD[0] = Fx;
        FD[1] = Fy;
        GD[0] = Gx;
        GD[1] = Gy;
    }

    /** Calculate the position along the sight-line.
     * @param frame frame to be used (orbit frame)
     * @param RO1 distance along E1 (used for R1)
     * @param RO3 distance along E3 (used for R3)
     * @param T12 time of flight 1->2
     * @param nRev number of revolutions
     * @param posigrade direction of motion
     * @return Cartesian orbit
     */
    private Orbit getOrbitOnLoS2(final Frame frame,
                                 final double RO1,
                                 final double RO3,
                                 final TimeOffset T12,
                                 final int nRev,
                                 final boolean posigrade) {
        // Start and end positions
        final Vector3D P1 = vObserverPosition1.add(lineOfSight1.scalarMultiply(RO1));
        final Vector3D P3 = vObserverPosition3.add(lineOfSight3.scalarMultiply(RO3));

        // Solve the Lambert problem.  The solver will throw if the range guess is poor.
        final LambertBoundaryConditions boundaryConditions = new LambertBoundaryConditions(date1, P1, date3, P3, frame);
        final LambertSolver lambertSolver = new LambertSolver(mu);
        final List<LambertSolution> solutions = lambertSolver.solve(posigrade, nRev, boundaryConditions);
        final LambertSolution selectedSolution = solutions.get(solutionToSelect);
        final LambertBoundaryVelocities velocities = selectedSolution.getBoundaryVelocities();

        // Propagate to get 3D P2
        final PVCoordinates pv1 = new PVCoordinates(P1, velocities.getInitialVelocity());
        final Orbit orbit = new CartesianOrbit(pv1, frame, date1, mu);
        return orbit.shiftedBy(T12);
    }


    /** Get the default set of range guess strategies for Gooding's IOD algorithm.
     * <p>
     * This method returns a list of range guess strategies that are attempted in sequence
     * during the Newton-Raphson iteration process. If one strategy fails to converge,
     * the algorithm automatically tries the next one until a solution is found.
     * </p>
     * <p>
     * The default strategies include, in order:
     * </p>
     * <ol>
     *   <li>{@link GoodingDefaultRangeGuess} - Gooding's original heuristic using twice
     *       the sum of observer position norms</li>
     *   <li>{@link ProjectionRangeGuess} - Projects observers onto their respective
     *       lines of sight</li>
     *   <li>{@link CommonPerpendicularRangeGuess} - Uses the common perpendicular between
     *       observer positions and lines of sight</li>
     *   <li>{@link SmallValueRangeGuess} - Uses very small scaled values based on
     *       observer distances</li>
     *   <li>{@link GaussRangeGuess} - Applies Gauss's method to estimate initial ranges</li>
     * </ol>
     *
     * @param frame inertial frame for the observations
     * @param mu gravitational parameter of the central body
     * @param date1 date of first observation
     * @param date2 date of second observation
     * @param date3 date of third observation
     * @return ordered list of range guess strategies to try
     */
    public static List<IodGoodingRangeGuess> defaultRangeGuesses(final Frame frame,
                                                                 final double mu,
                                                                 final AbsoluteDate date1,
                                                                 final AbsoluteDate date2,
                                                                 final AbsoluteDate date3) {
        final List<IodGoodingRangeGuess> guesses = new ArrayList<>();
        guesses.add(new GoodingDefaultRangeGuess());
        guesses.add(new ProjectionRangeGuess());
        guesses.add(new CommonPerpendicularRangeGuess());
        guesses.add(new SmallValueRangeGuess());
        guesses.add(new GaussRangeGuess(frame, mu, date1, date2, date3));

        return guesses;
    }

}
