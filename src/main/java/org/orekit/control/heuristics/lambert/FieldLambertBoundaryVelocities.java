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
package org.orekit.control.heuristics.lambert;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;

/**
 * Field counterpart of {@link LambertBoundaryVelocities}, holding the two velocity vectors of a Lambert arc.
 *
 * @param <T> type of the field elements
 * @author Jérôme Tabeaud
 * @since 14.0
 */
public class FieldLambertBoundaryVelocities<T extends CalculusFieldElement<T>> {

    /** Initial velocity vector. */
    private final FieldVector3D<T> initialVelocity;

    /** Terminal velocity vector. */
    private final FieldVector3D<T> terminalVelocity;

    /**
     * Constructor.
     * @param initialVelocity initial velocity
     * @param terminalVelocity terminal velocity
     */
    public FieldLambertBoundaryVelocities(final FieldVector3D<T> initialVelocity,
                                          final FieldVector3D<T> terminalVelocity) {
        this.initialVelocity = initialVelocity;
        this.terminalVelocity = terminalVelocity;
    }

    /**
     * Getter for the initial velocity vector.
     * @return initial velocity
     */
    public FieldVector3D<T> getInitialVelocity() {
        return initialVelocity;
    }

    /**
     * Getter for the terminal velocity vector.
     * @return terminal velocity
     */
    public FieldVector3D<T> getTerminalVelocity() {
        return terminalVelocity;
    }

    /**
     * Convert to a non-field instance.
     * @return boundary velocities with the real parts of the field vectors
     */
    public LambertBoundaryVelocities toLambertBoundaryVelocities() {
        return new LambertBoundaryVelocities(initialVelocity.toVector3D(), terminalVelocity.toVector3D());
    }

    /** {@inheritDoc} */
    @Override
    public String toString() {
        return "FieldLambertBoundaryVelocities{" +
                "initialVelocity=" + initialVelocity +
                ", terminalVelocity=" + terminalVelocity +
                '}';
    }
}
