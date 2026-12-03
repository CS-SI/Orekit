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
package org.orekit.attitudes;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.geometry.euclidean.threed.RotationConvention;
import org.hipparchus.geometry.euclidean.threed.RotationOrder;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.ode.events.Action;
import org.hipparchus.ode.nonstiff.AdaptiveStepsizeIntegrator;
import org.hipparchus.ode.nonstiff.DormandPrince853Integrator;
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.orekit.Utils;
import org.orekit.attitudes.transitions.models.TanyginTransitionModel;
import org.orekit.attitudes.transitions.models.AttitudeTransitionModel;
import org.orekit.attitudes.transitions.models.FixedDurationTransitionModel;
import org.orekit.attitudes.transitions.providers.AttitudeTransitionProvider;
import org.orekit.bodies.CelestialBodyFactory;
import org.orekit.bodies.GeodeticPoint;
import org.orekit.bodies.OneAxisEllipsoid;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.forces.gravity.HolmesFeatherstoneAttractionModel;
import org.orekit.forces.gravity.potential.GravityFieldFactory;
import org.orekit.forces.gravity.potential.ICGEMFormatReader;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.LOFType;
import org.orekit.frames.TopocentricFrame;
import org.orekit.orbits.FieldKeplerianOrbit;
import org.orekit.orbits.FieldOrbit;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.*;
import org.orekit.propagation.analytical.EcksteinHechlerPropagator;
import org.orekit.propagation.analytical.FieldEcksteinHechlerPropagator;
import org.orekit.propagation.analytical.FieldKeplerianPropagator;
import org.orekit.propagation.analytical.KeplerianPropagator;
import org.orekit.propagation.events.*;
import org.orekit.propagation.events.handlers.ContinueOnEvent;
import org.orekit.propagation.events.handlers.CountingHandler;
import org.orekit.propagation.numerical.NumericalPropagator;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;


