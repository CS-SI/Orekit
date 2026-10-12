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
import org.orekit.orbits.FieldOrbit;
import org.orekit.propagation.events.FieldEventDetector;
import org.orekit.propagation.relative.FieldTwoImpulseTransfer;
import org.orekit.propagation.relative.clohessywiltshire.FieldClohessyWiltshireProvider;
import org.orekit.propagation.relative.clohessywiltshire.FieldClohessyWiltshireRendezVous;
import org.orekit.propagation.relative.maneuver.FieldClohessyWiltshireManeuver;
import org.orekit.propagation.relative.maneuver.FieldRelativeManeuver;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

/**
 * {@link FieldRPOTheory} implementation using Clohessy-Wiltshire relative dynamics, valid for circular target orbits.
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldCWTheory<T extends CalculusFieldElement<T>>
    implements
    FieldRPOTheory<T> {

    /** Clohessy-Wiltshire relative motion provider. */
    private final FieldClohessyWiltshireProvider<T> cwProvider;

    /**
     * Simple constructor.
     *
     * @param cwProvider Clohessy-Wiltshire relative motion provider.
     */
    public FieldCWTheory(final FieldClohessyWiltshireProvider<T> cwProvider) {
        this.cwProvider = cwProvider;
    }

    /** {@inheritDoc} */
    @Override
    public FieldTwoImpulseTransfer<T> rendezVous(final TimeStampedFieldPVCoordinates<T> currentWaypoint,
        final TimeStampedFieldPVCoordinates<T> nextWaypoint, final FieldOrbit<T> targetOrbit) {
        final LocalOrbitalFrame targetLof =
            new LocalOrbitalFrame(targetOrbit.getFrame(), LOFType.QSW, targetOrbit.toOrbit(), LOFType.QSW.getName());
        return new FieldClohessyWiltshireRendezVous<T>().computeRendezVous(currentWaypoint, nextWaypoint, targetLof,
            targetOrbit);
    }

    /** {@inheritDoc} */
    @Override
    public FieldRelativeManeuver<T> getManeuver(final FieldEventDetector<T> firstImpulseTrigger,
        final FieldVector3D<T> deltaV) {
        return new FieldClohessyWiltshireManeuver<>(firstImpulseTrigger, deltaV, cwProvider);
    }

    @Override
    public LOF getLOFTheory() {
        return LOFType.QSW;
    }

}
