/* Copyright 2022-2026 Romain Serra
 * Licensed to CS GROUP (CS) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * Mark Rutten licenses this file to You under the Apache License, Version 2.0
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
package org.orekit.estimation.measurements.modifiers;

import org.hipparchus.util.FastMath;
import org.orekit.frames.TopocentricFrame;
import org.orekit.utils.TrackingCoordinates;


/**
 * Class computing correction to elevation with so-called parallactic refraction.
 * It applies to ground measurements derived from astrometric reduction (where angles were inferred from stars basically at infinite distance).
 * The effect vanishes near the zenith and at large slant range.
 * <p>
 * This class solves a reworked version of Equation (11) in Computing the Apparent Elevation of a Near-Earth Spacecraft at Low
 * Elevation Angles for an Arbitrary Refraction Model, R. C. Tausworthe, IPN Progress Report 42-162, 2005.
 * It is based on a spherical Earth model. The present reformulation is algebraically identical,
 * being simply readapted to a fixed-point algorithm.
 * </p>
 * <p>
 * Tausworthe assumes a generic refraction model as a function of geometric elevation: in practise here we use an analytical
 * one as a function of apparent elevation and inverts it with a couple iterations of the fixed-point algorithm (again).
 * The formula itself is an approximation of ray tracing in an exponentially decaying atmosphere, but remains fairly accurate.
 * It comes from: A Formula For Radio Ray Refraction in An Exponential Atmosphere, G. D. Thayer,
 * Journal of Research of the National Bureau of Standards, Section D: Radio Propagation, 65D(2), 181–182, 1961.
 * Originally derived for radio-frequency signal, it generalizes straightforwardly to optical wavelengths.
 * </p>
 *
 * @author Romain Serra
 * @since 14.0.1
 */
public class ParallacticRefractionCorrector {

    /** Default value of the scale height in meters (m). */
    public static final double DEFAULT_ATMOSPHERIC_SCALE_HEIGHT = 8e3;

    /** Default refraction index at sea level. */
    public static final double DEFAULT_REFRACTION_INDEX = 1.000292;

    /** Polynomial coefficients to compute ERFCX. */
    private static final double[] C_ERFCX = {
        1.00000000000000000,   0.28209479177241797,   0.15709479222020467,
        -0.00316709942870559,  -0.15181384570147718,  -0.22880308940618951,
        -0.18911101824445400,  -0.05485539192774386,   0.20517889052751284,
        -0.33126551653071551,   2.52301791773259954,  -9.15999626501129782,
        25.17701983187167514, -55.60933433878711440,  93.11156525956783980,
        -115.43625243156591864, 105.72964142692880785, -71.27242896642594872,
        34.80197078499767116, -11.87480530431883530,   2.63874046610272783,
        -0.33055836554904633,   0.01606747117596783
    };

    /** Topocentric frame of station. */
    private final TopocentricFrame topocentricFrame;

    /** Scale height of the troposphere in meters (m). */
    private final double troposphericScaleHeight;

    /** Refraction index. */
    private final double refractionIndex;

    /** Simple constructor.
     * @param topocentricFrame topocentric frame of station
     */
    public ParallacticRefractionCorrector(final TopocentricFrame topocentricFrame) {
        this(topocentricFrame, DEFAULT_ATMOSPHERIC_SCALE_HEIGHT, DEFAULT_REFRACTION_INDEX);
    }

    /** Constructor.
     * @param topocentricFrame topocentric frame of station
     * @param troposphericScaleHeight tropospheric scale height in meters
     * @param refractionIndex refraction index
     */
    public ParallacticRefractionCorrector(final TopocentricFrame topocentricFrame, final double troposphericScaleHeight,
                                          final double refractionIndex) {
        this.topocentricFrame = topocentricFrame;
        this.troposphericScaleHeight = troposphericScaleHeight;
        this.refractionIndex = refractionIndex;
    }

    /**
     * Getter for the troposphere scale height.
     * @return scale height (m)
     */
    public double getTroposphericScaleHeight() {
        return troposphericScaleHeight;
    }

    /**
     * Getter for the refraction index.
     * @return index
     */