import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AttitudesSequenceTest {

    private AbsoluteDate lastChange;
    private boolean inEclipse;

    /** A constant attitude law that holds {@code att}'s rotation, spin and acceleration, restamped at
     * the query date. Reproduces the boundary attitude the old two-argument {@code withBoundaries}
     * received directly. The field variant is unused by these tests.
     * @param att boundary attitude to hold
     * @return a constant attitude provider
     */
    private static AttitudeProvider constantLaw(final Attitude att) {
        return new AttitudeProvider() {
            @Override
            public Attitude getAttitude(final PVCoordinatesProvider pvProv,
                                        final AbsoluteDate date, final Frame frame) {
                final Attitude a = att.withReferenceFrame(frame);
                return new Attitude(date, frame, a.getRotation(), a.getSpin(), a.getRotationAcceleration());
            }
            @Override
            public <T extends CalculusFieldElement<T>> FieldAttitude<T> getAttitude(
                    final FieldPVCoordinatesProvider<T> pvProv,
                    final FieldAbsoluteDate<T> date, final Frame frame) {
                throw new UnsupportedOperationException("field variant not needed in this test");
            }
        };
    }

    /** Build a spacecraft state carrying {@code att} at its own date and reference frame, with a
     * placeholder absolute PV (the boundary laws used here ignore position).
     * @param att anchor attitude
     * @return a spacecraft state whose attitude, date and frame are those of {@code att}
     */
    private static SpacecraftState stateWith(final Attitude att) {
        final AbsolutePVCoordinates pv = new AbsolutePVCoordinates(att.getReferenceFrame(), att.getDate(),
                                                                   Vector3D.ZERO, Vector3D.ZERO);
        return new SpacecraftState(pv, att);
    }

    @Test
    void testDayNightSwitch() {
        //  Initial state definition : date, orbit
        final AbsoluteDate initialDate = new AbsoluteDate(2004, 1, 1, 23, 30, 00.000, TimeScalesFactory.getUTC());
        final Vector3D position  = new Vector3D(-6142438.668, 3492467.560, -25767.25680);
        final Vector3D velocity  = new Vector3D(505.8479685, 942.7809215, 7435.922231);
        final Orbit initialOrbit = new KeplerianOrbit(new PVCoordinates(position, velocity),
                                                      FramesFactory.getEME2000(), initialDate,
                                                      Constants.EIGEN5C_EARTH_MU);

        // Attitudes sequence definition
        EventsLogger logger = new EventsLogger();
        final AttitudesSequence attitudesSequence = new AttitudesSequence();
        final AttitudeProvider dayObservationLaw = new LofOffset(initialOrbit.getFrame(), LOFType.LVLH_CCSDS,
                                                                 RotationOrder.XYZ, FastMath.toRadians(20), FastMath.toRadians(40), 0);
        final AttitudeProvider nightRestingLaw   = new LofOffset(initialOrbit.getFrame(), LOFType.LVLH_CCSDS);
        final ExtendedPositionProvider sun = CelestialBodyFactory.getSun();
        final EclipseDetector ed =
                        new EclipseDetector(sun, 696000000.,
                                            new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                                                                 0.0,
                                                                 FramesFactory.getGTOD(IERSConventions.IERS_2010, true))).
                                withMaxCheck(600.).
                withHandler(new ContinueOnEvent() {
                    public Action eventOccurred(final SpacecraftState s, final EventDetector d, final boolean increasing) {
                        setInEclipse(s.getDate(), !increasing);
                        return Action.RESET_STATE;
                    }
                });
        final EventDetector monitored = logger.monitorDetector(ed);
        final Handler dayToNightHandler = new Handler(dayObservationLaw, nightRestingLaw);
        final Handler nightToDayHandler = new Handler(nightRestingLaw, dayObservationLaw);
        final double transitionDuration = 300.;
        attitudesSequence.addSwitchingCondition(dayObservationLaw, nightRestingLaw,
                                                monitored, false, true, new TanyginTransitionModel(transitionDuration, AngularDerivativesFilter.USE_RRA),
                dayToNightHandler);
        attitudesSequence.addSwitchingCondition(nightRestingLaw, dayObservationLaw,
                                                monitored, true, false, new TanyginTransitionModel(transitionDuration, AngularDerivativesFilter.USE_RRA),
                nightToDayHandler);
        SpacecraftState initialState = new SpacecraftState(initialOrbit);
        initialState = initialState.addAdditionalData("fortyTwo", 42.0);
        if (ed.g(initialState) >= 0) {
            // initial position is in daytime
            setInEclipse(initialDate, false);
            attitudesSequence.resetActiveProvider(dayObservationLaw);
        } else {
            // initial position is in nighttime
            setInEclipse(initialDate, true);
            attitudesSequence.resetActiveProvider(nightRestingLaw);
        }

        // Propagator : consider the analytical Eckstein-Hechler model
        final Propagator propagator = new EcksteinHechlerPropagator(initialOrbit, attitudesSequence,
                                                                    Constants.EIGEN5C_EARTH_EQUATORIAL_RADIUS,
                                                                    Constants.EIGEN5C_EARTH_MU,  Constants.EIGEN5C_EARTH_C20,
                                                                    Constants.EIGEN5C_EARTH_C30, Constants.EIGEN5C_EARTH_C40,
                                                                    Constants.EIGEN5C_EARTH_C50, Constants.EIGEN5C_EARTH_C60);

        propagator.setStepHandler(60.0, currentState -> {
            // the Earth position in spacecraft frame should be along spacecraft Z axis
            // during nighttime and away from it during day time due to roll and pitch offsets
            final Vector3D earth = currentState.toStaticTransform().transformPosition(Vector3D.ZERO);
            final double pointingOffset = Vector3D.angle(earth, Vector3D.PLUS_K);

            // the g function is the eclipse indicator, it's an angle between Sun and Earth limb,
            // positive when Sun is outside of Earth limb, negative when Sun is hidden by Earth limb
            final double eclipseAngle = ed.g(currentState);

            if (currentState.getDate().durationFrom(lastChange) > 300) {
                if (inEclipse) {
                    Assertions.assertTrue(eclipseAngle <= 0);
                    Assertions.assertEquals(0.0, pointingOffset, 1.0e-6);
                } else {
                    Assertions.assertTrue(eclipseAngle >= 0);
                    Assertions.assertEquals(0.767215, pointingOffset, 1.0e-6);
                }
            } else {
                // we are in transition
                Assertions.assertTrue(pointingOffset <= 0.7672155,
                        pointingOffset + " " + (0.767215 - pointingOffset));
            }
        });

        // Propagate from the initial date for the fixed duration
        propagator.propagate(initialDate.shiftedBy(initialOrbit.getKeplerianPeriod() * 2));

        // as we have 2 switch events (even if they share the same underlying event detector),
        // and these events are triggered at both eclipse entry and exit, we get 8
        // raw events on 2 orbits
        Assertions.assertEquals(8, logger.getLoggedEvents().size());

        // we have 4 attitudes switch on 2 orbits, 2 of each type
        Assertions.assertEquals(2, dayToNightHandler.dates.size());
        Assertions.assertEquals(2, nightToDayHandler.dates.size());

    }

    @Test
    void testDayNightSwitchField() {
        doTestDayNightSwitchField(Binary64Field.getInstance());
    }

    private <T extends CalculusFieldElement<T>> void doTestDayNightSwitchField(final Field<T> field)
        {

        //  Initial state definition : date, orbit
        final FieldAbsoluteDate<T> initialDate = new FieldAbsoluteDate<>(field, 2004, 1, 1, 23, 30, 00.000, TimeScalesFactory.getUTC());
        final FieldVector3D<T> position  = new FieldVector3D<>(field,
                                                               new Vector3D(-6142438.668, 3492467.560, -25767.25680));
        final FieldVector3D<T> velocity  = new FieldVector3D<>(field,
                                                               new Vector3D(505.8479685, 942.7809215, 7435.922231));
        final FieldOrbit<T> initialOrbit = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(position, velocity),
                                                                     FramesFactory.getEME2000(), initialDate,
                                                                     field.getZero().add(Constants.EIGEN5C_EARTH_MU));

        // Attitudes sequence definition
        EventsLogger logger = new EventsLogger();
        final AttitudesSequence attitudesSequence = new AttitudesSequence();
        final AttitudeProvider dayObservationLaw = new LofOffset(initialOrbit.getFrame(), LOFType.LVLH_CCSDS,
                                                                 RotationOrder.XYZ, FastMath.toRadians(20), FastMath.toRadians(40), 0);
        final AttitudeProvider nightRestingLaw   = new LofOffset(initialOrbit.getFrame(), LOFType.LVLH_CCSDS);
        final ExtendedPositionProvider sun = CelestialBodyFactory.getSun();
        final EclipseDetector ed =
                new EclipseDetector(sun, 696000000.,
                                    new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                                                         0.0,
                                                         FramesFactory.getGTOD(IERSConventions.IERS_2010, true))).
                        withMaxCheck(600).
                withHandler(new CountingHandler(0, Action.STOP) {
                    @Override
                    public boolean doesCount(final SpacecraftState s, final EventDetector d,
                                             final boolean increasing) {
                        setInEclipse(s.getDate(), !increasing);
                        if (getCount() == 7) {
                            setAction(Action.STOP);
                        } else {
                            switch (getCount() % 3) {
                                case 0:
                                    setAction(Action.CONTINUE);
                                case 1:
                                    setAction(Action.RESET_DERIVATIVES);
                                default :
                                    setAction(Action.RESET_STATE);
                            }
                        }
                        return false;
                    }
                });
        final EventDetector monitored = logger.monitorDetector(ed);
        final Handler dayToNightHandler = new Handler(dayObservationLaw, nightRestingLaw);
        final Handler nightToDayHandler = new Handler(nightRestingLaw, dayObservationLaw);
        final double transitionDuration = 300.;
        attitudesSequence.addSwitchingCondition(dayObservationLaw, nightRestingLaw,
                                                monitored, false, true, new TanyginTransitionModel(transitionDuration, AngularDerivativesFilter.USE_RRA),
                dayToNightHandler);
        attitudesSequence.addSwitchingCondition(nightRestingLaw, dayObservationLaw,
                                                monitored, true, false, new TanyginTransitionModel(transitionDuration, AngularDerivativesFilter.USE_RRA),
                nightToDayHandler);
        FieldSpacecraftState<T> initialState = new FieldSpacecraftState<>(initialOrbit);
        initialState = initialState.addAdditionalData("fortyTwo", field.getZero().add(42.0));
        if (ed.g(initialState.toSpacecraftState()) >= 0) {
            // initial position is in daytime
            setInEclipse(initialDate.toAbsoluteDate(), false);
            attitudesSequence.resetActiveProvider(dayObservationLaw);
        } else {
            // initial position is in nighttime
            setInEclipse(initialDate.toAbsoluteDate(), true);
            attitudesSequence.resetActiveProvider(nightRestingLaw);
        }

        // Propagator : consider the analytical Eckstein-Hechler model
        final FieldPropagator<T> propagator = new FieldEcksteinHechlerPropagator<>(initialOrbit, attitudesSequence,
                                                                                   Constants.EIGEN5C_EARTH_EQUATORIAL_RADIUS,
                                                                                   field.getZero().add(Constants.EIGEN5C_EARTH_MU),
                                                                                   Constants.EIGEN5C_EARTH_C20,
                                                                                   Constants.EIGEN5C_EARTH_C30, Constants.EIGEN5C_EARTH_C40,
                                                                                   Constants.EIGEN5C_EARTH_C50, Constants.EIGEN5C_EARTH_C60);


        propagator.setStepHandler(field.getZero().add(60.0), currentState -> {
            // the Earth position in spacecraft frame should be along spacecraft Z axis
            // during nighttime and away from it during day time due to roll and pitch offsets
            final FieldVector3D<T> earth = currentState.toTransform().transformPosition(Vector3D.ZERO);
            final T pointingOffset = FieldVector3D.angle(earth, Vector3D.PLUS_K);

            // the g function is the eclipse indicator, it's an angle between Sun and Earth limb,
            // positive when Sun is outside of Earth limb, negative when Sun is hidden by Earth limb
            final double eclipseAngle = ed.g(currentState.toSpacecraftState());

            if (currentState.getDate().durationFrom(lastChange).getReal() > 300) {
                if (inEclipse) {
                    Assertions.assertTrue(eclipseAngle <= 0);
                    Assertions.assertEquals(0.0, pointingOffset.getReal(), 1.0e-6);
                } else {
                    Assertions.assertTrue(eclipseAngle >= 0);
                    Assertions.assertEquals(0.767215, pointingOffset.getReal(), 1.0e-6);
                }
            } else {
                // we are in transition
                Assertions.assertTrue(pointingOffset.getReal() <= 0.7672155,
                        pointingOffset.getReal() + " " + (0.767215 - pointingOffset.getReal()));
            }
        });

        // Propagate from the initial date for the fixed duration
        propagator.propagate(initialDate.shiftedBy(12600.));

        // as we have 2 switch events (even if they share the same underlying event detector),
        // and these events are triggered at both eclipse entry and exit, we get 8
        // raw events on 2 orbits
        Assertions.assertEquals(8, logger.getLoggedEvents().size());

        // we have 4 attitudes switch on 2 orbits, 2 of each type
        Assertions.assertEquals(2, dayToNightHandler.dates.size());
        Assertions.assertEquals(2, nightToDayHandler.dates.size());

    }

    @Test
    void testBackwardPropagation() {

        //  Initial state definition : date, orbit
        final AbsoluteDate initialDate = new AbsoluteDate(2004, 1, 1, 23, 30, 00.000, TimeScalesFactory.getUTC());
        final Vector3D position  = new Vector3D(-6142438.668, 3492467.560, -25767.25680);
        final Vector3D velocity  = new Vector3D(505.8479685, 942.7809215, 7435.922231);
        final Orbit initialOrbit = new KeplerianOrbit(new PVCoordinates(position, velocity),
                                                      FramesFactory.getEME2000(), initialDate,
                                                      Constants.EIGEN5C_EARTH_MU);

        final AttitudesSequence attitudesSequence = new AttitudesSequence();
        final AttitudeProvider past    = new FrameAlignedProvider(Rotation.IDENTITY);
        final AttitudeProvider current = new FrameAlignedProvider(Rotation.IDENTITY);
        final AttitudeProvider future  = new FrameAlignedProvider(Rotation.IDENTITY);
        final Handler handler = new Handler(current, past);
        attitudesSequence.addSwitchingCondition(past, current,
                                                new DateDetector(initialDate.shiftedBy(-500.0)),
                                                true, false, new TanyginTransitionModel(10.0, AngularDerivativesFilter.USE_R),
                handler);
        attitudesSequence.addSwitchingCondition(current, future,
                                                new DateDetector(initialDate.shiftedBy(+500.0)),
                                                true, false, new TanyginTransitionModel(10.0, AngularDerivativesFilter.USE_R),
                null);
        attitudesSequence.resetActiveProvider(current);

        SpacecraftState initialState = new SpacecraftState(initialOrbit);
        initialState = initialState.addAdditionalData("fortyTwo", 42.0);
        final Propagator propagator = new EcksteinHechlerPropagator(initialOrbit, attitudesSequence,
                                                                    Constants.EIGEN5C_EARTH_EQUATORIAL_RADIUS,
                                                                    Constants.EIGEN5C_EARTH_MU,  Constants.EIGEN5C_EARTH_C20,
                                                                    Constants.EIGEN5C_EARTH_C30, Constants.EIGEN5C_EARTH_C40,
                                                                    Constants.EIGEN5C_EARTH_C50, Constants.EIGEN5C_EARTH_C60);
        propagator.resetInitialState(initialState);
        Assertions.assertEquals(42.0, propagator.getInitialState().getAdditionalState("fortyTwo")[0], 1.0e-10);

        SpacecraftState finalState = propagator.propagate(initialDate.shiftedBy(-10000.0));
        Assertions.assertEquals(42.0, finalState.getAdditionalState("fortyTwo")[0], 1.0e-10);
        Assertions.assertEquals(1, handler.dates.size());
        Assertions.assertEquals(-500.0, handler.dates.getFirst().durationFrom(initialDate), 1.0e-3);
        Assertions.assertEquals(-490.0, finalState.getDate().durationFrom(initialDate), 1.0e-3);

    }

    @Test
    void testTooShortTransition() {
        double threshold      = 1.5;
        double transitionDuration = 0.5;
        try {
            new AttitudesSequence().addSwitchingCondition(new FrameAlignedProvider(Rotation.IDENTITY),
                                                          new FrameAlignedProvider(Rotation.IDENTITY),
                                                          new DateDetector(AbsoluteDate.J2000_EPOCH).
                                                          withMaxCheck(1000.0).
                                                          withThreshold(threshold),
                                                          true, false, transitionDuration,
                                                          AngularDerivativesFilter.USE_R, null);
            Assertions.fail("an exception should have been thrown");
        } catch (OrekitException oe) {
            Assertions.assertEquals(OrekitMessages.TOO_SHORT_TRANSITION_TIME_FOR_ATTITUDES_SWITCH, oe.getSpecifier());
            Assertions.assertEquals(transitionDuration, (Double) oe.getParts()[0], 1.0e-10);
            Assertions.assertEquals(threshold, (Double) oe.getParts()[1], 1.0e-10);
        }
    }

    @Test
    void testTooShortFixedDurationTransitionThrows() {
        final double threshold = 1.5;
        final double duration  = 0.5;
        final AttitudesSequence sequence = buildShortTransitionSequence(
                new TanyginTransitionModel(duration, AngularDerivativesFilter.USE_R), threshold);
        final OrekitException oe = Assertions.assertThrows(OrekitException.class, () -> propagateShortTransition(sequence));
        Assertions.assertEquals(OrekitMessages.TOO_SHORT_TRANSITION_TIME_FOR_ATTITUDES_SWITCH, oe.getSpecifier());
        Assertions.assertEquals(duration, (Double) oe.getParts()[0], 1.0e-10);
        Assertions.assertEquals(threshold, (Double) oe.getParts()[1], 1.0e-10);
    }

    @Test
    void testLongEnoughTransitionDoesNotThrow() {
        final AttitudesSequence sequence = buildShortTransitionSequence(
                new TanyginTransitionModel(60.0, AngularDerivativesFilter.USE_R), 1.5);
        Assertions.assertDoesNotThrow(() -> propagateShortTransition(sequence));
    }

    /** A Field propagation through a transition matches the double propagation. */
    @ParameterizedTest
    @MethodSource("fieldTransitionModels")
    void testTransitionField(final AttitudeTransitionModel model) {
        // GIVEN
        final AttitudesSequence sequence = buildOptimalTimeSequence(model, null);
        final Orbit orbit = optimalTimeOrbit();
        final Propagator propagator = new KeplerianPropagator(orbit);
        propagator.setAttitudeProvider(sequence);
        final Binary64Field field = Binary64Field.getInstance();
        final AttitudesSequence fieldSequence = buildOptimalTimeSequence(model, null);
        final FieldKeplerianOrbit<Binary64> fieldOrbit = new FieldKeplerianOrbit<>(field, (KeplerianOrbit) orbit);
        final FieldPropagator<Binary64> fieldPropagator =
                new FieldKeplerianPropagator<>(fieldOrbit, fieldSequence, fieldOrbit.getMu());

        // WHEN
        final AbsoluteDate end = optimalTimeSwitchDate().shiftedBy(900.0);
        propagator.propagate(end);
        fieldPropagator.propagate(new FieldAbsoluteDate<>(field, end));

        // THEN - before, within and after the transition window (positions from the orbits)
        final Frame frame = orbit.getFrame();
        for (double dt = -50.0; dt <= 200.0; dt += 10.0) {
            final AbsoluteDate date = optimalTimeSwitchDate().shiftedBy(dt);
            final Attitude expected = sequence.getAttitude(orbit, date, frame);
            final FieldAttitude<Binary64> actual = fieldSequence.getAttitude(fieldOrbit, new FieldAbsoluteDate<>(field, date), frame);
            Assertions.assertEquals(0.0, Rotation.distance(expected.getRotation(), actual.getRotation().toRotation()), 1.0e-12);
            Assertions.assertEquals(0.0, expected.getSpin().subtract(actual.getSpin().toVector3D()).getNorm(), 1.0e-12);
        }
    }

    private static AbsoluteDate optimalTimeSwitchDate() {
        return new AbsoluteDate(2004, 1, 1, 23, 35, 0.0, TimeScalesFactory.getUTC());
    }

    private static Orbit optimalTimeOrbit() {
        return new KeplerianOrbit(new PVCoordinates(new Vector3D(-6142438.668, 3492467.560, -25767.25680),
                                                    new Vector3D(505.8479685, 942.7809215, 7435.922231)),
                                  FramesFactory.getEME2000(), optimalTimeSwitchDate().shiftedBy(-300.0),
                                  Constants.EIGEN5C_EARTH_MU);
    }

    private static AttitudeProvider optimalTimePast() {
        return new LofOffset(FramesFactory.getEME2000(), LOFType.LVLH_CCSDS);
    }

    private static AttitudeProvider optimalTimeFuture() {
        return new LofOffset(FramesFactory.getEME2000(), LOFType.LVLH_CCSDS, RotationOrder.XYZ, 0.6, 0.2, 0.0);
    }

    /** Tanygin transition models. */
    private static Stream<AttitudeTransitionModel> fieldTransitionModels() {
        return Stream.of(new TanyginTransitionModel(120.0, AngularDerivativesFilter.USE_RRA));
    }

    private static AttitudesSequence buildOptimalTimeSequence(final AttitudeTransitionModel model,
                                                              final AttitudeSwitchHandler handler) {
        final AttitudeProvider past = optimalTimePast();
        final AttitudesSequence sequence = new AttitudesSequence();
        sequence.resetActiveProvider(past);
        sequence.addSwitchingCondition(past, optimalTimeFuture(),
                                       new DateDetector(optimalTimeSwitchDate()).withHandler(new ContinueOnEvent()),
                                       true, false, model, handler);
        return sequence;
    }

    private static AbsoluteDate shortTransitionEpoch() {
        return new AbsoluteDate(2017, 3, 27, 0, 0, 0.0, TimeScalesFactory.getUTC());
    }

    private AttitudesSequence buildShortTransitionSequence(final AttitudeTransitionModel model, final double threshold) {
        final AttitudeProvider past   = new FrameAlignedProvider(Rotation.IDENTITY);
        final AttitudeProvider future = new FrameAlignedProvider(new Rotation(Vector3D.PLUS_I, 1.0, RotationConvention.VECTOR_OPERATOR));
        final AttitudesSequence sequence = new AttitudesSequence();
        sequence.resetActiveProvider(past);
        sequence.addSwitchingCondition(past, future,
                new DateDetector(shortTransitionEpoch().shiftedBy(300.0)).withMaxCheck(1000.0).withThreshold(threshold)
                        .withHandler(new ContinueOnEvent()),
                true, false, model, null);
        return sequence;
    }

    private void propagateShortTransition(final AttitudesSequence sequence) {
        final Orbit orbit = new KeplerianOrbit(new PVCoordinates(new Vector3D(-39098981.4866597, -15784239.3610601, 78908.2289853595),
                                                                 new Vector3D(1151.00321021175, -2851.14864755189, -2.02133248357321)),
                                               FramesFactory.getGCRF(), shortTransitionEpoch(), Constants.WGS84_EARTH_MU);
        final Propagator propagator = new KeplerianPropagator(orbit);
        propagator.setAttitudeProvider(sequence);
        propagator.propagate(shortTransitionEpoch().shiftedBy(600.0));
    }

    @Test
    void testOutOfSyncCalls() {
        //  Initial state definition : date, orbit
        final AbsoluteDate initialDate = new AbsoluteDate(2004, 1, 1, 23, 30, 00.000, TimeScalesFactory.getUTC());
        final Vector3D position  = new Vector3D(-6142438.668, 3492467.560, -25767.25680);
        final Vector3D velocity  = new Vector3D(505.8479685, 942.7809215, 7435.922231);
        final Orbit initialOrbit = new KeplerianOrbit(new PVCoordinates(position, velocity),
                                                      FramesFactory.getEME2000(), initialDate,
                                                      Constants.EIGEN5C_EARTH_MU);

        final OneAxisEllipsoid earth = new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                                                            Constants.WGS84_EARTH_FLATTENING,
                                                            FramesFactory.getITRF(IERSConventions.IERS_2010, true));
        final TopocentricFrame volgograd = new TopocentricFrame(earth,
                                                                new GeodeticPoint(FastMath.toRadians(48.7),
                                                                                  FastMath.toRadians(44.5),
                                                                                  24.0),
                                                             "Волгоград");
        final AttitudesSequence attitudesSequence = new AttitudesSequence();
        final double            transitionDuration    = 250.0;
        final AttitudeProvider  nadirPointing     = new NadirPointing(initialOrbit.getFrame(), earth);
        final AttitudeProvider  targetPointing    = new TargetPointing(initialOrbit.getFrame(), volgograd.getPoint(), earth);
        final ElevationDetector eventDetector     = new ElevationDetector(volgograd).
                                                    withConstantElevation(FastMath.toRadians(5.0)).
                                                    withHandler(new ContinueOnEvent());
        final Handler nadirToTarget =  new Handler(nadirPointing, targetPointing);
        attitudesSequence.addSwitchingCondition(nadirPointing, targetPointing, eventDetector,
                                                true, false, new TanyginTransitionModel(transitionDuration, AngularDerivativesFilter.USE_RR),
                nadirToTarget);
        final Handler targetToNadir =  new Handler(targetPointing, nadirPointing);
        attitudesSequence.addSwitchingCondition(targetPointing, nadirPointing, eventDetector,
                                                false, true, new TanyginTransitionModel(transitionDuration, AngularDerivativesFilter.USE_RR),
                targetToNadir);
        final double[][] tolerance = ToleranceProvider.getDefaultToleranceProvider(10.).getTolerances(initialOrbit, initialOrbit.getType());
        final AdaptiveStepsizeIntegrator integrator = new DormandPrince853Integrator(0.001, 300.0, tolerance[0], tolerance[1]);
        final NumericalPropagator propagator = new NumericalPropagator(integrator);
        GravityFieldFactory.addPotentialCoefficientsReader(new ICGEMFormatReader("g007_eigen_05c_coef", false));
        propagator.addForceModel(new HolmesFeatherstoneAttractionModel(earth.getBodyFrame(),
                                                                       GravityFieldFactory.getNormalizedProvider(8, 8)));
        propagator.setInitialState(new SpacecraftState(initialOrbit,
                                                       nadirPointing.getAttitude(initialOrbit,
                                                                                 initialOrbit.getDate(),
                                                                                 initialOrbit.getFrame())));
        propagator.setAttitudeProvider(attitudesSequence);
        propagator.setStepHandler(10, state -> {

            Attitude nadirAttitude  = nadirPointing.getAttitude(state.getOrbit(), state.getDate(), state.getFrame());
            Attitude targetAttitude = targetPointing.getAttitude(state.getOrbit(), state.getDate(), state.getFrame());
            Attitude stateAttitude  = state.getAttitude();

            if (nadirToTarget.dates.isEmpty() || state.getDate().durationFrom(nadirToTarget.dates.getFirst()) < 0) {
                // we are stabilized in nadir pointing, before first switch
                checkEqualAttitudes(nadirAttitude, stateAttitude);
            } else if (state.getDate().durationFrom(nadirToTarget.dates.getFirst()) <= transitionDuration) {
                // we are in transition from nadir to target
                checkBetweenAttitudes(nadirAttitude, targetAttitude, stateAttitude);
            } else if (targetToNadir.dates.isEmpty() || state.getDate().durationFrom(targetToNadir.dates.getFirst()) < 0) {
                // we are stabilized in target pointing between the two switches
                checkEqualAttitudes(targetAttitude, stateAttitude);
            } else if (state.getDate().durationFrom(targetToNadir.dates.getFirst()) <= transitionDuration) {
                // we are in transition from target to nadir
                checkBetweenAttitudes(targetAttitude, nadirAttitude, stateAttitude);
            } else {
                // we are stabilized back in nadir pointing, after second switch
                checkEqualAttitudes(nadirAttitude, stateAttitude);
            }

        });
        propagator.propagate(initialDate.shiftedBy(6000));

    }

    /**
     * this test have been completed to test the issue 552 fix
     */
    @Test
    void testResetDuringTransitionForward() {
        //  Initial state definition : date, orbit
        final AbsoluteDate initialDate = new AbsoluteDate(2004, 1, 1, 23, 30, 00.000, TimeScalesFactory.getUTC());
        final Vector3D position  = new Vector3D(-6142438.668, 3492467.560, -25767.25680);
        final Vector3D velocity  = new Vector3D(505.8479685, 942.7809215, 7435.922231);
        final Orbit initialOrbit = new KeplerianOrbit(new PVCoordinates(position, velocity),
                                                      FramesFactory.getEME2000(), initialDate,
                                                      Constants.EIGEN5C_EARTH_MU);

        final OneAxisEllipsoid earth = new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                                                            Constants.WGS84_EARTH_FLATTENING,
                                                            FramesFactory.getITRF(IERSConventions.IERS_2010, true));
        final TopocentricFrame volgograd = new TopocentricFrame(earth,
                                                                new GeodeticPoint(FastMath.toRadians(48.7),
                                                                                  FastMath.toRadians(44.5),
                                                                                  24.0),
                                                             "Волгоград");
        final AttitudesSequence attitudesSequence = new AttitudesSequence();
        final double            transitionDuration    = 250.0;
        final AttitudeProvider  nadirPointing     = new NadirPointing(initialOrbit.getFrame(), earth);
        final AttitudeProvider  targetPointing    = new TargetPointing(initialOrbit.getFrame(), volgograd.getPoint(), earth);
        final ElevationDetector eventDetector     = new ElevationDetector(volgograd).
                                                    withConstantElevation(FastMath.toRadians(5.0)).
                                                    withHandler(new ContinueOnEvent());
        final List<AbsoluteDate> nadirToTarget = new ArrayList<>();
        attitudesSequence.addSwitchingCondition(nadirPointing, targetPointing, eventDetector,
                                                true, false, new TanyginTransitionModel(transitionDuration, AngularDerivativesFilter.USE_RR),
                (previous, next, state) -> nadirToTarget.add(state.getDate()));
        final double[][] tolerance = ToleranceProvider.getDefaultToleranceProvider(10.).getTolerances(initialOrbit, initialOrbit.getType());
        final AdaptiveStepsizeIntegrator integrator = new DormandPrince853Integrator(0.001, 300.0, tolerance[0], tolerance[1]);
        final NumericalPropagator propagator = new NumericalPropagator(integrator);
        GravityFieldFactory.addPotentialCoefficientsReader(new ICGEMFormatReader("g007_eigen_05c_coef", false));
        propagator.addForceModel(new HolmesFeatherstoneAttractionModel(earth.getBodyFrame(),
                                                                       GravityFieldFactory.getNormalizedProvider(8, 8)));
        propagator.setInitialState(new SpacecraftState(initialOrbit,
                                                       nadirPointing.getAttitude(initialOrbit,
                                                                                 initialOrbit.getDate(),
                                                                                 initialOrbit.getFrame())));
        propagator.setAttitudeProvider(attitudesSequence);
        propagator.propagate(initialDate.shiftedBy(6000));

        // check that if we restart a forward propagation from an intermediate state
        // we properly get an interpolated attitude despite we missed the event trigger

        final AbsoluteDate midTransition = nadirToTarget.getFirst().shiftedBy(0.5 * transitionDuration);
        SpacecraftState state   = propagator.propagate(midTransition.shiftedBy(-60), midTransition);
        Rotation nadirR  = nadirPointing.getAttitude(state.getOrbit(), state.getDate(), state.getFrame()).getRotation();
        Rotation targetR = targetPointing.getAttitude(state.getOrbit(), state.getDate(), state.getFrame()).getRotation();
        final double reorientationAngle = Rotation.distance(nadirR, targetR);
        Assertions.assertEquals(0.5 * reorientationAngle, Rotation.distance(state.getAttitude().getRotation(), nadirR),
                0.03 * reorientationAngle);

        // check that if we restart a forward propagation from an intermediate state
        // we properly get the "after" attitude law despite we missed the event trigger
        // This check have been added to the test after the issue #552 fix

        final AbsoluteDate afterTransition = midTransition.shiftedBy(transitionDuration);
        state = propagator.propagate(midTransition, afterTransition);
        targetR = targetPointing.getAttitude(state.getOrbit(), state.getDate(), state.getFrame()).getRotation();

        Assertions.assertEquals(targetR.getQ0(), state.getAttitude().getRotation().getQ0(), 1.0e-16);
        Assertions.assertEquals(targetR.getQ1(), state.getAttitude().getRotation().getQ1(), 1.0e-16);
        Assertions.assertEquals(targetR.getQ2(), state.getAttitude().getRotation().getQ2(), 1.0e-16);
        Assertions.assertEquals(targetR.getQ3(), state.getAttitude().getRotation().getQ3(), 1.0e-16);
    }

    @Test
    void testResetDuringTransitionBackward() {
        //  Initial state definition : date, orbit
        final AbsoluteDate initialDate = new AbsoluteDate(2004, 1, 1, 23, 30, 00.000, TimeScalesFactory.getUTC());
        final Vector3D position  = new Vector3D(-6142438.668, 3492467.560, -25767.25680);
        final Vector3D velocity  = new Vector3D(505.8479685, 942.7809215, 7435.922231);
        final AbsolutePVCoordinates initialPV = new AbsolutePVCoordinates(FramesFactory.getEME2000(), initialDate, new PVCoordinates(position, velocity));

        final OneAxisEllipsoid earth = new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                                                            Constants.WGS84_EARTH_FLATTENING,
                                                            FramesFactory.getITRF(IERSConventions.IERS_2010, true));
        final TopocentricFrame volgograd = new TopocentricFrame(earth,
                                                                new GeodeticPoint(FastMath.toRadians(48.7),
                                                                                  FastMath.toRadians(44.5),
                                                                                  24.0),
                                                             "Волгоград");
        final AttitudesSequence attitudesSequence = new AttitudesSequence();
        final double            transitionDuration    = 250.0;
        final AttitudeProvider  nadirPointing     = new NadirPointing(initialPV.getFrame(), earth);
        final AttitudeProvider  targetPointing    = new TargetPointing(initialPV.getFrame(), volgograd.getPoint(), earth);
        final ElevationDetector eventDetector     = new ElevationDetector(volgograd).
                                                    withConstantElevation(FastMath.toRadians(5.0)).
                                                    withHandler(new ContinueOnEvent());
        final List<AbsoluteDate> nadirToTarget = new ArrayList<>();
        attitudesSequence.addSwitchingCondition(nadirPointing, targetPointing, eventDetector,
                                                true, false, new TanyginTransitionModel(transitionDuration, AngularDerivativesFilter.USE_RR),
                (previous, next, state) -> nadirToTarget.add(state.getDate()));
        final double[][] tolerance = ToleranceProvider.getDefaultToleranceProvider(10.).getTolerances(initialPV);
        final AdaptiveStepsizeIntegrator integrator = new DormandPrince853Integrator(0.001, 300.0, tolerance[0], tolerance[1]);
        final NumericalPropagator propagator = new NumericalPropagator(integrator);
        GravityFieldFactory.addPotentialCoefficientsReader(new ICGEMFormatReader("g007_eigen_05c_coef", false));
        propagator.addForceModel(new HolmesFeatherstoneAttractionModel(earth.getBodyFrame(),
                                                                       GravityFieldFactory.getNormalizedProvider(8, 8)));
        propagator.setInitialState(new SpacecraftState(initialPV,
                                                       nadirPointing.getAttitude(initialPV,
                                                                                 initialPV.getDate(),
                                                                                 initialPV.getFrame())));
        propagator.setAttitudeProvider(attitudesSequence);
        propagator.setOrbitParamsType(null);
        propagator.propagate(initialDate.shiftedBy(6000));

        // check that if we restart a backward propagation from an intermediate state
        // we properly get an interpolated attitude despite we missed the event trigger
        final AbsoluteDate midTransition = nadirToTarget.getFirst().shiftedBy(0.5 * transitionDuration);
        SpacecraftState state   = propagator.propagate(midTransition.shiftedBy(+60), midTransition);
        Rotation nadirR  = nadirPointing.getAttitude(state.getAbsPVA(), state.getDate(), state.getFrame()).getRotation();
        Rotation targetR = targetPointing.getAttitude(state.getAbsPVA(), state.getDate(), state.getFrame()).getRotation();
        final double reorientationAngle = Rotation.distance(nadirR, targetR);
        Assertions.assertEquals(0.5 * reorientationAngle, Rotation.distance(state.getAttitude().getRotation(), targetR),
                0.08 * reorientationAngle);


    }

    /**
     * Test for the issue 551 fix
     */
    @Test
    void testAnalyticalPropagatorTransition() {
        // Define initial state
        final AbsoluteDate initialDate = new AbsoluteDate(2017, 3, 27, 0, 0, 00.000, TimeScalesFactory.getUTC());
        final Vector3D position  = new Vector3D(-39098981.4866597, -15784239.3610601, 78908.2289853595);
        final Vector3D velocity  = new Vector3D(1151.00321021175, -2851.14864755189, -2.02133248357321);
        final Orbit initialOrbit = new KeplerianOrbit(new PVCoordinates(position, velocity),
                                                      FramesFactory.getGCRF(), initialDate,
                                                      Constants.WGS84_EARTH_MU);

        // Define attitude laws
        final AttitudeProvider before  = new FrameAlignedProvider(new Rotation(0, 0, 0, 1, false));
        final AttitudeProvider current = new FrameAlignedProvider(Rotation.IDENTITY);
        final AttitudeProvider after   = new FrameAlignedProvider(new Rotation(0, 0, 0, -1, false));

        // Define attitude sequence
        final AbsoluteDate forwardSwitchDate = initialDate.shiftedBy(600);
        final AbsoluteDate backwardSwitchDate = initialDate.shiftedBy(-600);
        final DateDetector forwardSwitchDetector = new DateDetector(forwardSwitchDate).withHandler(new ContinueOnEvent());
        final DateDetector backwardSwitchDetector = new DateDetector(backwardSwitchDate).withHandler(new ContinueOnEvent());

        // Initialize the attitude sequence
        final AttitudesSequence attitudeSequence = new AttitudesSequence();
        attitudeSequence.resetActiveProvider(current);
        attitudeSequence.addSwitchingCondition(before, current, backwardSwitchDetector, true, true, new TanyginTransitionModel(60, AngularDerivativesFilter.USE_RR),
                null);
        attitudeSequence.addSwitchingCondition(current, after, forwardSwitchDetector, true, true, new TanyginTransitionModel(60, AngularDerivativesFilter.USE_RR),
                null);

        // Initialize analytical propagator
        Propagator propagator = new KeplerianPropagator(initialOrbit);
        propagator.setAttitudeProvider(attitudeSequence);

        SpacecraftState stateAfter = propagator.propagate(initialDate, initialDate.shiftedBy(1200));
        SpacecraftState stateBefore = propagator.propagate(initialDate, initialDate.shiftedBy(-1200));

        // Check that the dates are correct
        Assertions.assertEquals(1200, stateAfter.getDate().durationFrom(initialDate), 1.0E-3);
        Assertions.assertEquals(-1200, stateBefore.getDate().durationFrom(initialDate), 1.0E-3);

        // Check that the attitudes are correct
        Assertions.assertEquals(
                before.getAttitude(stateBefore.getOrbit(), stateBefore.getDate(), stateBefore.getFrame()).getRotation().getQ0(),
                stateBefore.getAttitude().getRotation().getQ0(), 1.0E-16);
        Assertions.assertEquals(
                before.getAttitude(stateBefore.getOrbit(), stateBefore.getDate(), stateBefore.getFrame()).getRotation().getQ1(),
                stateBefore.getAttitude().getRotation().getQ1(), 1.0E-16);
        Assertions.assertEquals(
                before.getAttitude(stateBefore.getOrbit(), stateBefore.getDate(), stateBefore.getFrame()).getRotation().getQ2(),
                stateBefore.getAttitude().getRotation().getQ2(), 1.0E-16);
        Assertions.assertEquals(
                before.getAttitude(stateBefore.getOrbit(), stateBefore.getDate(), stateBefore.getFrame()).getRotation().getQ3(),
                stateBefore.getAttitude().getRotation().getQ3(), 1.0E-16);

        Assertions.assertEquals(
                after.getAttitude(stateAfter.getOrbit(), stateAfter.getDate(), stateAfter.getFrame()).getRotation().getQ0(),
                stateAfter.getAttitude().getRotation().getQ0(), 1.0E-16);
        Assertions.assertEquals(
                after.getAttitude(stateAfter.getOrbit(), stateAfter.getDate(), stateAfter.getFrame()).getRotation().getQ1(),
                stateAfter.getAttitude().getRotation().getQ1(), 1.0E-16);
        Assertions.assertEquals(
                after.getAttitude(stateAfter.getOrbit(), stateAfter.getDate(), stateAfter.getFrame()).getRotation().getQ2(),
                stateAfter.getAttitude().getRotation().getQ2(), 1.0E-16);
        Assertions.assertEquals(
                after.getAttitude(stateAfter.getOrbit(), stateAfter.getDate(), stateAfter.getFrame()).getRotation().getQ3(),
                stateAfter.getAttitude().getRotation().getQ3(), 1.0E-16);
    }

    /** Issue 1387. */
    @Test
    void testGetSwitches() {
        // GIVEN
        final double                   transitionDuration             = 1;
        final AttitudeProvider         mockPastAttitudeProvider   = mock(AttitudeProvider.class);
        final AttitudeProvider         mockFutureAttitudeProvider = mock(AttitudeProvider.class);
        final boolean                  switchOnIncrease           = true;
        final boolean                  switchOnDecrease           = true;
        final AngularDerivativesFilter filter                     = AngularDerivativesFilter.USE_R;
        final EventDetector            mockSwitchEvent            = mock(EventDetector.class);
        when(mockSwitchEvent.getThreshold()).thenReturn(transitionDuration - 0.5);

        // Create attitudes sequence
        final AttitudesSequence attitudesSequence = new AttitudesSequence();
        attitudesSequence.addSwitchingCondition(mockPastAttitudeProvider, mockFutureAttitudeProvider, mockSwitchEvent,
                                                switchOnIncrease, switchOnDecrease, new TanyginTransitionModel(transitionDuration, filter),
                null);


        // WHEN
        final List<AttitudesSequence.Switch> switches1 = attitudesSequence.getSwitches();
        final List<AttitudesSequence.Switch> switches2 = attitudesSequence.getSwitches();

        // THEN
        Assertions.assertEquals(1, switches1.size());
        Assertions.assertNotSame(switches1, switches2);
        Assertions.assertFalse(switches1.getFirst().getEventFunction().dependsOnMainVariablesOnly());
    }

    // =========================================================================
    // Tests for the new AttitudeTransitionModel overload of addSwitchingCondition
    // =========================================================================

    /**
     * {@link AttitudesSequence#getSwitches()} must work correctly when switches
     * are added via the new {@link AttitudeTransitionModel} overload.
     * Verifies count and that two calls return different list instances (defensive copy).
     */
    @Test
    void testNewApiGetSwitches() {
        final AttitudeProvider mockPast   = mock(AttitudeProvider.class);
        final AttitudeProvider mockFuture = mock(AttitudeProvider.class);
        final EventDetector    mockEvent  = mock(EventDetector.class);
        when(mockEvent.getThreshold()).thenReturn(0.5);

        final AttitudesSequence sequence = new AttitudesSequence();
        sequence.addSwitchingCondition(mockPast, mockFuture, mockEvent, true, true,
                new TanyginTransitionModel(1.0, AngularDerivativesFilter.USE_R), null);

        final List<AttitudesSequence.Switch> s1 = sequence.getSwitches();
        final List<AttitudesSequence.Switch> s2 = sequence.getSwitches();

        Assertions.assertEquals(1, s1.size());
        Assertions.assertNotSame(s1, s2);
    }

    /**
     * The {@link AttitudeSwitchHandler} must be called exactly once at the switch date
     * when the sequence is driven by the new {@link AttitudeTransitionModel} overload.
     */
    @Test
    void testNewApiSwitchHandlerCalled() {
        final AbsoluteDate initialDate  = new AbsoluteDate(2017, 3, 27, 0, 0, 0.0, TimeScalesFactory.getUTC());
        final Vector3D     position     = new Vector3D(-39098981.4866597, -15784239.3610601, 78908.2289853595);
        final Vector3D     velocity     = new Vector3D( 1151.00321021175,  -2851.14864755189, -2.02133248357321);
        final Orbit        initialOrbit = new KeplerianOrbit(new PVCoordinates(position, velocity),
                                                              FramesFactory.getGCRF(), initialDate,
                                                              Constants.WGS84_EARTH_MU);

        final AttitudeProvider      past     = new FrameAlignedProvider(Rotation.IDENTITY);
        final AttitudeProvider      future   = new FrameAlignedProvider(new Rotation(0, 0, 0, 1, false));
        final AbsoluteDate          switchDate = initialDate.shiftedBy(300.0);
        final List<AbsoluteDate>    fired      = new ArrayList<>();

        final AttitudesSequence sequence = new AttitudesSequence();
        sequence.resetActiveProvider(past);
        sequence.addSwitchingCondition(past, future,
                new DateDetector(switchDate).withHandler(new ContinueOnEvent()),
                true, false,
                new TanyginTransitionModel(60.0, AngularDerivativesFilter.USE_R),
                (prev, next, state) -> fired.add(state.getDate()));

        final Propagator propagator = new KeplerianPropagator(initialOrbit);
        propagator.setAttitudeProvider(sequence);
        propagator.propagate(initialDate.shiftedBy(600.0));

        Assertions.assertEquals(1, fired.size());
        Assertions.assertEquals(300.0, fired.getFirst().durationFrom(initialDate), 1.0e-3);
    }

    /**
     * {@link TanyginTransitionModel} test using USE_R.
     */
    @Test
    void testTanyginUSE_R() {
        final AbsoluteDate initialDate  = new AbsoluteDate(2017, 3, 27, 0, 0, 0.0, TimeScalesFactory.getUTC());
        final Vector3D     position     = new Vector3D(-39098981.4866597, -15784239.3610601, 78908.2289853595);
        final Vector3D     velocity     = new Vector3D( 1151.00321021175,  -2851.14864755189, -2.02133248357321);
        final Orbit        initialOrbit = new KeplerianOrbit(new PVCoordinates(position, velocity),
                                                              FramesFactory.getGCRF(), initialDate,
                                                              Constants.WGS84_EARTH_MU);

        // Non-collinear rotation axes: the legacy free-axis interpolation provably differs from
        // the new fixed-axis geodesic reduction for these boundaries.
        final AttitudeProvider past   = new FrameAlignedProvider(new Rotation(Vector3D.PLUS_K, 1.0, RotationConvention.VECTOR_OPERATOR));
        final AttitudeProvider future = new FrameAlignedProvider(new Rotation(Vector3D.PLUS_I, 1.0, RotationConvention.VECTOR_OPERATOR));

        final double       transitionDuration = 60.0;
        final AbsoluteDate switchDate     = initialDate.shiftedBy(300.0);
        final AbsoluteDate queryDate      = switchDate.shiftedBy(transitionDuration / 2.0);
        final Frame        frame          = FramesFactory.getGCRF();

        // Deprecated bridge overload, USE_R
        final AttitudesSequence oldSequence = new AttitudesSequence();
        oldSequence.resetActiveProvider(past);
        oldSequence.addSwitchingCondition(past, future,
                new DateDetector(switchDate).withHandler(new ContinueOnEvent()),
                true, false, transitionDuration, AngularDerivativesFilter.USE_R, null);

        final Propagator oldPropagator = new KeplerianPropagator(initialOrbit);
        oldPropagator.setAttitudeProvider(oldSequence);
        final SpacecraftState oldState = oldPropagator.propagate(queryDate);

        // Reference: the legacy Hermite interpolation of the two boundary attitudes, exactly what
        // the deprecated overload's TanyginTransitionModel computes
        // (uniform window [switchDate, switchDate + transitionDuration]).
        final List<TimeStampedAngularCoordinates> sample = new ArrayList<>();
        sample.add(past.getAttitude(initialOrbit, switchDate, frame).withReferenceFrame(frame).getOrientation());
        sample.add(future.getAttitude(initialOrbit, switchDate.shiftedBy(transitionDuration), frame)
                         .withReferenceFrame(frame).getOrientation());
        final TimeStampedAngularCoordinates expected =
                new TimeStampedAngularCoordinatesHermiteInterpolator(sample.size(), AngularDerivativesFilter.USE_R)
                        .interpolate(queryDate, sample);

        Assertions.assertEquals(0.0,
                Rotation.distance(oldState.getAttitude().getRotation(),
                                  expected.getRotation()),
                1.0e-6);
    }

    /** The deprecated overload must behave exactly like an explicit {@link TanyginTransitionModel}. */
    @ParameterizedTest
    @EnumSource(value = AngularDerivativesFilter.class)
    void testDeprecatedOverloadMatchesTanyginModel(final AngularDerivativesFilter filter) {
        // GIVEN
        final AbsoluteDate date  = new AbsoluteDate(2004, 1, 1, 23, 30, 0.0, TimeScalesFactory.getUTC());
        final Orbit        orbit = new KeplerianOrbit(7.0e6, 0.01, 1.0, 0.0, 0.0, 0.0, PositionAngleType.TRUE,
                                                      FramesFactory.getEME2000(), date, Constants.WGS84_EARTH_MU);
        final AttitudeProvider past   = new FrameAlignedProvider(new Rotation(Vector3D.PLUS_K, 1.0, RotationConvention.VECTOR_OPERATOR));
        final AttitudeProvider future = new FrameAlignedProvider(new Rotation(Vector3D.PLUS_I, 1.0, RotationConvention.VECTOR_OPERATOR));
        final double           duration = 60.0;
        final EventDetector    detector = new DateDetector(date);

        final AttitudesSequence deprecated = new AttitudesSequence();
        deprecated.addSwitchingCondition(past, future, detector, true, false, duration, filter, null);
        final AttitudesSequence modelBased = new AttitudesSequence();
        modelBased.addSwitchingCondition(past, future, detector, true, false,
                                         new TanyginTransitionModel(duration, filter), null);

        // WHEN triggering the switch directly, without propagating
        final SpacecraftState state = new SpacecraftState(orbit);
        for (final AttitudesSequence sequence : List.of(deprecated, modelBased)) {
            final AttitudesSequence.Switch sw = sequence.getSwitches().getFirst();
            sw.init(state, date.shiftedBy(1000.0));
            sw.eventOccurred(state, detector, true);
        }

        // THEN attitudes agree before, during and after the transition
        for (final double dt : new double[] { -10.0, 15.0, 30.0, 45.0, 70.0 }) {
            final AbsoluteDate query = date.shiftedBy(dt);
            final Rotation expected = modelBased.getAttitude(orbit, query, orbit.getFrame()).getRotation();
            final Rotation actual   = deprecated.getAttitude(orbit, query, orbit.getFrame()).getRotation();
            Assertions.assertEquals(0.0, Rotation.distance(expected, actual), 1.0e-15);
        }
    }

    /** A fixed-duration model not based on the Orekit base class is bound only once, when the switch occurs. */
    @Test
    void testBackwardCustomFixedDurationModel() {
        // GIVEN a switch 300 s before the initial date, with a transition of 60 s
        final double                     duration = 60.0;
        final CountingFixedDurationModel model    = new CountingFixedDurationModel(duration);
        final List<AbsoluteDate>         fired    = new ArrayList<>();

        // WHEN
        propagateBackward(model, (preceding, following, state) -> fired.add(state.getDate()));

        // THEN the switch occurs at the start of the transition and the event function never binds the model
        Assertions.assertEquals(1, fired.size());
        Assertions.assertEquals(-300.0, fired.getFirst().durationFrom(shortTransitionEpoch()), 1.0e-9);
        Assertions.assertEquals(1, model.bindings);
    }

    /** A propagation interrupted around a transition then continued gives the same laws as a single one.
     * <p>
     * The transitions start at 1000 s and 2000 s.
     * </p>
     */
    @ParameterizedTest
    @CsvSource({
        // backward: inside the second window, at its start, at its end, and outside
        "3000.0, 2050.0,    0.0, 100.0, 100.0",
        "3000.0, 2000.0,    0.0, 100.0, 100.0",
        "3000.0, 2100.0,    0.0, 100.0, 100.0",
        "3000.0, 2500.0,    0.0, 100.0, 100.0",
        // backward, with different durations
        "3000.0, 2100.0,    0.0,  20.0, 200.0",
        "3000.0, 2100.0,    0.0, 200.0, 100.0",
        // forward: inside the first window, at its start, at its end, and outside
        "   0.0, 1050.0, 3000.0, 100.0, 100.0",
        "   0.0, 1000.0, 3000.0, 100.0, 100.0",
        "   0.0, 1100.0, 3000.0, 100.0, 100.0",
        "   0.0, 1500.0, 3000.0, 100.0, 100.0",
        // forward, with different durations
        "   0.0, 1100.0, 3000.0, 200.0,  20.0"
    })
    void testInterruptedPropagation(final double start, final double pause, final double end,
                                    final double firstDuration, final double secondDuration) {
        // GIVEN the same two switches, in a single propagation and in an interrupted one
        final List<AbsoluteDate> expectedSwitches = new ArrayList<>();
        final List<AbsoluteDate> actualSwitches   = new ArrayList<>();
        final AttitudesSequence  expected = twoSwitchesSequence(end < start, firstDuration, secondDuration, expectedSwitches);
        final AttitudesSequence  actual   = twoSwitchesSequence(end < start, firstDuration, secondDuration, actualSwitches);

        // WHEN
        propagateThrough(expected, start, end);
        propagateThrough(actual, start, pause, end);

        // THEN the switches and the attitudes are the same
        Assertions.assertEquals(2, expectedSwitches.size());
        Assertions.assertEquals(2, actualSwitches.size());
        for (int i = 0; i < 2; ++i) {
            Assertions.assertEquals(0.0, actualSwitches.get(i).durationFrom(expectedSwitches.get(i)), 1.0e-9);
        }
        assertSameSequence(expected, actual);
    }

    /** A forward propagation that goes back from the middle of a transition finds the previous switch. */
    @Test
    void testBackwardFromMiddleOfTransition() {
        // GIVEN
        final List<AbsoluteDate> switches = new ArrayList<>();
        final AttitudesSequence  expected = twoSwitchesSequence(false, 100.0, 100.0, new ArrayList<>());
        final AttitudesSequence  actual   = twoSwitchesSequence(false, 100.0, 100.0, switches);

        // WHEN
        propagateThrough(expected, 0.0, 2050.0);
        propagateThrough(actual, 0.0, 2050.0, 0.0);

        // THEN the two forward switches are followed by the backward one
        Assertions.assertEquals(3, switches.size());
        Assertions.assertEquals(1000.0, switches.getLast().durationFrom(shortTransitionEpoch()), 1.0e-9);
        assertSameSequence(expected, actual);
    }

    private AttitudesSequence twoSwitchesSequence(final boolean backward, final double firstDuration, final double secondDuration,
                                                  final List<AbsoluteDate> switches) {
        final AttitudeProvider      a        = new LofOffset(FramesFactory.getGCRF(), LOFType.LVLH_CCSDS);
        final AttitudeProvider      b        = new LofOffset(FramesFactory.getGCRF(), LOFType.LVLH_CCSDS, RotationOrder.XYZ, 1.0, 0.0, 0.0);
        final AttitudeProvider      c        = new LofOffset(FramesFactory.getGCRF(), LOFType.LVLH_CCSDS, RotationOrder.XYZ, 0.0, 0.7, 0.0);
        final AttitudeSwitchHandler handler  = (preceding, following, state) -> switches.add(state.getDate());
        final AttitudesSequence     sequence = new AttitudesSequence();
        sequence.resetActiveProvider(backward ? c : a);
        sequence.addSwitchingCondition(a, b, new DateDetector(shortTransitionEpoch().shiftedBy(1000.0)).withHandler(new ContinueOnEvent()),
                                       true, false, new TanyginTransitionModel(firstDuration, AngularDerivativesFilter.USE_RR), handler);
        sequence.addSwitchingCondition(b, c, new DateDetector(shortTransitionEpoch().shiftedBy(2000.0)).withHandler(new ContinueOnEvent()),
                                       true, false, new TanyginTransitionModel(secondDuration, AngularDerivativesFilter.USE_RR), handler);
        return sequence;
    }

    private Orbit twoSwitchesOrbit() {
        return new KeplerianOrbit(7.0e6, 0.01, 1.0, 0.0, 0.0, 0.0, PositionAngleType.TRUE,
                                  FramesFactory.getGCRF(), shortTransitionEpoch(), Constants.WGS84_EARTH_MU);
    }

    private void propagateThrough(final AttitudesSequence sequence, final double start, final double... targets) {
        final Propagator propagator = new KeplerianPropagator(twoSwitchesOrbit().shiftedBy(start));
        propagator.setAttitudeProvider(sequence);
        for (final double target : targets) {
            propagator.propagate(shortTransitionEpoch().shiftedBy(target));
        }
    }

    private void assertSameSequence(final AttitudesSequence expected, final AttitudesSequence actual) {
        final Orbit orbit = twoSwitchesOrbit();
        for (double dt = 5.0; dt < 3000.0; dt += 10.0) {
            final AbsoluteDate date             = shortTransitionEpoch().shiftedBy(dt);
            final Rotation     expectedRotation = expected.getAttitude(orbit, date, orbit.getFrame()).getRotation();
            final Rotation     actualRotation   = actual.getAttitude(orbit, date, orbit.getFrame()).getRotation();
            Assertions.assertEquals(0.0, Rotation.distance(expectedRotation, actualRotation), 1.0e-9);
        }
    }

    /** Without transition between identical laws, the switch occurs at the event date in both directions. */
    @ParameterizedTest
    @ValueSource(doubles = {600.0, -600.0})
    void testIdenticalLawsSwitchDate(final double span) {
        // GIVEN the same law before and after a switch in the middle of the propagation
        final AbsoluteDate       switchDate    = shortTransitionEpoch().shiftedBy(span / 2);
        final AttitudeProvider   law           = new FrameAlignedProvider(Rotation.IDENTITY);
        final List<AbsoluteDate> switchDates   = new ArrayList<>();
        final List<AbsoluteDate> detectorDates = new ArrayList<>();
        final AttitudesSequence  sequence      = new AttitudesSequence();
        sequence.resetActiveProvider(law);
        sequence.addSwitchingCondition(law, law,
                                       new DateDetector(switchDate).withHandler((s, detector, increasing) -> {
                                           detectorDates.add(s.getDate());
                                           return Action.CONTINUE;
                                       }),
                                       true, false, new TanyginTransitionModel(100.0, AngularDerivativesFilter.USE_RR),
                                       (preceding, following, state) -> switchDates.add(state.getDate()));

        // WHEN
        final Orbit orbit = new KeplerianOrbit(7.0e6, 0.01, 1.0, 0.0, 0.0, 0.0, PositionAngleType.TRUE,
                                               FramesFactory.getGCRF(), shortTransitionEpoch(), Constants.WGS84_EARTH_MU);
        final Propagator propagator = new KeplerianPropagator(orbit);
        propagator.setAttitudeProvider(sequence);
        propagator.propagate(shortTransitionEpoch().shiftedBy(span));

        // THEN
        Assertions.assertEquals(1, switchDates.size());
        Assertions.assertEquals(0.0, switchDates.getFirst().durationFrom(switchDate), 1.0e-9);
        Assertions.assertEquals(1, detectorDates.size());
        Assertions.assertEquals(0.0, detectorDates.getFirst().durationFrom(switchDate), 1.0e-9);
    }

    /** Backward propagation needs a {@link FixedDurationTransitionModel}. */
    @Test
    void testBackwardVariableDurationModelThrows() {
        // GIVEN a model that does not give its duration
        final TanyginTransitionModel  tanygin = new TanyginTransitionModel(60.0, AngularDerivativesFilter.USE_RR);
        final AttitudeTransitionModel model   = tanygin::withBoundaries;

        // WHEN
        final OrekitException oe = Assertions.assertThrows(OrekitException.class, () -> propagateBackward(model, null));

        // THEN
        Assertions.assertEquals(OrekitMessages.BACKWARD_PROPAGATION_NOT_SUPPORTED_BY_TRANSITION_MODEL, oe.getSpecifier());
    }

    private void propagateBackward(final AttitudeTransitionModel model, final AttitudeSwitchHandler handler) {
        final AttitudeProvider  past     = new FrameAlignedProvider(Rotation.IDENTITY);
        final AttitudeProvider  future   = new FrameAlignedProvider(new Rotation(Vector3D.PLUS_I, 1.0, RotationConvention.VECTOR_OPERATOR));
        final AttitudesSequence sequence = new AttitudesSequence();
        sequence.resetActiveProvider(future);
        sequence.addSwitchingCondition(past, future,
                                       new DateDetector(shortTransitionEpoch().shiftedBy(-300.0)).withHandler(new ContinueOnEvent()),
                                       true, false, model, handler);

        final Orbit orbit = new KeplerianOrbit(7.0e6, 0.01, 1.0, 0.0, 0.0, 0.0, PositionAngleType.TRUE,
                                               FramesFactory.getGCRF(), shortTransitionEpoch(), Constants.WGS84_EARTH_MU);
        final Propagator propagator = new KeplerianPropagator(orbit);
        propagator.setAttitudeProvider(sequence);
        propagator.propagate(shortTransitionEpoch().shiftedBy(-600.0));
    }

    /** Fixed-duration model written from the interface only, counting its bindings. */
    private static class CountingFixedDurationModel implements FixedDurationTransitionModel {

        private final TanyginTransitionModel model;
        private int                          bindings;

        CountingFixedDurationModel(final double duration) {
            this.model = new TanyginTransitionModel(duration, AngularDerivativesFilter.USE_RR);
        }

        @Override
        public double getTransitionDuration() {
            return model.getTransitionDuration();
        }

        @Override
        public AttitudeTransitionProvider withBoundaries(final AttitudeProvider past, final AttitudeProvider future,
                                                         final SpacecraftState state, final boolean forward) {
            bindings++;
            return model.withBoundaries(past, future, state, forward);
        }

    }

    private static class Handler implements AttitudeSwitchHandler {

        private final AttitudeProvider   expectedPrevious;
        private final AttitudeProvider   expectedNext;
        private final List<AbsoluteDate> dates;

        public Handler(final AttitudeProvider expectedPrevious, final AttitudeProvider expectedNext) {
            this.expectedPrevious = expectedPrevious;
            this.expectedNext     = expectedNext;
            this.dates            = new ArrayList<>();
        }

        @Override
        public void switchOccurred(AttitudeProvider previous, AttitudeProvider next,
                                   SpacecraftState state) {
            Assertions.assertSame(previous, expectedPrevious);
            Assertions.assertSame(next, expectedNext);
            dates.add(state.getDate());
        }

    }

    /**
     * Test to check that the backward propagation properly handle the transition and that the handler is called at the right date with the right attitude providers.
     * Test in the case of a fixed-duration transition with a transition duration of 250s and a switching condition based on the elevation over a ground station.
     */

    @Test
    void testBackwardTransitionFixedDurationSlew() {

        // -------------------------------------------------
        // GIVEN
        // -------------------------------------------------

        final AbsoluteDate initialDate = new AbsoluteDate(2004, 1, 1, 23, 30, 00.000, TimeScalesFactory.getUTC());
        final Frame inertial = FramesFactory.getEME2000();
        final Orbit orbit = new KeplerianOrbit(new PVCoordinates(
                new Vector3D(-6142438.668, 3492467.560, -25767.25680),
                new Vector3D(505.8479685, 942.7809215, 7435.922231)),
                inertial, initialDate, Constants.EIGEN5C_EARTH_MU);

        // Earth + station
        final OneAxisEllipsoid earth = new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS,
                                                            Constants.WGS84_EARTH_FLATTENING,
                                                            FramesFactory.getITRF(IERSConventions.IERS_2010, true));
        final TopocentricFrame station = new TopocentricFrame(earth,
                new GeodeticPoint(0.0, 0.0, 0.0), "station");

        // Attitude providers
        final AttitudeProvider nadir  = new NadirPointing(inertial, earth);
        final AttitudeProvider target = new TargetPointing(inertial, station.getPoint(), earth);

        // Known switch date: 500 s before initialDate so backward propagation will cross it.
        // In forward time the switch (nadir -> target) fires at switchDate.
        // At initialDate (after the switch in forward time) the active provider is therefore "target".
        final double       transitionDuration = 250.0;
        final AbsoluteDate switchDate     = initialDate.shiftedBy(-500.0);

        // Handler tracking
        final AtomicReference<AbsoluteDate>     eventDate = new AtomicReference<>();
        final AtomicReference<AttitudeProvider> prevRef   = new AtomicReference<>();
        final AtomicReference<AttitudeProvider> nextRef   = new AtomicReference<>();

        // resetActiveProvider must be "target": in backward propagation the switch (nadir, target)
        // only fires when the current active provider is the "after" side (target). Starting with
        // "nadir" would mean the switch is never triggered going backward.
        final AttitudesSequence sequence = new AttitudesSequence();
        sequence.resetActiveProvider(target);
        sequence.addSwitchingCondition(nadir, target,
                new DateDetector(switchDate).withHandler(new ContinueOnEvent()),
                true, false,
                new TanyginTransitionModel(transitionDuration, AngularDerivativesFilter.USE_R),
                (prev, nextProvider, state) -> {
                    prevRef.set(prev);
                    nextRef.set(nextProvider);
                    eventDate.set(state.getDate());
                });

        final Propagator propagator = new KeplerianPropagator(orbit);
        propagator.setAttitudeProvider(sequence);

        // -------------------------------------------------
        // WHEN (backward propagation past the switch date)
        // -------------------------------------------------

        // Propagate first — this discovers the event. eventDate is null until this call.
        propagator.propagate(initialDate.shiftedBy(-1000.0));

        // -------------------------------------------------
        // THEN
        // -------------------------------------------------

        // Handler was called exactly once, at switchDate, which is before initialDate
        Assertions.assertNotNull(eventDate.get(), "Event must be triggered during backward propagation");
        Assertions.assertEquals(-500.0, eventDate.get().durationFrom(initialDate), 1.0e-3);
        Assertions.assertTrue(eventDate.get().compareTo(initialDate) < 0,
                "Event must occur before initialDate (backward propagation)");

        // During backward propagation, switchOccurred is called as (future, past, state),
        // i.e. the arguments are reversed relative to the switch definition (past, future).
        Assertions.assertEquals(target, prevRef.get());
        Assertions.assertEquals(nadir,  nextRef.get());

        // Inside-window sample MUST come before any further propagator.propagate(...) call.
        // Each propagate() invokes init(), which trims the activated map relative to the new
        // start state. After the backward propagation above, the transition window is installed
        // at [switchDate-transitionDuration, switchDate]; sampling here while it is still in place
        // verifies the backward-installed TransitionProvider directly.
        final KeplerianPropagator orbitProp = new KeplerianPropagator(orbit);
        final SpacecraftState atTrueStart      = orbitProp.propagate(switchDate);
        final SpacecraftState atTransitionEnd  = orbitProp.propagate(switchDate.shiftedBy(transitionDuration));
        final Attitude startBoundary = nadir.getAttitude( atTrueStart.getOrbit(), switchDate, inertial);
        final Attitude endBoundary   = target.getAttitude( atTransitionEnd.getOrbit(), switchDate.shiftedBy(transitionDuration), inertial);
        final AttitudeTransitionProvider refLive =
                new TanyginTransitionModel(transitionDuration, AngularDerivativesFilter.USE_R)
                        .withBoundaries(constantLaw(startBoundary), constantLaw(endBoundary), stateWith(startBoundary), true);
        final AbsoluteDate midDate = switchDate.shiftedBy(transitionDuration / 2.0);
        final SpacecraftState atMid = orbitProp.propagate(midDate);
        final Attitude expectedMid = refLive.getAttitude(atMid.getOrbit(), midDate, inertial);
        final Attitude actualMid   = sequence.getAttitude(orbit, midDate, inertial);
        Assertions.assertEquals(0.0,
                Rotation.distance(actualMid.getRotation(), expectedMid.getRotation()),
                1.0e-12,
                "Inside the transition window the sequence must match the slew model exactly");

        // Well before the switch in forward time: active provider = nadir
        final SpacecraftState stateBeforeSwitch = propagator.propagate(switchDate.shiftedBy(-10.0));
        final Attitude expectedNadir = nadir.getAttitude( stateBeforeSwitch.getOrbit(), stateBeforeSwitch.getDate(), stateBeforeSwitch.getFrame());
        Assertions.assertEquals(0.0,
                Rotation.distance(stateBeforeSwitch.getAttitude().getRotation(), expectedNadir.getRotation()),
                1e-12);

        // Well after the full transition in forward time: active provider = target
        final SpacecraftState stateAfterTransition = propagator.propagate(switchDate.shiftedBy(transitionDuration + 10.0));
        final Attitude expectedTarget = target.getAttitude( stateAfterTransition.getOrbit(), stateAfterTransition.getDate(), stateAfterTransition.getFrame());
        Assertions.assertEquals(0.0,
                Rotation.distance(stateAfterTransition.getAttitude().getRotation(), expectedTarget.getRotation()),
                1e-12);
    }

    private void setInEclipse(AbsoluteDate lastChange, boolean inEclipse) {
        this.lastChange = lastChange;
        this.inEclipse = inEclipse;
    }

    private void checkEqualAttitudes(final Attitude expected, final Attitude tested) {
        Assertions.assertEquals(0.0, Rotation.distance(expected.getRotation(), tested.getRotation()), 1.0e-14);
        Assertions.assertEquals(0.0, Vector3D.distance(expected.getSpin(), tested.getSpin()), 1.0e-11);
        Assertions.assertEquals(0.0,
                Vector3D.distance(expected.getRotationAcceleration(), tested.getRotationAcceleration()), 1.0e-9);
    }

    private void checkBetweenAttitudes(final Attitude limit1, final Attitude limit2, final Attitude tested) {
        final Rotation r1 = limit1.getRotation();
        final Rotation r2 = limit2.getRotation();
        final Rotation t  = tested.getRotation();
        final double reorientationAngle = Rotation.distance(r1, r2);
        Assertions.assertTrue(Rotation.distance(t, r1) < reorientationAngle);
        Assertions.assertTrue(Rotation.distance(t, r2) < reorientationAngle);
    }

    @BeforeEach
    public void setUp() {
        Utils.setDataRoot("regular-data:potential");
    }

}