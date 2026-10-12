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
import org.orekit.frames.LOF;
import org.orekit.frames.LOFType;
import org.orekit.frames.LocalOrbitalFrame;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.OrbitParamsType;
import org.orekit.propagation.analytical.KeplerianPropagator;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.relative.TwoImpulseTransfer;
import org.orekit.propagation.relative.maneuver.RelativeManeuver;
import org.orekit.propagation.relative.maneuver.YamanakaAnkersenManeuver;
import org.orekit.propagation.relative.yamanakaankersen.YamanakaAnkersenProvider;
import org.orekit.propagation.relative.yamanakaankersen.YamanakaAnkersenRendezVous;
import org.orekit.utils.TimeStampedPVCoordinates;

/**
 * {@link RPOTheory} implementation using Yamanaka-Ankersen relative dynamics,
 * valid for eccentric target orbits.
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class YATheory
        implements RPOTheory {

    /** Yamanaka-Ankersen relative motion provider. */
    private final YamanakaAnkersenProvider yaProvider;

    /**
     * Simple constructor.
     *
     * @param yaProvider Yamanaka-Ankersen relative motion provider.
     */
    public YATheory(final YamanakaAnkersenProvider yaProvider) {
        this.yaProvider = yaProvider;
    }

    /** {@inheritDoc} */
    @Override
    public TwoImpulseTransfer rendezVous(final TimeStampedPVCoordinates currentWaypoint,
            final TimeStampedPVCoordinates nextWaypoint, final Orbit targetOrbit) {
        yaProvider.setTargetOrbit(targetOrbit);

        // Analytically propagate the Keplerian target orbit to the current waypoint's
        // date, since the
        // Yamanaka-Ankersen equations need the true anomaly at that very date (unlike
        // Clohessy-Wiltshire,
        // whose mean motion does not depend on the epoch).
        final KeplerianPropagator propagator = new KeplerianPropagator(targetOrbit);
        final KeplerianOrbit orbitAtCurrentWaypoint = (KeplerianOrbit) OrbitParamsType.KEPLERIAN.convertType(
                propagator.propagate(currentWaypoint.getDate()).getOrbit());

        // currentWaypoint/nextWaypoint are expressed with the standard (rBar,
        // vBar, outOfPlane) convention used
        // throughout the waypoints package, i.e. in QSW ; the Yamanaka-Ankersen
        // equations themselves still need the
        // genuine LVLH_CCSDS convention, so the chaser's input frame is
        // declared as QSW here and Orekit's own
        // LOF-to-LOF transform (triggered internally by computeRendezVous)
        // performs the adaptation.
        final LocalOrbitalFrame chaserFrame = new LocalOrbitalFrame(targetOrbit.getFrame(), LOFType.QSW,
                orbitAtCurrentWaypoint,
                LOFType.QSW.getName());

        return YamanakaAnkersenRendezVous
                .computeRendezVous(currentWaypoint, nextWaypoint, chaserFrame,
                        orbitAtCurrentWaypoint, propagator);
    }

    /** {@inheritDoc} */
    @Override
    public RelativeManeuver getManeuver(final EventDetector firstImpulseTrigger, final Vector3D deltaV) {
        return new YamanakaAnkersenManeuver(firstImpulseTrigger, deltaV, yaProvider);
    }

    @Override
    public LOF getLOFTheory() {
        return LOFType.LVLH_CCSDS;
    }

}
