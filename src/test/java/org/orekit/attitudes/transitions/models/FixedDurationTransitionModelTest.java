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
package org.orekit.attitudes.transitions.models;

import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.geometry.euclidean.threed.RotationOrder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.orekit.Utils;
import org.orekit.attitudes.Attitude;
import org.orekit.attitudes.AttitudeProvider;
import org.orekit.attitudes.LofOffset;
import org.orekit.attitudes.transitions.providers.AttitudeTransitionProvider;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOFType;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.SpacecraftState;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.AngularDerivativesFilter;
import org.orekit.utils.Constants;

import java.util.stream.Stream;

/**
 * Unit tests for {@link AbstractFixedDurationTransitionModel}, run on {@link TanyginTransitionModel}.
 * @author Jérôme Tabeaud
 */
class FixedDurationTransitionModelTest {

    /** Transition duration (s). */
    private static final double DURATION = 60.0;

    /** Switch date. */
    private AbsoluteDate t0;

    /** Inertial reference frame. */
    private Frame frame;

    /** Orbit of the spacecraft state at the switch event. */
    private Orbit orbit;

    /** Trajectory of the queries, distinct from the orbit of the spacecraft state. */
    private Orbit queryOrbit;

    /** Attitude law before the switch. */
    private AttitudeProvider past;

