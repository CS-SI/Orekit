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

package org.orekit.estimation.iod;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.orekit.bodies.BodyShape;
import org.orekit.bodies.GeodeticPoint;
import org.orekit.bodies.OneAxisEllipsoid;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.estimation.Context;
import org.orekit.estimation.EstimationTestUtils;
import org.orekit.estimation.measurements.AngularAzEl;
import org.orekit.estimation.measurements.AngularAzElMeasurementCreator;
import org.orekit.estimation.measurements.AngularRaDec;
import org.orekit.estimation.measurements.AngularRaDecMeasurementCreator;
import org.orekit.estimation.measurements.GroundStation;
import org.orekit.estimation.measurements.ObservableSatellite;
import org.orekit.estimation.measurements.ObservedMeasurement;
import org.orekit.estimation.measurements.PVMeasurementCreator;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.TopocentricFrame;
import org.orekit.models.earth.ReferenceEllipsoid;
import org.orekit.orbits.CartesianOrbit;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.OrbitParamsType;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.Propagator;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.conversion.NumericalPropagatorBuilder;
import org.orekit.signal.SignalReceptionCondition;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.Month;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.Constants;
import org.orekit.utils.IERSConventions;
import org.orekit.utils.PVCoordinates;

/**
 *
 * Source: <a href="http://ccar.colorado.edu/asen5050/projects/projects_2012/kemble/gibbs_derivation.html">...</a>
 *
 * @author Joris Olympio
 * @since 7.1
 *
 */
class IodGoodingTest extends AbstractIodTest {


    /**
     * Example from Gooding's report
     */
    @Test
    void testHerrick() {
        // Observer locations
        Vector3D position1 = new Vector3D(0.7000687, 0.6429399, 0.2789211);
        Vector3D position2 = new Vector3D(0.4306907, 0.8143496, 0.3532745);
        Vector3D position3 = new Vector3D(0.0628371, 0.9007098, 0.3907417);

        // Pointing direction unit vectors
        Vector3D direction1 = new Vector3D(0.9028975, 0.0606048, 0.4255621).normalize();
        Vector3D direction2 = new Vector3D(0.9224764, 0.0518570, 0.3825549).normalize();
        Vector3D direction3 = new Vector3D(0.9347684, 0.0802269, 0.3460802).normalize();

        // Times (just need time between obs)
        AbsoluteDate t1 = new AbsoluteDate(2023, Month.JUNE, 9, 17, 4, 59.10, TimeScalesFactory.getUTC());
        AbsoluteDate t2 = t1.shiftedBy(0.325593);
        AbsoluteDate t3 = t1.shiftedBy(0.701944);

        // Estimate using problem-specific mu
        IodGooding iod = new IodGooding(1.0);

        // Solution 1
        iod.estimate(gcrf,
                     position1,
                     position2,
                     position3,
                     direction1,
                     t1,
                     direction2,
                     t2,
                     direction3,
                     t3);

        Assertions.assertEquals(2.399197226489, iod.getRange1(), 1e-9);
        Assertions.assertEquals(2.563703947213, iod.getRange2(), 1e-9);
        Assertions.assertEquals(2.824544883197, iod.getRange3(), 1e-9);

        // Test the range guesses in isolation
        List<IodGoodingRangeGuess> rangeGuesses = IodGooding.defaultRangeGuesses(gcrf, 1.0, t1, t2, t3);
        for (IodGoodingRangeGuess rangeGuess : rangeGuesses) {

            iod.estimate(gcrf,
                         position1,
                         position2,
                         position3,
                         direction1,
                         t1,
                         direction2,
                         t2,
                         direction3,
                         t3,
                         Collections.singletonList(rangeGuess));

            if (rangeGuess instanceof SmallValueRangeGuess || rangeGuess instanceof ProjectionRangeGuess) {
                Assertions.assertEquals(-3.632101136049314E-4, iod.getRange1(), 1e-14);
                Assertions.assertEquals(1.4431307626296111E-4, iod.getRange2(), 1e-14);
                Assertions.assertEquals(1.66308509250455E-4, iod.getRange3(), 1e-14);
            } else {
                Assertions.assertEquals(2.399197226489, iod.getRange1(), 1e-9);
                Assertions.assertEquals(2.563703947213, iod.getRange2(), 1e-9);
                Assertions.assertEquals(2.824544883197, iod.getRange3(), 1e-9);
            }
        }

    }

