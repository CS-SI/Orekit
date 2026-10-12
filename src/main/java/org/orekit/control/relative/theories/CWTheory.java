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
import org.orekit.orbits.Orbit;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.relative.TwoImpulseTransfer;
import org.orekit.propagation.relative.clohessywiltshire.ClohessyWiltshireProvider;
import org.orekit.propagation.relative.clohessywiltshire.ClohessyWiltshireRendezVous;
import org.orekit.propagation.relative.maneuver.ClohessyWiltshireManeuver;
import org.orekit.propagation.relative.maneuver.RelativeManeuver;
import org.orekit.utils.TimeStampedPVCoordinates;

/**
 * {@link RPOTheory} implementation using Clohessy-Wiltshire relative dynamics, valid for circular target orbits.
 *
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class CWTheory
    implements
    RPOTheory {

    /** Clohessy-Wiltshire relative motion provider. */
    private final ClohessyWiltshireProvider cwProvider;

    /**
     * Simple constructor.
     *
     * @param cwProvider Clohessy-Wiltshire relative motion provider.
     */
    public CWTheory(final ClohessyWiltshireProvider cwProvider) {
        this.cwProvider = cwProvider;
    }

    /** {@inheritDoc} */
    @Override
    public TwoImpulseTransfer rendezVous(final TimeStampedPVCoordinates currentWaypoint,
        final TimeStampedPVCoordinates nextWaypoint, final Orbit targetOrbit) {
        final LocalOrbitalFrame targetLof =
            new LocalOrbitalFrame(targetOrbit.getFrame(), LOFType.QSW, targetOrbit, LOFType.QSW.getName());
        return ClohessyWiltshireRendezVous.computeRendezVous(currentWaypoint, nextWaypoint, targetLof, targetOrbit);
    }

    /** {@inheritDoc} */
    @Override
    public RelativeManeuver getManeuver(final EventDetector firstImpulseTrigger, final Vector3D deltaV) {
        return new ClohessyWiltshireManeuver(firstImpulseTrigger, deltaV, cwProvider);
    }

    @Override
    public LOF getLOFTheory() {
        return LOFType.QSW;
    }

}
