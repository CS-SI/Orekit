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

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.orekit.frames.LOF;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Forced motion defined by a user-provided list of waypoints, expressed in a given local orbital frame.
 * <p>
 * Only the date and the position of the provided {@link TimeStampedPVCoordinates} are used: the velocity is computed
 * later, when the maneuvers are determined, and the acceleration is ignored. The waypoints returned by
 * {@link #waypoints()} therefore have a zero velocity.
 * </p>
 * <p>This can typically be used to chain multiple {@link ForcedMotion} segments: concatenate the waypoints of each
 * {@link ForcedMotion}, retrieved in a common local orbital frame with
 * {@link ForcedMotion#waypoints(LOF, org.orekit.orbits.Orbit) waypoints(LOF, Orbit)} (typically the one of the
 * relative motion theory), taking care to have coherent dates, and feed the global list to a {@link CustomMotion}
 * built with that same local orbital frame.</p>
 *
 * @author Jérôme Tabeaud
 * @since 14.0
 */
public class CustomMotion extends AbstractForcedMotion {

    /** Waypoints (only date and position are used). */
    private final List<TimeStampedPVCoordinates> pvCoordinates;

    /**
     * Simple constructor.
     * <p>
     * Only the date and the position of the given coordinates are used. The velocity is computed later and the
     * acceleration is ignored.
     * </p>
     *
     * @param pvCoordinates waypoints of the chaser
     * @param lof           local orbital frame in which the waypoints are expressed
     */
    public CustomMotion(final List<TimeStampedPVCoordinates> pvCoordinates,
                        final LOF lof) {
        super(lof);
        this.pvCoordinates = new ArrayList<>(pvCoordinates);
    }

    /** {@inheritDoc} */
    @Override
    public List<TimeStampedPVCoordinates> waypoints() {
        final List<TimeStampedPVCoordinates> waypoints = new ArrayList<>(pvCoordinates.size());
        for (final TimeStampedPVCoordinates pv : pvCoordinates) {
            waypoints.add(new TimeStampedPVCoordinates(pv.getDate(), pv.getPosition(), Vector3D.ZERO));
        }
        return waypoints;
    }
}
