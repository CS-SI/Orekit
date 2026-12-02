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

import org.hipparchus.CalculusFieldElement;
import org.orekit.frames.LOF;
import org.orekit.orbits.FieldOrbit;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Field counterpart of {@link AbstractForcedMotion}.
 *
 * @param <T> field type.
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public abstract class FieldAbstractForcedMotion<T extends CalculusFieldElement<T>> implements FieldForcedMotion<T> {

    /** Local orbital frame of the target in which the waypoints are expressed. */
    private final LOF lof;

    /**
     * Simple constructor.
     *
     * @param lof local orbital frame of the target in which the waypoints are expressed.
     */
    protected FieldAbstractForcedMotion(final LOF lof) {
        this.lof = lof;
    }

    /** {@inheritDoc} */
    @Override
    public LOF getLOF() {
        return lof;
    }

    /** {@inheritDoc} */
    @Override
    public List<TimeStampedFieldPVCoordinates<T>> waypoints(final LOF outputLof,
                                                            final FieldOrbit<T> targetOrbit) {
        final List<TimeStampedFieldPVCoordinates<T>> converted = new ArrayList<>();
        for (final TimeStampedFieldPVCoordinates<T> waypoint : waypoints()) {
            final FieldPVCoordinates<T> pvTarget = targetOrbit.getPVCoordinates(waypoint.getDate(),
                                                                                targetOrbit.getFrame());
            converted.add(LOF.transformFromLOFInToLOFOut(lof, outputLof, waypoint.getDate(), pvTarget)
                             .transformPVCoordinates(waypoint));
        }
        return converted;
    }

}