    /**
     * Example from Gooding's report
     */
    @Test
    void testRevisedEscobal() {
        // Observer locations
        Vector3D position1 = new Vector3D(0.16606957, 0.84119785, -0.51291356);
        Vector3D position2 = new Vector3D(-0.73815134, -0.41528280, 0.53035336);
        Vector3D position3 = new Vector3D(-0.73343987, -0.42352540, 0.53037164);

        // Pointing direction unit vectors
        Vector3D direction1 = new Vector3D(-0.92475472, -0.37382824, -0.07128226).normalize();
        Vector3D direction2 = new Vector3D(0.80904274, -0.55953385, 0.17992142).normalize();
        Vector3D direction3 = new Vector3D(0.85044131, -0.49106628, 0.18868888).normalize();

        // Times (just need time between obs)
        AbsoluteDate t1 = new AbsoluteDate(2023, Month.JUNE, 9, 17, 4, 59.10, TimeScalesFactory.getUTC());
        AbsoluteDate t2 = t1.shiftedBy(0.0381533);
        AbsoluteDate t3 = t1.shiftedBy(0.0399364);

        // Estimate using problem-specific mu
        IodGooding iod = new IodGooding(11467.89807);

        // Solution 1
        iod.estimate(gcrf,
                     position1,
                     position2,
                     position3,
                     direction1,
                     t1,
                     direction2,
                     t2,
                     direction3,
                     t3);
        Assertions.assertEquals(7.508030354109, iod.getRange1(), 1e-9);
        Assertions.assertEquals(2.970622569286, iod.getRange2(), 1e-9);
        Assertions.assertEquals(3.290782845481, iod.getRange3(), 1e-9);

        // Solution 2
        iod.estimate(gcrf,
                     position1,
                     position2,
                     position3,
                     direction1,
                     t1,
                     direction2,
                     t2,
                     direction3,
                     t3,
                     Collections.singletonList(new ConstantRangeGuess(3.0, 2.0)));
        Assertions.assertEquals(3.591011270710, iod.getRange1(), 1e-9);
        Assertions.assertEquals(1.883891729169, iod.getRange2(), 1e-9);
        Assertions.assertEquals(2.031800787010, iod.getRange3(), 1e-9);

        // Solution 3
        iod.estimate(gcrf,
                     position1,
                     position2,
                     position3,
                     direction1,
                     t1,
                     direction2,
                     t2,
                     direction3,
                     t3,
                     Collections.singletonList(new ConstantRangeGuess(1.0, 1.0)));
        Assertions.assertEquals(1.100072662216, iod.getRange1(), 1e-9);
        Assertions.assertEquals(1.518998485736, iod.getRange2(), 1e-9);
        Assertions.assertEquals(1.578206979185, iod.getRange3(), 1e-9);

        // Solution 4
        iod.estimate(gcrf,
                     position1,
                     position2,
                     position3,
                     direction1,
                     t1,
                     direction2,
                     t2,
                     direction3,
                     t3,
                     Collections.singletonList(new ConstantRangeGuess(0.1, 0.1)));
        Assertions.assertEquals(0.014616956287, iod.getRange1(), 1e-9);
        Assertions.assertEquals(0.446474185383, iod.getRange2(), 1e-9);
        Assertions.assertEquals(-0.291261277917, iod.getRange3(), 1e-9);
    }


