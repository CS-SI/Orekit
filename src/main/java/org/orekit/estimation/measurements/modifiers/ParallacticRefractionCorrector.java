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
import org.hipparchus.util.MathUtils;


/**
 * Class correcting elevation with so-called parallactic refraction.
 * <p>
 * This class implements equation (14) in Kaplan, Atmospheric Refraction of Light from Nearby Objects in Space,
 * itself coming from: Nugent, L. J., and Condon, R. J., 1966, “Velocity Aberration and Atmospheric Refraction in Satellite
 * Laser Communication Experiments,” Applied Optics, Vol. 5, pp. 1832–1837.
 * </p>
 *
 * @author Romain Serra
 * @since 14.0.1
 */
public class ParallacticRefractionCorrector {

    /** Default altitude of the troposphere in meters (m). */
    static final double DEFAULT_TROPOSPHERE_ALTITUDE = 8e3;

    /** Default refraction index. */
    static final double DEFAULT_REFRACTION_INDEX = 1.000292;

    /** Altitude of the troposphere in meters (m). */
    private final double troposphereAltitude;

    /** Refraction index. */
    private final double refractionIndex;

    /** Simple constructor. */
    public ParallacticRefractionCorrector() {
        this(DEFAULT_TROPOSPHERE_ALTITUDE, DEFAULT_REFRACTION_INDEX);
    }

    /** Constructor.
     * @param troposphereAltitude altitude of the troposphere in meters
     * @param refractionIndex refraction index
     */
    public ParallacticRefractionCorrector(final double troposphereAltitude, final double refractionIndex) {
        this.troposphereAltitude = troposphereAltitude;
        this.refractionIndex = refractionIndex;
    }

    public double computeCorrection(final double elevation, final double distance) {
        final double flatEarthAltitude = FastMath.sin(elevation) * distance;
        final double ratio = flatEarthAltitude / troposphereAltitude;
        return (1. - refractionIndex) * FastMath.tan(MathUtils.SEMI_PI - elevation) * (FastMath.exp(-ratio) - 1.) / ratio;
    }

}
