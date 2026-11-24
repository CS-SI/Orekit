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
package org.orekit.control.relative.theories;

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.orekit.control.heuristics.lambert.LambertBoundaryVelocities;
import org.orekit.frames.LOF;
import org.orekit.orbits.Orbit;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.relative.maneuver.RelativeManeuver;
import org.orekit.propagation.relative.maneuver.YamanakaAnkersenManeuver;
import org.orekit.propagation.relative.yamanakaankersen.YamanakaAnkersenProvider;
import org.orekit.propagation.relative.yamanakaankersen.YamanakaAnkersenRendezVous;
import org.orekit.utils.TimeStampedPVCoordinates;

/**
 * {@link RPOTheory} implementation using Yamanaka-Ankersen relative dynamics, valid for elliptic target orbits.
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class YATheory implements RPOTheory {

    /** Yamanaka-Ankersen relative motion provider. */
    private final YamanakaAnkersenProvider yaProvider;

    /**
     * Simple constructor.
     *
     * @param yaProvider Yamanaka-Ankersen provider of the chaser, used by the maneuvers built by this theory. Its
     *        target orbit is set by {@link #rendezVous}.
     */
    public YATheory(final YamanakaAnkersenProvider yaProvider) {
        this.yaProvider = yaProvider;
    }

    /**
     * {@inheritDoc}
     * <p>
     * The provider's target orbit is set to {@code targetOrbit}, which must therefore be dated at the date of the
     * provider's initial chaser PVT (see {@link YamanakaAnkersenProvider}).
     * </p>
     */
    @Override
    public LambertBoundaryVelocities rendezVous(final TimeStampedPVCoordinates currentWaypoint,
                                                final TimeStampedPVCoordinates nextWaypoint,
                                                final LOF waypointsLof,
                                                final Orbit targetOrbit) {
        yaProvider.setTargetOrbit(targetOrbit);
        return YamanakaAnkersenRendezVous.computeRendezVous(currentWaypoint, nextWaypoint, waypointsLof, targetOrbit);
    }

    /** {@inheritDoc} */
    @Override
    public RelativeManeuver getManeuver(final EventDetector firstImpulseTrigger,
                                        final Vector3D deltaV) {
        return new YamanakaAnkersenManeuver(firstImpulseTrigger, deltaV, yaProvider);
    }

    /** {@inheritDoc} */
    @Override
    public LOF getLOF() {
        return YamanakaAnkersenProvider.LOF_TYPE;
    }
}
