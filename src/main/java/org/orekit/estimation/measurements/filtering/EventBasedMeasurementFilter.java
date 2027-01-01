/* Copyright 2022-2027 Romain Serra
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

import org.orekit.estimation.measurements.ObservedMeasurement;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.events.functions.EventFunction;

/**
 * Pre-processing sieve based on some event function.
 * @param <T> the type of the measurement
 * @author Romain Serra
 * @since 14.1
 */
public class EventBasedMeasurementFilter<T extends ObservedMeasurement<T>>
        implements MeasurementPredicateFactory, MeasurementFilter<T> {

    /** Event function used to filter out. */
    private final EventFunction eventFunction;

    /**
     * Constructor.
     * @param function event function
     */
    public EventBasedMeasurementFilter(final EventFunction function) {
        this.eventFunction = function;
    }

    /** {@inheritDoc} */
    @Override
    public void filter(final ObservedMeasurement<T> measurement, final SpacecraftState[] states) {
        if (!test(measurement, states)) {
            measurement.setEnabled(false);
        }
    }

    /** {@inheritDoc} */
    @Override
    public <W extends ObservedMeasurement<W>> boolean test(final ObservedMeasurement<W> observedMeasurement,
                                                           final SpacecraftState[] states) {
        return Arrays.stream(states).allMatch(spacecraftState -> eventFunction.value(spacecraftState) >= 0.);
    }
}
