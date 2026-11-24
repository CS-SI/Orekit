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
import org.orekit.orbits.FieldOrbit;
import org.orekit.utils.TimeStampedFieldPVCoordinates;

/**
 * Interface representing a natural circumnavigation trajectory of a chaser spacecraft around a target spacecraft.
 *
 * @param <T> type of the field elements
 * @see NaturalCircumnavigation
 * @author Romain Cuvillon
 * @author Jérôme Tabeaud
 * @author Nicolas Kaikati
 * @since 14.0
 */
public interface FieldNaturalCircumnavigation<T extends CalculusFieldElement<T>> {

    /**
     * Returns the chaser's orbit, in the frame of the target orbit, at the injection date.
     *
     * @return the chaser's orbit at the injection date.
     */
    FieldOrbit<T> getChaserOrbit();

    /**
     * Returns the chaser's PVT relative to the target in the specified LOF, at the injection date.
     *
     * @param outputLOF the LOF in which the chaser's PVT should be expressed.
     * @return the chaser's PVT relative to the target in the specified LOF.
     */
    TimeStampedFieldPVCoordinates<T> getChaserRelativePVCoordinates(LOF outputLOF);
}
