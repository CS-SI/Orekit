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
package org.orekit.control.relative.natural;

import org.hipparchus.CalculusFieldElement;
import org.orekit.frames.LOF;
import org.orekit.frames.LOFType;
import org.orekit.orbits.FieldOrbit;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

/**
 * Base class for natural circumnavigation trajectories.
 * <p>
 * The chaser's orbit is defined in the target's frame, at the injection date, which is the date of the chaser's orbit.
 * The chaser's relative PVT is derived from the chaser's and target's orbits at that same date, the target orbit being
 * shifted to that date with a Keplerian model.
 * </p>
 *
 * @param <T> type of the field elements
 * @see AbstractNaturalCircumnavigation
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public abstract class FieldAbstractNaturalCircumnavigation<T extends CalculusFieldElement<T>> implements FieldNaturalCircumnavigation<T> {

    /** Target's orbit. */
    private final FieldOrbit<T> targetOrbit;

    /** Chaser's orbit, in the target's frame. */
    private final FieldOrbit<T> chaserOrbit;

    /** Chaser's PVT relative to the target in the QSW frame, at the injection date. */
    private final TimeStampedFieldPVCoordinates<T> relativeChaserPVT;

    /**
     * Constructor.
     *
     * @param targetOrbit target's orbit
     * @param chaserOrbit chaser's orbit, defined in the target's frame
     */
    protected FieldAbstractNaturalCircumnavigation(final FieldOrbit<T> targetOrbit, final FieldOrbit<T> chaserOrbit) {
        this.targetOrbit = targetOrbit;
        this.chaserOrbit = chaserOrbit;
        final FieldAbsoluteDate<T> injectionDate = chaserOrbit.getDate();
        final TimeStampedFieldPVCoordinates<T> targetPV =
            targetOrbit.getPVCoordinates(injectionDate, targetOrbit.getFrame());
        this.relativeChaserPVT =
            LOFType.QSW.transformFromInertial(injectionDate, targetPV)
                .transformPVCoordinates(chaserOrbit.getPVCoordinates());
    }

    /** {@inheritDoc} */
    @Override
    public FieldOrbit<T> getChaserOrbit() {
        return chaserOrbit;
    }

    /** {@inheritDoc} */
    @Override
    public TimeStampedFieldPVCoordinates<T> getChaserRelativePVCoordinates(final LOF outputLOF) {
        final FieldAbsoluteDate<T> injectionDate = relativeChaserPVT.getDate();
        final TimeStampedFieldPVCoordinates<T> targetPV =
            targetOrbit.getPVCoordinates(injectionDate, targetOrbit.getFrame());
        return LOF.transformFromLOFInToLOFOut(LOFType.QSW, outputLOF, injectionDate, targetPV)
            .transformPVCoordinates(relativeChaserPVT);
    }
}
