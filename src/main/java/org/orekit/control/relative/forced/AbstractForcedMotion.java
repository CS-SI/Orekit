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

import org.orekit.frames.LOF;
import org.orekit.orbits.Orbit;
import org.orekit.utils.PVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Base implementation of {@link ForcedMotion}, holding the native local orbital frame of the waypoints.
 * <p>
 * Implementations only have to compute the waypoints in their native local orbital frame, the conversion to another
 * local orbital frame being handled here.
 * </p>
 * <p>
 * See {@link FieldAbstractForcedMotion} for the field equivalent of this class.
 * </p>
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public abstract class AbstractForcedMotion implements ForcedMotion {

    /** Local orbital frame of the target in which the waypoints are expressed. */
    private final LOF lof;

    /**
     * Simple constructor.
     *
     * @param lof local orbital frame of the target in which the waypoints are expressed.
     */
    protected AbstractForcedMotion(final LOF lof) {
        this.lof = lof;
    }

    /** {@inheritDoc} */
    @Override
    public LOF getLOF() {
        return lof;
    }

    /** {@inheritDoc} */
    @Override
    public List<TimeStampedPVCoordinates> waypoints(final LOF outputLof,
                                                    final Orbit targetOrbit) {
        final List<TimeStampedPVCoordinates> converted = new ArrayList<>();
        for (final TimeStampedPVCoordinates waypoint : waypoints()) {
            final PVCoordinates pvTarget = targetOrbit.getPVCoordinates(waypoint.getDate(), targetOrbit.getFrame());
            converted.add(LOF.transformFromLOFInToLOFOut(lof, outputLof, waypoint.getDate(), pvTarget)
                             .transformPVCoordinates(waypoint));
        }
        return converted;
    }
}