    /**
     * Example from Gooding's report
     */
    @Test
    void testSecondEscobal() {

        // Observer locations
        Vector3D position1 = new Vector3D(3941.7283, -3291.9961, 3769.7326);
        Vector3D position2 = new Vector3D(3956.2035, -3274.5861, 3769.7326);
        Vector3D position3 = new Vector3D(3972.4058, -3254.9120, 3769.7326);

        // Pointing direction unit vectors
        Vector3D direction1 = new Vector3D(-0.25745288, -0.93936322, 0.22652759).normalize();
        Vector3D direction2 = new Vector3D(-0.15323536, -0.96109718, 0.22980675).normalize();
        Vector3D direction3 = new Vector3D(-0.00248708, -0.97435020, 0.22502333).normalize();

        // Times (just need time between obs)
        AbsoluteDate t1 = new AbsoluteDate(2023, Month.JUNE, 9, 17, 4, 59.10, TimeScalesFactory.getUTC());
        AbsoluteDate t2 = t1.shiftedBy(60.459);
        AbsoluteDate t3 = t1.shiftedBy(128.516);

        // Estimate using problem-specific mu
        double mu = 398601.3;
        IodGooding iod = new IodGooding(mu);

        // Solution 1
        iod.estimate(gcrf,
                     position1,
                     position2,
                     position3,
                     direction1,
                     t1,
                     direction2,
                     t2,
                     direction3,
                     t3);

        Assertions.assertEquals(2728.446508110, iod.getRange1(), 1e-9);
        Assertions.assertEquals(2404.741709, iod.getRange2(), 1e-6);
        Assertions.assertEquals(2061.116114538, iod.getRange3(), 1e-9);
    }

    /**
     * Example from Gooding's paper
     */
    @Test
    void testMarsden() {

        // Observer locations
        Vector3D position1 = new Vector3D(0.976158959, -0.228543158, -0.099056153);
        Vector3D position2 = new Vector3D(-0.570816853, 0.735996917, 0.319119450);
        Vector3D position3 = new Vector3D(-0.909205804, 0.359348664, 0.155811658);

        // Pointing direction unit vectors
        Vector3D direction1 = new Vector3D(0.981950322, 0.176356395, -0.068351936).normalize();
        Vector3D direction2 = new Vector3D(-0.515268519, 0.759734316, 0.396613317).normalize();
        Vector3D direction3 = new Vector3D(-0.420980635, 0.802047494, 0.423668647).normalize();

        // Times (just need time between obs)
        AbsoluteDate t1 = new AbsoluteDate(2023, Month.JUNE, 9, 17, 4, 59.10, TimeScalesFactory.getUTC());
        AbsoluteDate t2 = t1.shiftedBy(71.51143073);
        AbsoluteDate t3 = t1.shiftedBy(72.04293220);

        // Estimate using problem-specific mu
        IodGooding iod = new IodGooding(1.0);

        // Solution 6 from Table 2 (the true solution) using small (non-zero) initial guess
        List<IodGoodingRangeGuess> rangeGuesses = IodGooding.defaultRangeGuesses(gcrf, 1.0, t1, t2, t3);
        iod.estimate(gcrf,
                     position1,
                     position2,
                     position3,
                     direction1,
                     t1,
                     direction2,
                     t2,
                     direction3,
                     t3,
                     rangeGuesses,
                     3,
                     true);
        Assertions.assertEquals(1.200311748, iod.getRange1(), 1e-9);
        Assertions.assertEquals(1.334352279, iod.getRange2(), 1e-9);
        Assertions.assertEquals(1.497023452, iod.getRange3(), 1e-9);

        // Make sure we get solutions for some other revolution counts
        for (int nRev = 0; nRev <= 8; ++nRev) {
            final int testRev = nRev;
            Assertions.assertDoesNotThrow(() -> iod.estimate(gcrf,
                                                             position1,
                                                             position2,
                                                             position3,
                                                             direction1,
                                                             t1,
                                                             direction2,
                                                             t2,
                                                             direction3,
                                                             t3,
                                                             rangeGuesses,
                                                             testRev,
                                                             true));
        }

        // This problem fails if we remove the small value guess
        List<IodGoodingRangeGuess> rangeGuessSubset = rangeGuesses.stream()
                                                                  .filter(g -> !(g instanceof SmallValueRangeGuess))
                                                                  .collect(Collectors.toList());
        Exception e = Assertions.assertThrows(OrekitException.class, () -> iod.estimate(gcrf,
                                                                                        position1,
                                                                                        position2,
                                                                                        position3,
                                                                                        direction1,
                                                                                        t1,
                                                                                        direction2,
                                                                                        t2,
                                                                                        direction3,
                                                                                        t3,
                                                                                        rangeGuessSubset,
                                                                                        3,
                                                                                        true));
        Assertions.assertEquals(OrekitMessages.IOD_GOODING_TOO_MANY_RESTARTS.getSourceString(), e.getMessage());
    }