    /** Attitude law after the switch. */
    private AttitudeProvider future;

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
        t0         = new AbsoluteDate(2024, 1, 1, 0, 0, 0.0, TimeScalesFactory.getUTC());
        frame      = FramesFactory.getEME2000();
        orbit      = new KeplerianOrbit(7.0e6, 0.01, 1.0, 0.0, 0.0, 0.0, PositionAngleType.TRUE,
                                        frame, t0, Constants.WGS84_EARTH_MU);
        queryOrbit = new KeplerianOrbit(7.0e6, 0.01, 1.2, 0.0, 0.3, 0.0, PositionAngleType.TRUE,
                                        frame, t0, Constants.WGS84_EARTH_MU);
        past       = new LofOffset(frame, LOFType.LVLH_CCSDS);
        future     = new LofOffset(frame, LOFType.LVLH_CCSDS, RotationOrder.XYZ, 0.6, 0.2, 0.0);
    }

    static Stream<Arguments> invalidDurations() {
        return Stream.of("Tanygin")
                     .flatMap(name -> Stream.of(0.0, -10.0, Double.NaN, Double.POSITIVE_INFINITY)
                                            .map(duration -> Arguments.of(name, duration)));
    }

    /** The duration must be strictly positive and finite. */
    @ParameterizedTest
    @MethodSource("invalidDurations")
    void testInvalidDurationThrows(final String name, final double duration) {
        final OrekitException oe = Assertions.assertThrows(OrekitException.class,
                                                           () -> model(name, duration, AngularDerivativesFilter.USE_R));
        Assertions.assertEquals(OrekitMessages.NOT_STRICTLY_POSITIVE, oe.getSpecifier());
    }

    /** The interpolation filter is mandatory. */
    @ParameterizedTest
    @ValueSource(strings = {"Tanygin"})
    void testNullFilterThrows(final String name) {
        Assertions.assertThrows(NullPointerException.class, () -> model(name, DURATION, null));
    }

    /** Accessors, and copy with a configured PVCoordinates provider. */
    @ParameterizedTest
    @ValueSource(strings = {"Tanygin"})
    void testAccessorsAndWithPVCoordinatesProvider(final String name) {
        // GIVEN
        final AbstractFixedDurationTransitionModel<?> model = model(name, DURATION, AngularDerivativesFilter.USE_RR);

        // WHEN
        final AbstractFixedDurationTransitionModel<?> configured = model.withPVCoordinatesProvider(orbit);

        // THEN
        Assertions.assertTrue(model.isFixedDuration());
        Assertions.assertEquals(DURATION, model.getTransitionDuration(), 0.0);
        Assertions.assertNull(model.getPVCoordinatesProvider());
        Assertions.assertSame(model.getClass(), configured.getClass());
        Assertions.assertEquals(DURATION, configured.getTransitionDuration(), 0.0);
        Assertions.assertEquals(AngularDerivativesFilter.USE_RR, filter(configured));
        Assertions.assertSame(orbit, configured.getPVCoordinatesProvider());
        Assertions.assertNull(configured.withPVCoordinatesProvider(null).getPVCoordinatesProvider());
    }

    static Stream<Arguments> modelsAndDirections() {
        return Stream.of("Tanygin")
                     .flatMap(name -> Stream.of(true, false).map(forward -> Arguments.of(name, forward)));
    }

    /** Without a configured provider, the opposite law is sampled with the provider of each query. */
    @ParameterizedTest
    @MethodSource("modelsAndDirections")
    void testOppositeLawSampledAtQuery(final String name, final boolean forward) {
        // GIVEN - the anchor is the attitude of the state, on the active law at the switch event
        final AttitudeProvider anchorLaw   = forward ? past : future;
        final AttitudeProvider oppositeLaw = forward ? future : past;
        final SpacecraftState state = new SpacecraftState(orbit, anchorLaw.getAttitude(orbit, t0, frame));
        final AbsoluteDate oppositeDate = t0.shiftedBy(forward ? DURATION : -DURATION);

        // WHEN
        final AttitudeTransitionProvider slew =
            model(name, DURATION, AngularDerivativesFilter.USE_RRA).withBoundaries(past, future, state, forward);

        // THEN - the window ends on the opposite law along the query trajectory, not along the state orbit
        final Attitude estimate = forward ? slew.getEndAttitude() : slew.getStartAttitude();
        final Attitude expected = oppositeLaw.getAttitude(queryOrbit, oppositeDate, frame);
        Assertions.assertTrue(Rotation.distance(estimate.getRotation(), expected.getRotation()) > 1.0e-2);
        Assertions.assertEquals(0.0, Rotation.distance(expected.getRotation(),
                                                       slew.getAttitude(queryOrbit, oppositeDate, frame).getRotation()),
                                1.0e-12);
        Assertions.assertEquals(0.0, Rotation.distance(state.getAttitude().getRotation(),
                                                       slew.getAttitude(queryOrbit, t0, frame).getRotation()),
                                1.0e-12);
        Assertions.assertEquals(DURATION, slew.getMaxDate().durationFrom(slew.getMinDate()), 0.0);
    }

    /** With a configured provider, the opposite law sampled at event time is definitive. */
    @ParameterizedTest
    @ValueSource(strings = {"Tanygin"})
    void testConfiguredProviderIsDefinitive(final String name) {
        // GIVEN
        final SpacecraftState state = new SpacecraftState(orbit, past.getAttitude(orbit, t0, frame));
        final AbsoluteDate end = t0.shiftedBy(DURATION);

        // WHEN
        final AttitudeTransitionProvider slew = model(name, DURATION, AngularDerivativesFilter.USE_RRA)
                                                .withPVCoordinatesProvider(orbit)
                                                .withBoundaries(past, future, state, true);

        // THEN - the query trajectory is ignored
        final Rotation expected = future.getAttitude(orbit, end, frame).getRotation();
        Assertions.assertEquals(0.0, Rotation.distance(expected, slew.getEndAttitude().getRotation()), 1.0e-15);
        Assertions.assertEquals(0.0, Rotation.distance(expected, slew.getAttitude(queryOrbit, end, frame).getRotation()),
                                1.0e-12);
    }

    private static AbstractFixedDurationTransitionModel<?> model(final String name, final double duration,
                                                                 final AngularDerivativesFilter filter) {
        return switch (name) {
            case "Tanygin" -> new TanyginTransitionModel(duration, filter);
            default        -> throw new IllegalArgumentException(name);
        };
    }

    private static AngularDerivativesFilter filter(final AbstractFixedDurationTransitionModel<?> model) {
        return ((TanyginTransitionModel) model).getAngularDerivativesFilter();
    }

}
