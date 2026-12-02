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
package org.orekit.propagation.relative.maneuver;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.orekit.orbits.FieldOrbit;
import org.orekit.propagation.events.FieldDetectorModifier;
import org.orekit.propagation.relative.FieldRelativeProvider;

/**
 * Interface for implementing an impulse relative maneuver.
 *
 * @param <T> type of the field element
 * @author Romain Cuvillon
 * @since 14.0
 */
public interface FieldRelativeManeuver<T extends CalculusFieldElement<T>> extends FieldDetectorModifier<T> {

    /** Getter for the ΔV vector of the maneuver.
     *
     * @return The ΔV vector of the maneuver, expressed in the provider's local orbital frame.
     */
    FieldVector3D<T> getDeltaV();

    /** Getter for the relative provider.
     *
     * @return relative motion provider.
     */
    FieldRelativeProvider<T> getRelativeProvider();

    /**
     * Reset the true anomaly of the provider's target orbit to the one of the given target orbit, at the maneuver date.
     * <p>
     * Called when the maneuver is applied. The default implementation does nothing, for models not depending on the
     * target's anomaly (e.g. Clohessy-Wiltshire).
     * </p>
     *
     * @param orbit orbit of the target.
     */
    default void resetTrueAnomalyAtManeuver(final FieldOrbit<T> orbit) {
    }
}