    @Test
    void testShortArcs() {

        // Frames
        Frame fixedFrame = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        Frame inertialFrame = FramesFactory.getGCRF();

        // Time
        AbsoluteDate epoch = new AbsoluteDate(2026, Month.APRIL, 8, 11, 16, 45.8, TimeScalesFactory.getUTC());
        double deltaT = 60.0;

        // Ground station
        GeodeticPoint stationLocation =
                new GeodeticPoint(FastMath.toRadians(20.0), FastMath.toRadians(10.0), 2000.0);
        BodyShape bodyShape = ReferenceEllipsoid.getWgs84(fixedFrame);
        TopocentricFrame stationFrame = new TopocentricFrame(bodyShape, stationLocation, "station");

        // Pick an initial pointing direction
        double azimuth = FastMath.toRadians(175.0);
        double elevation = FastMath.toRadians(66.0);

        // Loop over ranges
        double minRange = 500e3;
        double rangeStep = 2000e3;
        for (int rangeMultiple = 0; rangeMultiple < 20; ++rangeMultiple) {

            // Construct an orbit at this range
            double range = minRange + rangeMultiple * rangeStep;
            Orbit orbit = circularOrbitAtRange(azimuth, elevation, range, stationFrame, epoch);

            // Site locations and perfect pointing directions (no light time)
            Vector3D location1 = stationFrame.getPosition(epoch, inertialFrame);
            Vector3D pointing1 = orbit.getPosition().subtract(location1).normalize();

            AbsoluteDate date2 = epoch.shiftedBy(deltaT);
            Vector3D location2 = stationFrame.getPosition(date2, inertialFrame);
            Vector3D pointing2 = orbit.getPosition(date2, inertialFrame).subtract(location2).normalize();

            AbsoluteDate date3 = epoch.shiftedBy(2.0 * deltaT);
            Vector3D location3 = stationFrame.getPosition(date3, inertialFrame);
            Vector3D pointing3 = orbit.getPosition(date3, inertialFrame).subtract(location3).normalize();

            // IOD
            IodGooding iod = new IodGooding(orbit.getMu());
            Orbit iodOrbit = iod.estimate(inertialFrame,
                                          location1,
                                          location2,
                                          location3,
                                          pointing1,
                                          epoch,
                                          pointing2,
                                          date2,
                                          pointing3,
                                          date3);

            // Test that IOD range is our expected range and resulting orbit is circular
            Assertions.assertEquals(range, iod.getRange1(), range * 1e-9);
            Assertions.assertEquals(0.0, iodOrbit.getE(), 1e-9);
            Assertions.assertTrue(iod.getIterationCount() < 12);
        }
    }


    private static Orbit circularOrbitAtRange(double azimuth,
                                              double elevation,
                                              double range,
                                              TopocentricFrame stationFrame,
                                              AbsoluteDate date) {
        double mu = Constants.IERS2010_EARTH_MU;
        Frame inertialFrame = FramesFactory.getGCRF();

        // Calculate position at range in the station frame
        GeodeticPoint point = stationFrame.pointAtDistance(azimuth, elevation, range);
        Vector3D positionFixed = stationFrame.getParentShape().transform(point);
        Vector3D position = stationFrame.getParentShape()
                                        .getBodyFrame()
                                        .getTransformTo(inertialFrame, date)
                                        .transformPosition(positionFixed);

        // Generate velocity perpendicular to position in an arbitrary direction (East)
        Vector3D zAxis = new Vector3D(0, 0, 1);
        Vector3D vDir = Vector3D.crossProduct(zAxis, position);

        // Vis-viva for a circular orbit (a = r)
        double r = position.getNorm();
        double vMag = FastMath.sqrt(mu / r);

        Vector3D velocity = vDir.normalize().scalarMultiply(vMag);

        return new CartesianOrbit(new PVCoordinates(position, velocity), inertialFrame, date, mu);
    }


