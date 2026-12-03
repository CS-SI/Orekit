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

import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.geometry.euclidean.threed.RotationConvention;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.orekit.Utils;
import org.orekit.attitudes.transitions.models.AttitudeTransitionModel;
import org.orekit.attitudes.transitions.models.FixedDurationTransitionModel;
import org.orekit.attitudes.transitions.models.TanyginTransitionModel;
import org.orekit.attitudes.transitions.providers.AttitudeTransitionProvider;
import org.orekit.bodies.GeodeticPoint;
import org.orekit.bodies.OneAxisEllipsoid;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.TopocentricFrame;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.BoundedPropagator;
import org.orekit.propagation.EphemerisGenerator;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.analytical.BrouwerLyddanePropagator;
import org.orekit.propagation.events.ElevationDetector;
import org.orekit.propagation.events.handlers.ContinueOnEvent;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.AngularDerivativesFilter;
import org.orekit.utils.Constants;
import org.orekit.utils.IERSConventions;
import org.orekit.utils.PVCoordinatesProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Integration tests of the attitude transitions: a Brouwer-Lyddane propagator drives an
 * {@link AttitudesSequence} that slews from nadir to station pointing at the start of a station
 * pass and back to nadir at its end. The attitudes of the propagated states are compared to the
 * slews assembled by hand from the same models and the switch states.
 */
class AttitudeTransitionsIntegrationTest {

    /** Matching tolerance for attitudes, spins and accelerations. */
    private static final double TOL = 1.0e-9;

    /** Minimum angle (rad) of the slews, so that they are large. */
    private static final double MIN_SLEW_ANGLE = FastMath.toRadians(45.0);

    /** Propagation duration (s), the station pass takes place around 1200 s. */
    private static final double DURATION = 2000.0;

    private AbsoluteDate START;
    private Frame inertial;
    private OneAxisEllipsoid earth;
    private TopocentricFrame station;
    private AttitudeProvider nadir;
    private AttitudeProvider target;

