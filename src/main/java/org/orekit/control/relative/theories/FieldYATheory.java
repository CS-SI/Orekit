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

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.orekit.frames.LOF;
import org.orekit.frames.LOFType;
import org.orekit.frames.LocalOrbitalFrame;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.FieldOrbit;
import org.orekit.orbits.OrbitParamsType;
import org.orekit.propagation.analytical.FieldKeplerianPropagator;
import org.orekit.propagation.events.FieldEventDetector;
import org.orekit.propagation.relative.FieldTwoImpulseTransfer;
import org.orekit.propagation.relative.maneuver.FieldRelativeManeuver;
import org.orekit.propagation.relative.maneuver.FieldYamanakaAnkersenManeuver;
import org.orekit.propagation.relative.yamanakaankersen.FieldYamanakaAnkersenProvider;
import org.orekit.propagation.relative.yamanakaankersen.FieldYamanakaAnkersenRendezVous;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

/**
 * {@link FieldRPOTheory} implementation using Yamanaka-Ankersen relative
 * dynamics, valid for eccentric target orbits.
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldYATheory<T extends CalculusFieldElement<T>>
        implements FieldRPOTheory<T> {

    /** Yamanaka-Ankersen relative motion provider. */
    private final FieldYamanakaAnkersenProvider<T> yaProvider;

    /**
     * Simple constructor.
     *
     * @param yaProvider Yamanaka-Ankersen relative motion provider.
     */
    public FieldYATheory(final FieldYamanakaAnkersenProvider<T> yaProvider) {
        this.yaProvider = yaProvider;
    }

    /** {@inheritDoc} */
    @Override
    public FieldTwoImpulseTransfer<T> rendezVous(final TimeStampedFieldPVCoordinates<T> currentWaypoint,
            final TimeStampedFieldPVCoordinates<T> nextWaypoint, final FieldOrbit<T> targetOrbit) {
        yaProvider.setTargetOrbit(targetOrbit);

        // Analytically propagate the Keplerian target orbit to the current
        // waypoint's date, since the
        // Yamanaka-Ankersen equations need the true anomaly at that very date
        // (unlike Clohessy-Wiltshire,
        // whose mean motion does not depend on the epoch).
        final FieldKeplerianPropagator<T> propagator = new FieldKeplerianPropagator<>(targetOrbit);
        final FieldKeplerianOrbit<T> orbitAtCurrentWaypoint = (FieldKeplerianOrbit<T>) OrbitParamsType.KEPLERIAN
                .convertType(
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
                orbitAtCurrentWaypoint.toOrbit(),
                LOFType.QSW.getName());

        return new FieldYamanakaAnkersenRendezVous<T>()
                .computeRendezVous(currentWaypoint, nextWaypoint, chaserFrame,
                        orbitAtCurrentWaypoint, propagator);
    }

    /** {@inheritDoc} */
    @Override
    public FieldRelativeManeuver<T> getManeuver(final FieldEventDetector<T> firstImpulseTrigger,
            final FieldVector3D<T> deltaV) {
        return new FieldYamanakaAnkersenManeuver<>(firstImpulseTrigger, deltaV, yaProvider);
    }

    @Override
    public LOF getLOFTheory() {
        return LOFType.LVLH_CCSDS;
    }

}