    /**
     * Based on example provided in forum thread:
     * <a href="https://forum.orekit.org/t/iodgooging-orbit-got-from-three-angular-observations/2749">IodGooding</a>
     */
    @Test
    void testIssue1166RaDec() {
        AbsoluteDate t1 = new AbsoluteDate(2023, Month.JUNE, 9, 17, 4, 59.10, TimeScalesFactory.getUTC());
        AbsoluteDate t2 = new AbsoluteDate(2023, Month.JUNE, 9, 17, 10, 50.66, TimeScalesFactory.getUTC());
        AbsoluteDate t3 = new AbsoluteDate(2023, Month.JUNE, 9, 17, 16, 21.09, TimeScalesFactory.getUTC());

        Vector3D RA = new Vector3D((15. * (16. + 5. / 60. + 51.20 / 3600.)),
                                   (15. * (16. + 11. / 60. + 43.73 / 3600.)), (15. * (16. + 17. / 60. + 15.1 / 3600.)));

        Vector3D DEC = new Vector3D((-(6. + 31. / 60. + 44.22 / 3600.)),
                                    (-(6. + 31. / 60. + 52.36 / 3600.)),
                                    (-(6. + 32. / 60. + 0.03 / 3600.)));

        Frame ITRF = FramesFactory.getITRF(IERSConventions.IERS_2010, true);
        OneAxisEllipsoid earth =
                new OneAxisEllipsoid(Constants.WGS84_EARTH_EQUATORIAL_RADIUS, Constants.WGS84_EARTH_FLATTENING, ITRF);
        GeodeticPoint stationCoord =
                new GeodeticPoint(FastMath.toRadians(43.05722), FastMath.toRadians(76.971667), 2735.0);
        TopocentricFrame stationFrame = new TopocentricFrame(earth, stationCoord, "N42");
        GroundStation ground_station = new GroundStation(stationFrame);
        ground_station.getParametersDrivers().forEach(driver -> driver.setReferenceDate(AbsoluteDate.ARBITRARY_EPOCH));

        double[] angular1 = {FastMath.toRadians(RA.getX()), FastMath.toRadians(DEC.getX())};
        double[] angular2 = {FastMath.toRadians(RA.getY()), FastMath.toRadians(DEC.getY())};
        double[] angular3 = {FastMath.toRadians(RA.getZ()), FastMath.toRadians(DEC.getZ())};

        AngularRaDec raDec1 = new AngularRaDec(ground_station,
                                               FramesFactory.getEME2000(),
                                               t1,
                                               angular1,
                                               new double[]{1.0, 1.0},
                                               new double[]{1.0, 1.0},
                                               new ObservableSatellite(1));
        AngularRaDec raDec2 = new AngularRaDec(ground_station,
                                               FramesFactory.getEME2000(),
                                               t2,
                                               angular2,
                                               new double[]{1.0, 1.0},
                                               new double[]{1.0, 1.0},
                                               new ObservableSatellite(1));
        AngularRaDec raDec3 = new AngularRaDec(ground_station,
                                               FramesFactory.getEME2000(),
                                               t3,
                                               angular3,
                                               new double[]{1.0, 1.0},
                                               new double[]{1.0, 1.0},
                                               new ObservableSatellite(1));

        // Gauss: {a: 4.238973764054024E7; e: 0.004324857593564294; i: 0.09157752601786696; pa: 170.725916897286; raan: 91.00902931155805; v: -19.971524129451392;}
        // Laplace: {a: 4.2394495034863256E7; e: 0.004440883687182993; i: 0.09000218139994348; pa: 173.17005925268154; raan: 91.20208239937111; v: -22.60862919684909;}
        // BEFORE the fix -> Gooding: {a: 6.993021221010809E7; e: 0.3347390725866758; i: 0.5890565053278204; pa: -108.07120996868652; raan: -12.64337508041537; v: 2.587189785272028;}
        // Values changed slightly after updating to new Lambert solver
        // BEFORE the update -> Gooding {a: 4.242929828622434E7; e: 0.005085550484861005; i: 0.09455751549021724; pa: 162.64799060142445; raan: 90.00027281152558; v: -10.884841988914873;}
        // AFTER the update (still forcing an intermediate planar solution) -> Gooding: Keplerian parameters: {a: 4.24005580583484E7; e: 0.004504568388984429; i: 0.09137634765562494; pa: 170.11608706699448; raan: 90.77888177203218; v: -19.131472323473997;}
        IodGooding iod = new IodGooding(mu);
        Orbit estimatedOrbitGooding = iod.estimate(eme2000, raDec1, raDec2, raDec3);
        KeplerianOrbit orbitGooding = new KeplerianOrbit(estimatedOrbitGooding);
        Assertions.assertEquals(4.24005580583484E7, orbitGooding.getA(), 0.1);
        Assertions.assertEquals(0.004504568388984429, orbitGooding.getE(), 1.0e-10);
        Assertions.assertEquals(FastMath.toRadians(0.09137634765562494), orbitGooding.getI(), 1.0e-10);
        Assertions.assertEquals(FastMath.toRadians(170.11608706699448), orbitGooding.getPeriapsisArgument(), 1.0e-9);
        Assertions.assertEquals(FastMath.toRadians(90.77888177203218),
                                orbitGooding.getRightAscensionOfAscendingNode(),
                                1.0e-9);
        Assertions.assertEquals(FastMath.toRadians(-19.131472323473997), orbitGooding.getTrueAnomaly(), 1.0e-9);
        Assertions.assertEquals(4, iod.getIterationCount());
    }