    public double getRefractionIndex() {
        return refractionIndex;
    }
    /**
     * Compute elevation correction.
     * @param trackingCoordinates tracking coordinates (should include light-time delay)
     * @return correction in radians
     */
    public double computeCorrection(final TrackingCoordinates trackingCoordinates) {
        final double geometricElevation = trackingCoordinates.getElevation();
        final double slantRange = trackingCoordinates.getRange();
        final double meanRadius = topocentricFrame.getCartesianPoint().getNorm();
        // perform a couple of fixed-point iterations on Eq. (11) with u = geom. elevation - correction
        // (starting from u0 = geom. elevation - 0.0)
        final double u = fixedPointFunctionEq11(geometricElevation, slantRange, meanRadius, geometricElevation);
        return geometricElevation - fixedPointFunctionEq11(geometricElevation, slantRange, meanRadius, u);
    }

    /**
     * Function for solving Eq.(11) of Tausworthe via fixed-point iterations, rewritten as u = g(u).
     * @param elevation geometric elevation (rad)
     * @param slantRange slant range (m)
     * @param meanRadius Earth's local mean radius (m)
     * @param u previous value of fixed-point iteration (rad)
     * @return value of fixed-point function
     */
    private double fixedPointFunctionEq11(final double elevation, final double slantRange,
                                          final double meanRadius, final double u) {
        if (slantRange == Double.POSITIVE_INFINITY) {
            return elevation;
        }
        final double refraction = refractionFromGeometric(u, meanRadius);
        final double adjustedIndex = getAdjustedIndex();
        final double y = slantRange * FastMath.sin(elevation) + meanRadius * (1. - adjustedIndex * FastMath.cos(refraction));
        final double x = slantRange * FastMath.cos(elevation) - meanRadius * adjustedIndex * FastMath.sin(refraction);
        return FastMath.atan2(y, x);
    }

    /**
     * Computes the refraction angle from the geometric elevation,
     * by inverting the model using apparent elevation as input via a couple of fixed-point iterations.
     * @param geometricElevation apparent elevation (rad)
     * @param meanRadius Earth's local mean radius (m)
     * @return refraction (rad)
     */
    private double refractionFromGeometric(final double geometricElevation, final double meanRadius) {
        final double firstIteration = geometricElevation + refractionFunction(geometricElevation, meanRadius);
        return refractionFunction(firstIteration, meanRadius);
    }

    /**
     * Computes the refraction angle from the apparent elevation, with an analytical formula from Thayer (1961).
     * @param apparentElevation apparent elevation (rad)
     * @param meanRadius Earth's mean radius (m)
     * @return refraction (rad)
     */
    private double refractionFunction(final double apparentElevation, final double meanRadius) {
        final double sinEl = FastMath.sin(apparentElevation);
        final double ratio = meanRadius / (2. * troposphericScaleHeight);
        final double sqrtTerm = FastMath.sqrt(ratio);
        final double erfcxArgument = sqrtTerm * sinEl;
        return (getAdjustedIndex() - 1.) * sqrtTerm * FastMath.sqrt(FastMath.PI) * FastMath.cos(apparentElevation) * erfcx(erfcxArgument);
    }

    /**
     * Gets the refraction index adjusted according to the observer's altitude.
     * @return adjusted index
     */
    private double getAdjustedIndex() {
        return 1. + (refractionIndex - 1.) * FastMath.exp(-topocentricFrame.getPoint().getAltitude() / troposphericScaleHeight);
    }

    /**
     * Light-weight, self-contained implementation of scaled complementary error function, usually denoted ercfx.
     * @param x input
     * @return ercfx output
     */
    private static double erfcx(final double x) {
        if (x < 0.0) {  // reflection identity
            final double xHi = ((long) (x * 16.0)) / 16.0;  // Cody's trick
            final double xLo = x - xHi;
            final double twoExp = 2.0 * FastMath.exp(xHi * xHi) * FastMath.exp((xHi + x) * xLo);
            return twoExp - erfcx(-x);
        }
        if (x == Double.POSITIVE_INFINITY) {
            return 0.0;
        }
        // Branch-free rational Chebyshev design
        // Smooth compactification: u in (0, 1] for x in [0, inf)
        final double u = 1.0 / (1.0 + 0.5 * x);
        double p = C_ERFCX[C_ERFCX.length - 1];
        for (int i = C_ERFCX.length - 2; i >= 0; i--) {
            p = FastMath.fma(p, u, C_ERFCX[i]);
        }
        final double INV_SQRT_PI = 0.56418958354775628695;
        // Built-in asymptotic matching: exact at x = 0 and as x -> inf
        return p / (1.0 + (1.0 / INV_SQRT_PI) * x);
    }
}
