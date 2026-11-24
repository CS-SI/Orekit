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
import org.orekit.control.heuristics.lambert.FieldLambertBoundaryVelocities;
import org.orekit.frames.LOF;
import org.orekit.orbits.FieldOrbit;
import org.orekit.propagation.events.FieldEventDetector;
import org.orekit.propagation.relative.maneuver.FieldRelativeManeuver;
import org.orekit.propagation.relative.maneuver.FieldYamanakaAnkersenManeuver;
import org.orekit.propagation.relative.yamanakaankersen.FieldYamanakaAnkersenProvider;
import org.orekit.propagation.relative.yamanakaankersen.FieldYamanakaAnkersenRendezVous;
import org.orekit.propagation.relative.yamanakaankersen.YamanakaAnkersenProvider;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

/**
 * {@link FieldRPOTheory} implementation using Yamanaka-Ankersen relative dynamics, valid for elliptic target orbits.
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public class FieldYATheory<T extends CalculusFieldElement<T>> implements FieldRPOTheory<T> {

    /** Yamanaka-Ankersen relative motion provider. */
    private final FieldYamanakaAnkersenProvider<T> yaProvider;

    /**
     * Simple constructor.
     *
     * @param yaProvider Yamanaka-Ankersen provider of the chaser, used by the maneuvers built by this theory. Its
     *        target orbit is set by {@link #rendezVous}.
     */
    public FieldYATheory(final FieldYamanakaAnkersenProvider<T> yaProvider) {
        this.yaProvider = yaProvider;
    }

    /**
     * {@inheritDoc}
     * <p>
     * The provider's target orbit is set to {@code targetOrbit}, which must therefore be dated at the date of the
     * provider's initial chaser PVT (see {@link FieldYamanakaAnkersenProvider}).
     * </p>
     */
    @Override
    public FieldLambertBoundaryVelocities<T> rendezVous(final TimeStampedFieldPVCoordinates<T> currentWaypoint,
                                                        final TimeStampedFieldPVCoordinates<T> nextWaypoint,
                                                        final LOF waypointsLof,
                                                        final FieldOrbit<T> targetOrbit) {
        yaProvider.setTargetOrbit(targetOrbit);
        return new FieldYamanakaAnkersenRendezVous<T>().computeRendezVous(currentWaypoint, nextWaypoint,
                                                                          waypointsLof, targetOrbit);
    }

    /** {@inheritDoc} */
    @Override
    public FieldRelativeManeuver<T> getManeuver(final FieldEventDetector<T> firstImpulseTrigger,
                                                final FieldVector3D<T> deltaV) {
        return new FieldYamanakaAnkersenManeuver<>(firstImpulseTrigger, deltaV, yaProvider);
    }

    /** {@inheritDoc} */
    @Override
    public LOF getLOF() {
        return YamanakaAnkersenProvider.LOF_TYPE;
    }
}