    @Test
    void testIssue1166AzEl() {
        // Generate measurements
        final Context context = EstimationTestUtils.eccentricContext("regular-data:potential:tides");
        final NumericalPropagatorBuilder propagatorBuilder =
                context.createNumerical(OrbitParamsType.KEPLERIAN, PositionAngleType.TRUE, true, 1.0e-6, 60.0, 0.001);
        final Propagator propagator = EstimationTestUtils.createPropagator(context.initialOrbit, propagatorBuilder);
        final List<ObservedMeasurement<?>> measurements = EstimationTestUtils.createMeasurements(propagator,
                                                                                                 new AngularAzElMeasurementCreator(
                                                                                                         context),
                                                                                                 0.0, 1.0, 60.0);
        final AngularAzEl azEl1 = (AngularAzEl) measurements.getFirst();
        final AngularAzEl azEl2 = (AngularAzEl) measurements.get(20);
        final AngularAzEl azEl3 = (AngularAzEl) measurements.get(40);

        // Solve
        IodGooding iod = new IodGooding(mu);
        Orbit orbitGooding = iod.estimate(eme2000, azEl1, azEl2, azEl3);

        // IOD should be close to original (roughly accounting for light-time)
        SpacecraftState midPointAtReceive = propagator.propagate(azEl2.getDate());

        double tau = azEl2.getSignalTravelTimeModel()
                          .getAdjustableEmitterComputer(midPointAtReceive.getOrbit())
                          .computeDelay(new SignalReceptionCondition(azEl2.getDate(),
                                                                     azEl2.getStation()
                                                                          .getBaseFrame()
                                                                          .getPosition(azEl2.getDate(), eme2000),
                                                                     eme2000));
        SpacecraftState midPoint = propagator.propagate(azEl2.getDate().shiftedBy(-tau));

        Assertions.assertTrue(midPoint.getPosition().subtract(orbitGooding.getPosition()).getNorm() < 40.0);
        Assertions.assertTrue(midPoint.getVelocity().subtract(orbitGooding.getVelocity()).getNorm() < 5e-3);

        // Check iteration count
        Assertions.assertEquals(8, iod.getIterationCount());
    }

