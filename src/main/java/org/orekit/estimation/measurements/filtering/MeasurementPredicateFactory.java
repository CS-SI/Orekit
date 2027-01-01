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

import java.util.function.Predicate;

import org.orekit.estimation.measurements.EstimatedMeasurementBase;
import org.orekit.estimation.measurements.ObservedMeasurement;
import org.orekit.propagation.SpacecraftState;

/**
 * Interface for generating measurement predicate.
 * @author Romain Serra
 * @since 14.1
 */
@FunctionalInterface
public interface MeasurementPredicateFactory {

    /**
     * Method building a predicate from the instance. Useful for measurement generation too.
     * @param <T> measurement type
     * @return predicate
     */
    default <T extends ObservedMeasurement<T>> Predicate<EstimatedMeasurementBase<T>> toPredicate() {
        return estimatedMeasurementBase -> test(estimatedMeasurementBase.getObservedMeasurement(),
                estimatedMeasurementBase.getStates());
    }

    /**
     * Method evaluating if observation and observable pass the test.
     * @param <T> measurement type
     * @param observedMeasurement observed measurement
     * @param states observables
     * @return filtering flag
     */
    <T extends ObservedMeasurement<T>> boolean test(ObservedMeasurement<T> observedMeasurement, SpacecraftState[] states);
}
