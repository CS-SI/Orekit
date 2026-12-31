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
package org.orekit.estimation.measurements.filtering;

import java.util.Arrays;
import java.util.function.Predicate;

import org.orekit.estimation.measurements.EstimatedMeasurementBase;
import org.orekit.estimation.measurements.GroundStation;
import org.orekit.estimation.measurements.ObservedMeasurement;
import org.orekit.frames.TopocentricFrame;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.events.functions.ElevationValueCrossingFunction;

/**
 * Elevation pre-processing filter.
 * @param <T> the type of the measurement
 * @author Bryan Cazabonne
 * @author David Soulard
 * @since 10.2
 */
public class ElevationFilter<T extends ObservedMeasurement<T>> implements MeasurementFilter<T> {

    /** Event function used to filter out. */
    private final ElevationValueCrossingFunction elevationFunction;

    /**
     * Constructor.
     * @param function elevation function
     * @since 14.1
     */
    public ElevationFilter(final ElevationValueCrossingFunction function) {
        this.elevationFunction = function;
    }

    /**
     * Constructor.
     * @param topocentricFrame considered by the filter
     * @param threshold minimum elevation for a measurements to be accepted, in radians
     * @since 14.0
     */
    public ElevationFilter(final TopocentricFrame topocentricFrame, final double threshold) {
        this(new ElevationValueCrossingFunction(null, topocentricFrame, threshold));
    }

    /**
     * Constructor.
     * @param station considered by the filter
     * @param threshold minimum elevation for a measurements to be accepted, in radians
     */
    public ElevationFilter(final GroundStation station, final double threshold) {
        this(station.getBaseFrame(), threshold);
    }

    /** {@inheritDoc} */
    @Override
    public void filter(final ObservedMeasurement<T> measurement, final SpacecraftState[] states) {
        if (!test(states)) {
            measurement.setEnabled(false);
        }
    }

    /**
     * Method building a predicate from the instance. Useful for measurement generation.
     * @param <W> measurement type
     * @return predicate
     */
    public <W extends ObservedMeasurement<W>> Predicate<EstimatedMeasurementBase<W>> toPredicate() {
        return estimatedMeasurementBase -> test(estimatedMeasurementBase.getStates());
    }

    /**
     * Method testing if all passed states are above required elevation.
     * @param states observables
     * @return filtering flag
     * @since 14.1
     */
    private boolean test(final SpacecraftState[] states) {
        return Arrays.stream(states).allMatch(spacecraftState -> elevationFunction.value(spacecraftState) >= 0.);
    }
}