    @Test
    void testGooding() {
        final Context context = EstimationTestUtils.eccentricContext("regular-data:potential:tides");

        final double mu = context.initialOrbit.getMu();
        final Frame frame = context.initialOrbit.getFrame();

        final NumericalPropagatorBuilder propagatorBuilder =
                context.createNumerical(OrbitParamsType.KEPLERIAN, PositionAngleType.TRUE, true,
                                        1.0e-6, 60.0, 0.001);

        // create perfect range measurements
        final Propagator propagator = EstimationTestUtils.createPropagator(context.initialOrbit,
                                                                           propagatorBuilder);

        final List<ObservedMeasurement<?>> measurements =
                EstimationTestUtils.createMeasurements(propagator,
                                                       new PVMeasurementCreator(),
                                                       0.0, 1.0, 60.0);

        // measurement data 1
        final int idMeasure1 = 0;
        final AbsoluteDate date1 = measurements.get(idMeasure1).getDate();
        final Vector3D stapos1 = Vector3D.ZERO;
        final Vector3D position1 = new Vector3D(measurements.get(idMeasure1).getObservedValue()[0],
                                                measurements.get(idMeasure1).getObservedValue()[1],
                                                measurements.get(idMeasure1).getObservedValue()[2]);
        final double r1 = position1.getNorm();
        final Vector3D lineOfSight1 = position1.normalize();

        // measurement data 2
        final int idMeasure2 = 20;
        final AbsoluteDate date2 = measurements.get(idMeasure2).getDate();
        final Vector3D stapos2 = Vector3D.ZERO;
        final Vector3D position2 = new Vector3D(measurements.get(idMeasure2).getObservedValue()[0],
                                                measurements.get(idMeasure2).getObservedValue()[1],
                                                measurements.get(idMeasure2).getObservedValue()[2]);
        final Vector3D lineOfSight2 = position2.normalize();

        // measurement data 3
        final int idMeasure3 = 40;
        final AbsoluteDate date3 = measurements.get(idMeasure3).getDate();
        final Vector3D stapos3 = Vector3D.ZERO;
        final Vector3D position3 = new Vector3D(measurements.get(idMeasure3).getObservedValue()[0],
                                                measurements.get(idMeasure3).getObservedValue()[1],
                                                measurements.get(idMeasure3).getObservedValue()[2]);
        final double r3 = position3.getNorm();
        final Vector3D lineOfSight3 = position3.normalize();

        // instantiate the IOD method
        final IodGooding iod = new IodGooding(mu);

        // the problem is very sensitive, and unless one can provide the exact
        // initial range estimate, the estimate may be far off the truth...
        final Orbit orbit = iod.estimate(frame,
                                         stapos1, stapos2, stapos3,
                                         lineOfSight1, date1,
                                         lineOfSight2, date2,
                                         lineOfSight3, date3,
                                         Collections.singletonList(new ConstantRangeGuess(r1 + 100, r3 - 100)));

        // IOD should be close to original
        SpacecraftState midPoint = propagator.propagate(date2);
        Assertions.assertTrue(midPoint.getPosition().subtract(orbit.getPosition()).getNorm() < 10.0);
        Assertions.assertTrue(midPoint.getVelocity().subtract(orbit.getVelocity()).getNorm() < 0.01);

        // Check iteration count
        Assertions.assertEquals(3, iod.getIterationCount());
    }

    @Test
    void testIssue756() {
        final Context context = EstimationTestUtils.eccentricContext("regular-data:potential:tides");

        final double mu = context.initialOrbit.getMu();
        final Frame frame = context.initialOrbit.getFrame();

        final NumericalPropagatorBuilder propagatorBuilder =
                context.createNumerical(OrbitParamsType.KEPLERIAN, PositionAngleType.TRUE, true,
                                        1.0e-6, 60.0, 0.001);

        // create perfect range measurements
        final Propagator propagator = EstimationTestUtils.createPropagator(context.initialOrbit,
                                                                           propagatorBuilder);

        final List<ObservedMeasurement<?>> measurements =
                EstimationTestUtils.createMeasurements(propagator,
                                                       new AngularRaDecMeasurementCreator(context),
                                                       0.0, 1.0, 60.0);

        // Angular measurements
        final AngularRaDec raDec1 = (AngularRaDec) measurements.getFirst();
        final AngularRaDec raDec2 = (AngularRaDec) measurements.get(20);
        final AngularRaDec raDec3 = (AngularRaDec) measurements.get(40);

        // instantiate the IOD method
        final IodGooding iod = new IodGooding(mu);

        final Orbit orbit1 = iod.estimate(frame, raDec1, raDec2, raDec3);
        final int iterationCount1 = iod.getIterationCount();

        final Orbit orbit2 = iod.estimate(frame,
                                          raDec1.getObserver()
                                                .getPVCoordinatesProvider()
                                                .getPosition(raDec1.getDate(), frame),
                                          raDec2.getObserver()
                                                .getPVCoordinatesProvider()
                                                .getPosition(raDec2.getDate(), frame),
                                          raDec3.getObserver()
                                                .getPVCoordinatesProvider()
                                                .getPosition(raDec3.getDate(), frame),
                                          raDec1.getObservedLineOfSight(frame), raDec1.getDate(),
                                          raDec2.getObservedLineOfSight(frame), raDec2.getDate(),
                                          raDec3.getObservedLineOfSight(frame), raDec3.getDate());
        final int iterationCount2 = iod.getIterationCount();

        // Orbit 1 and 2 should be identical
        Assertions.assertEquals(0.0, orbit1.getPosition().subtract(orbit2.getPosition()).getNorm());
        Assertions.assertEquals(0.0, orbit1.getVelocity().subtract(orbit2.getVelocity()).getNorm());

        // Iteration counts should be the same
        Assertions.assertEquals(8, iterationCount1);
        Assertions.assertEquals(8, iterationCount2);

        // IOD should be close to original
        SpacecraftState midPoint = propagator.propagate(raDec2.getDate());
        Assertions.assertTrue(midPoint.getPosition().subtract(orbit1.getPosition()).getNorm() < 170.0);
        Assertions.assertTrue(midPoint.getVelocity().subtract(orbit1.getVelocity()).getNorm() < 0.06);
    }

