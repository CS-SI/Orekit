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
package org.orekit.propagation.relative;

import org.hipparchus.CalculusFieldElement;
import org.orekit.frames.FieldTransform;
import org.orekit.frames.Frame;
import org.orekit.frames.LOF;
import org.orekit.orbits.FieldOrbit;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

/**
 * Abstraction class for Field RelativeProvider.
 *
 * @param <T> Any scalar field.
 * @author Romain Cuvillon
 * @since 14.0
 */
public abstract class FieldAbstractRelativeProvider<T extends CalculusFieldElement<T>>
                implements FieldRelativeProvider<T> {

    /**
     * Additional equations name.
     */
    private final String additionalEquationsName;

    /**
     * Initial chaser PVT in the target's LOF.
     */
    private TimeStampedFieldPVCoordinates<T> initialChaserPVTLof;

    /**
     * Target's orbit.
     */
    private FieldOrbit<T> targetOrbit;

    /**
     * Local Orbital Frame.
     */
    private final LOF lof;

    /**
     * Builds a new RelativeProvider object from the target orbit and an initial PVT of the chaser.
     *
     * @param targetOrbit             Target orbit
     * @param initialChaserPVTLof     Chaser PVT in the target's local orbital frame {@code lof}
     * @param additionalEquationsName Additional equations name
     * @param lof                     Local Orbital Frame
     */
    public FieldAbstractRelativeProvider(final FieldOrbit<T> targetOrbit,
                                         final TimeStampedFieldPVCoordinates<T> initialChaserPVTLof,
                                         final String additionalEquationsName,
                                         final LOF lof) {
        this.targetOrbit             = targetOrbit;
        this.initialChaserPVTLof     = initialChaserPVTLof;
        this.additionalEquationsName = additionalEquationsName;
        this.lof                     = lof;
    }

    /**
     * Builds a new RelativeProvider object from the target orbit and an initial PVT of the chaser expressed in
     * the given input frame.
     * <p>
     * The conversion to the target's LOF is performed at the date of {@code initialChaserPVT}, the target being
     * shifted to that date from {@code targetOrbit} with a Keplerian model ({@link org.orekit.orbits.FieldOrbit#getPVCoordinates(FieldAbsoluteDate, Frame)}). The input frame is
     * expected to be inertial; for a PVT already expressed in a local orbital frame of the target, use
     * {@link org.orekit.frames.LOF#transformFromLOFInToLOFOut} and the constructor taking a PVT in the LOF.
     * </p>
     *
     * @param targetOrbit             Target orbit
     * @param initialChaserPVT        Chaser PVT in the input frame
     * @param inputPVTFrame           Input frame for the initial chaser PVT
     * @param additionalEquationsName Additional equations name
     * @param lof                     Local Orbital Frame
     */
    public FieldAbstractRelativeProvider(final FieldOrbit<T> targetOrbit,
                                         final TimeStampedFieldPVCoordinates<T> initialChaserPVT,
                                         final Frame inputPVTFrame,
                                         final String additionalEquationsName,
                                         final LOF lof) {
        // Copy input parameters
        this.targetOrbit             = targetOrbit;
        this.additionalEquationsName = additionalEquationsName;
        this.lof                     = lof;

        // Transform PV from input frame to inertial frame of target Orbit, at the chaser date.
        final FieldAbsoluteDate<T> chaserDate = initialChaserPVT.getDate();
        final FieldTransform<T> inputFrameToInertial = inputPVTFrame.getTransformTo(targetOrbit.getFrame(), chaserDate);
        final TimeStampedFieldPVCoordinates<T> pvInertial = inputFrameToInertial.transformPVCoordinates(initialChaserPVT);

        // Transform and set PV from inertial to target's LOF, the target being shifted to the chaser date (Keplerian).
        final FieldPVCoordinates<T> targetPV = targetOrbit.getPVCoordinates(chaserDate, targetOrbit.getFrame());
        setInitialChaserPVTLof(getLOF().transformFromInertial(chaserDate, targetPV).transformPVCoordinates(pvInertial));
    }

    /** {@inheritDoc}. */
    @Override
    public LOF getLOF() {
        return lof;
    }

    /** {@inheritDoc}. */
    @Override
    public void setInitialChaserPVTLof(final TimeStampedFieldPVCoordinates<T> initialChaserPVTLof) {
        this.initialChaserPVTLof = initialChaserPVTLof;
    }

    /** {@inheritDoc}. */
    @Override
    public TimeStampedFieldPVCoordinates<T> getInitialChaserPVTLof() {
        return initialChaserPVTLof;
    }

    /** {@inheritDoc}. */
    @Override
    public String getName() {
        return additionalEquationsName;
    }

    /** {@inheritDoc}. */
    @Override
    public FieldOrbit<T> getTargetOrbit() {
        return targetOrbit;
    }

    /** {@inheritDoc}. */
    @Override
    public void setTargetOrbit(final FieldOrbit<T> targetOrbit) {
        this.targetOrbit = targetOrbit;
    }
}
