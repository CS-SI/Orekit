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
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.orekit.frames.LOF;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

import java.util.ArrayList;
import java.util.List;

/**
 * Field counterpart of {@link CustomMotion}.
 *
 * @param <T> field type.
 * @author Jérôme Tabeaud
 * @since 14.0
 */
public class FieldCustomMotion<T extends CalculusFieldElement<T>> extends FieldAbstractForcedMotion<T> {

    /** Waypoints (only date and position are used). */
    private final List<TimeStampedFieldPVCoordinates<T>> pvCoordinates;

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
    public FieldCustomMotion(final List<TimeStampedFieldPVCoordinates<T>> pvCoordinates,
                             final LOF lof) {
        super(lof);
        this.pvCoordinates = new ArrayList<>(pvCoordinates);
    }

    /** {@inheritDoc} */
    @Override
    public List<TimeStampedFieldPVCoordinates<T>> waypoints() {
        final List<TimeStampedFieldPVCoordinates<T>> waypoints = new ArrayList<>(pvCoordinates.size());
        for (final TimeStampedFieldPVCoordinates<T> pv : pvCoordinates) {
            waypoints.add(new TimeStampedFieldPVCoordinates<>(pv.getDate(),
                new FieldPVCoordinates<>(pv.getPosition(), FieldVector3D.getZero(pv.getDate().getField()))));
        }
        return waypoints;
    }

}