    @Test
    void testIssue1216() {
        final Context context = EstimationTestUtils.eccentricContext("regular-data:potential:tides");

        final double mu = context.initialOrbit.getMu();
        final Frame frame = context.initialOrbit.getFrame();

        final NumericalPropagatorBuilder propagatorBuilder =
                context.createNumerical(OrbitParamsType.KEPLERIAN, PositionAngleType.TRUE, true,
                                        1.0e-6, 60.0, 0.001);

        // create perfect range measurements
        final Propagator propagator = EstimationTestUtils.createPropagator(context.initialOrbit,
                                                                           propagatorBuilder);

        final List<ObservedMeasurement<?>> measurements =
                EstimationTestUtils.createMeasurements(propagator,
                                                       new AngularAzElMeasurementCreator(context),
                                                       0.0, 1.0, 60.0);

        // Angular measurements
        final AngularAzEl azEl1 = (AngularAzEl) measurements.getFirst();
        final AngularAzEl azEl2 = (AngularAzEl) measurements.get(20);
        final AngularAzEl azEl3 = (AngularAzEl) measurements.get(40);

        // instantiate the IOD method
        final IodGooding iod = new IodGooding(mu);

        final Orbit orbit1 = iod.estimate(frame, azEl1, azEl2, azEl3);
        final int iterationCount1 = iod.getIterationCount();

        final Orbit orbit2 = iod.estimate(frame,
                                          azEl1.getStation()
                                               .getPVCoordinatesProvider()
                                               .getPosition(azEl1.getDate(), frame),
                                          azEl2.getStation()
                                               .getPVCoordinatesProvider()
                                               .getPosition(azEl2.getDate(), frame),
                                          azEl3.getStation()
                                               .getPVCoordinatesProvider()
                                               .getPosition(azEl3.getDate(), frame),
                                          azEl1.getObservedLineOfSight(frame), azEl1.getDate(),
                                          azEl2.getObservedLineOfSight(frame), azEl2.getDate(),
                                          azEl3.getObservedLineOfSight(frame), azEl3.getDate());
        final int iterationCount2 = iod.getIterationCount();

        // Orbit 1 and 2 should be identical
        Assertions.assertEquals(0.0, orbit1.getPosition().subtract(orbit2.getPosition()).getNorm());
        Assertions.assertEquals(0.0, orbit1.getVelocity().subtract(orbit2.getVelocity()).getNorm());

        // Iteration counts should be the same
        Assertions.assertEquals(8, iterationCount1);
        Assertions.assertEquals(8, iterationCount2);

        // IOD should be close to original
        SpacecraftState midPoint = propagator.propagate(azEl2.getDate());
        Assertions.assertTrue(midPoint.getPosition().subtract(orbit1.getPosition()).getNorm() < 170.0);
        Assertions.assertTrue(midPoint.getVelocity().subtract(orbit1.getVelocity()).getNorm() < 0.06);
    }

}