    @BeforeEach
    void setUp() {
        Utils.setDataRoot("regular-data");
        START    = new AbsoluteDate(2024, 3, 21, 10, 0, 0.0, TimeScalesFactory.getUTC());
        inertial = FramesFactory.getGCRF();
        earth    = new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS, Constants.WGS84_EARTH_FLATTENING,
                                        FramesFactory.getITRF(IERSConventions.IERS_2010, true));
        // station about 500 km cross-track of the ground track
        station  = new TopocentricFrame(earth, new GeodeticPoint(FastMath.toRadians(17.2), FastMath.toRadians(-106.5), 0.0),
                                        "station");
        nadir    = new NadirPointing(inertial, earth);
        target   = new TargetPointing(inertial, station.getPoint(), earth);
    }

    static Stream<Arguments> models() {
        return Stream.of(
                // full 3D match of spin and acceleration at the boundaries
                Arguments.of("Tanygin", new TanyginTransitionModel(120.0, AngularDerivativesFilter.USE_RRA), true));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("models")
    void testStationPass(final String name, final AttitudeTransitionModel model, final boolean fullMatch) {

        // GIVEN a sequence nadir -> station pointing -> nadir, triggered at 0° elevation
        // same orbit without the sequence, as an ephemeris providing the positions to the reference laws
        final BrouwerLyddanePropagator orbitPropagator = newPropagator(nadir);
        final EphemerisGenerator generator = orbitPropagator.getEphemerisGenerator();
        orbitPropagator.propagate(START, START.shiftedBy(DURATION));
        final BoundedPropagator orbitOnly = generator.getGeneratedEphemeris();
        final List<SpacecraftState> switches = new ArrayList<>();
        final AttitudesSequence sequence = new AttitudesSequence();
        sequence.addSwitchingCondition(nadir, target, newDetector(), true, false, model,
                                       (preceding, following, state) -> switches.add(state));
        sequence.addSwitchingCondition(target, nadir, newDetector(), false, true, model,
                                       (preceding, following, state) -> switches.add(state));
        final BrouwerLyddanePropagator propagator = newPropagator(sequence);
        final List<SpacecraftState> states = new ArrayList<>();
        propagator.setStepHandler(10.0, states::add);

        // WHEN propagating once, past the pass and the second slew
        propagator.propagate(START.shiftedBy(DURATION));

        // THEN both slews are those obtained by assembling the models by hand
        Assertions.assertEquals(2, switches.size());
        final AttitudeTransitionProvider slew1 = model.withBoundaries(nadir, target, switches.get(0), true);
        final AttitudeTransitionProvider slew2 = model.withBoundaries(target, nadir, switches.get(1), true);
        final AbsoluteDate t1 = switches.get(0).getDate();
        final AbsoluteDate t2 = switches.get(1).getDate();
        Assertions.assertTrue(slew1.getMaxDate().isBefore(t2));
        Assertions.assertTrue(slew2.getMaxDate().isBefore(START.shiftedBy(DURATION)));
        Assertions.assertTrue(Rotation.distance(slew1.getStartAttitude().getRotation(),
                                                slew1.getEndAttitude().getRotation()) > MIN_SLEW_ANGLE);
        Assertions.assertTrue(Rotation.distance(slew2.getStartAttitude().getRotation(),
                                                slew2.getEndAttitude().getRotation()) > MIN_SLEW_ANGLE);

        final int[] counts = new int[5];
        for (final SpacecraftState state : states) {
            final AbsoluteDate date = state.getDate();
            final int phase;
            final AttitudeProvider expected;
            if (date.isBefore(t1)) {
                phase = 0; expected = nadir;
            } else if (!date.isAfter(slew1.getMaxDate())) {
                phase = 1; expected = slew1;
            } else if (date.isBefore(t2)) {
                phase = 2; expected = target;
            } else if (!date.isAfter(slew2.getMaxDate())) {
                phase = 3; expected = slew2;
            } else {
                phase = 4; expected = nadir;
            }
            counts[phase]++;
            assertSameAttitude(expected.getAttitude(orbitOnly, date, inertial), state.getAttitude());
        }
        for (final int count : counts) {
            Assertions.assertTrue(count > 0);
        }

        // THEN rates and accelerations are continuous at the slew boundaries
        for (final AttitudeTransitionProvider slew : List.of(slew1, slew2)) {
            final boolean first = slew == slew1;
            // fixed-duration models sample the next law along the trajectory of the query, so they end exactly on it;
            // the optimal-time model samples it once, with the Keplerian extrapolation of the switch state orbit
            final PVCoordinatesProvider endPv = model instanceof FixedDurationTransitionModel ? orbitOnly : switches.get(first ? 0 : 1).getOrbit();
            final AbsoluteDate start = slew.getMinDate();
            final AbsoluteDate end   = slew.getMaxDate();
            assertContinuous(slew.getAttitude(orbitOnly, start, inertial),
                             (first ? nadir : target).getAttitude(orbitOnly, start, inertial), fullMatch,
                             eigenAxis(slew, orbitOnly));
            assertContinuous(slew.getAttitude(endPv, end, inertial),
                             (first ? target : nadir).getAttitude(endPv, end, inertial), fullMatch,
                             eigenAxis(slew, endPv));
        }
    }

    private ElevationDetector newDetector() {
        return new ElevationDetector(60.0, 1.0e-3, station).withHandler(new ContinueOnEvent());
    }

    /** SSO at 700 km with e = 0.001, Brouwer-Lyddane with EIGEN5C coefficients and a small M2 drag term. */
    private BrouwerLyddanePropagator newPropagator(final AttitudeProvider attitudeProvider) {
        final Orbit orbit = new KeplerianOrbit(Constants.EIGEN5C_EARTH_EQUATORIAL_RADIUS + 700.0e3, 0.001,
                                               FastMath.toRadians(98.19), FastMath.toRadians(90.0),
                                               FastMath.toRadians(40.0), 0.0, PositionAngleType.MEAN,
                                               inertial, START, Constants.EIGEN5C_EARTH_MU);
        return new BrouwerLyddanePropagator(orbit, attitudeProvider, Constants.EIGEN5C_EARTH_EQUATORIAL_RADIUS,
                                            Constants.EIGEN5C_EARTH_MU, Constants.EIGEN5C_EARTH_C20,
                                            Constants.EIGEN5C_EARTH_C30, Constants.EIGEN5C_EARTH_C40,
                                            Constants.EIGEN5C_EARTH_C50, 1.0e-14);
    }

    /** Eigen axis of the slew evaluated along a trajectory, in the spacecraft frame. */
    private static Vector3D eigenAxis(final AttitudeTransitionProvider slew, final PVCoordinatesProvider pv) {
        final Frame frame = FramesFactory.getGCRF();
        return slew.getAttitude(pv, slew.getMaxDate(), frame).getRotation()
                   .compose(slew.getAttitude(pv, slew.getMinDate(), frame).getRotation().revert(),
                            RotationConvention.VECTOR_OPERATOR)
                   .getAxis(RotationConvention.VECTOR_OPERATOR);
    }

    private static void assertSameAttitude(final Attitude expected, final Attitude actual) {
        Assertions.assertEquals(0.0, Rotation.distance(expected.getRotation(), actual.getRotation()), TOL);
        Assertions.assertEquals(0.0, Vector3D.distance(expected.getSpin(), actual.getSpin()), TOL);
        Assertions.assertEquals(0.0, Vector3D.distance(expected.getRotationAcceleration(),
                                                       actual.getRotationAcceleration()), TOL);
    }

    private static void assertContinuous(final Attitude slew, final Attitude law, final boolean full,
                                         final Vector3D axis) {
        Assertions.assertEquals(0.0, Rotation.distance(slew.getRotation(), law.getRotation()), TOL);
        if (full) {
            assertSameAttitude(law, slew);
        } else {
            Assertions.assertEquals(Vector3D.dotProduct(law.getSpin(), axis),
                                    Vector3D.dotProduct(slew.getSpin(), axis), TOL);
            Assertions.assertEquals(Vector3D.dotProduct(law.getRotationAcceleration(), axis),
                                    Vector3D.dotProduct(slew.getRotationAcceleration(), axis), TOL);
        }
    }

}
