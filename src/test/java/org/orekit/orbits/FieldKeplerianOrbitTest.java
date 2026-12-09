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
package org.orekit.orbits;

import java.util.function.Function;

import org.hamcrest.MatcherAssert;
import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.hipparchus.analysis.UnivariateFunction;
import org.hipparchus.analysis.differentiation.DSFactory;
import org.hipparchus.analysis.differentiation.FiniteDifferencesDifferentiator;
import org.hipparchus.analysis.differentiation.UnivariateDifferentiableFunction;
import org.hipparchus.complex.Complex;
import org.hipparchus.complex.ComplexField;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.linear.FieldMatrixPreservingVisitor;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.MathArrays;
import org.hipparchus.util.MathUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.orekit.Utils;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitIllegalArgumentException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.frames.Transform;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.time.TimeOffset;
import org.orekit.time.TimeScalesFactory;
import org.orekit.utils.Constants;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.PVCoordinates;
import org.orekit.utils.TimeStampedFieldPVCoordinates;
import static org.orekit.OrekitMatchers.relativelyCloseTo;

class FieldKeplerianOrbitTest {

     // Body mu
    public double mu;

    @BeforeEach
    void setUp() {

        Utils.setDataRoot("regular-data");

        // Body mu
        mu = 3.9860047e14;

    }

    @ParameterizedTest
    @EnumSource(PositionAngleType.class)
    void testWithCachedPositionAngleType(final PositionAngleType positionAngleType) {
        // GIVEN
        final Vector3D position = new Vector3D(-29536113.0, 30329259.0, -100125.0);
        final Vector3D velocity = new Vector3D(-2194.0, -2141.0, -8.0);
        final PVCoordinates pvCoordinates = new PVCoordinates(position, velocity);
        final double muEarth = 3.9860047e14;
        final CartesianOrbit cartesianOrbit = new CartesianOrbit(pvCoordinates, FramesFactory.getEME2000(), AbsoluteDate.ARBITRARY_EPOCH, muEarth);
        final KeplerianOrbit keplerianOrbit = new KeplerianOrbit(cartesianOrbit);
        final Binary64Field field = Binary64Field.getInstance();
        final FieldKeplerianOrbit<Binary64> fieldOrbit = new FieldKeplerianOrbit<>(field, keplerianOrbit);
        // WHEN
        final FieldKeplerianOrbit<Binary64> orbit = fieldOrbit.withCachedPositionAngleType(positionAngleType);
        // THEN
        Assertions.assertEquals(fieldOrbit.getFrame(), orbit.getFrame());
        Assertions.assertEquals(fieldOrbit.getDate(), orbit.getDate());
        Assertions.assertEquals(fieldOrbit.getMu(), orbit.getMu());
        final Vector3D relativePosition = fieldOrbit.getPosition(orbit.getFrame()).subtract(
                orbit.getPosition()).toVector3D();
        Assertions.assertEquals(0., relativePosition.getNorm(), 1e-6);
        Assertions.assertEquals(fieldOrbit.hasNonKeplerianAcceleration(),
                orbit.hasNonKeplerianAcceleration());
    }

    @Test
    void testNonKeplerianAcceleration() {
        // GIVEN
        final PVCoordinates pvCoordinates = new PVCoordinates(new Vector3D(1, 2, 3),
                Vector3D.MINUS_K.scalarMultiply(0.1), Vector3D.MINUS_I);
        final CartesianOrbit cartesianOrbit = new CartesianOrbit(pvCoordinates, FramesFactory.getEME2000(),
                AbsoluteDate.ARBITRARY_EPOCH, 1.);
        final KeplerianOrbit keplerianOrbit = (KeplerianOrbit) OrbitParamsType.KEPLERIAN.convertType(cartesianOrbit);
        final Binary64Field field = Binary64Field.getInstance();
        final FieldCartesianOrbit<Binary64> fieldCartesianOrbit = new FieldCartesianOrbit<>(field, cartesianOrbit);
        final FieldKeplerianOrbit<Binary64> fieldKeplerianOrbit = new FieldKeplerianOrbit<>(field, keplerianOrbit);
        // WHEN
        final FieldVector3D<Binary64> nonKeplerianAcceleration = fieldKeplerianOrbit.nonKeplerianAcceleration();
        // THEN
        final FieldVector3D<Binary64> difference = nonKeplerianAcceleration.subtract(fieldCartesianOrbit.nonKeplerianAcceleration());
        Assertions.assertEquals(0., difference.getNorm().getReal(), 1e-10);
    }

    @Test
    void testInFrameNonKeplerian() {
        testTemplateInFrame(Vector3D.MINUS_J, PositionAngleType.TRUE);
    }

    @ParameterizedTest
    @EnumSource(PositionAngleType.class)
    void testInFrameKeplerian(final PositionAngleType positionAngleType) {
        testTemplateInFrame(Vector3D.ZERO, positionAngleType);
    }

    private void testTemplateInFrame(final Vector3D acceleration, final PositionAngleType positionAngleType) {
        // GIVEN
        final Vector3D position = new Vector3D(-29536113.0, 30329259.0, -100125.0);
        final Vector3D velocity = new Vector3D(-2194.0, -2141.0, -8.0);
        final PVCoordinates pvCoordinates = new PVCoordinates(position, velocity, acceleration);
        final double muEarth = 3.9860047e14;
        final CartesianOrbit cartesianOrbit = new CartesianOrbit(pvCoordinates, FramesFactory.getEME2000(),
                AbsoluteDate.ARBITRARY_EPOCH, muEarth);
        final KeplerianOrbit keplerianOrbit = new KeplerianOrbit(cartesianOrbit);
        final FieldKeplerianOrbit<Binary64> fieldOrbit = new FieldKeplerianOrbit<>(Binary64Field.getInstance(),
                keplerianOrbit).withCachedPositionAngleType(positionAngleType);
        // WHEN
        final FieldKeplerianOrbit<Binary64> fieldOrbitWithOtherFrame = fieldOrbit.inFrame(FramesFactory.getGCRF());
        // THEN
        Assertions.assertNotEquals(fieldOrbit.getFrame(), fieldOrbitWithOtherFrame.getFrame());
        Assertions.assertEquals(fieldOrbit.getDate(), fieldOrbitWithOtherFrame.getDate());
        Assertions.assertEquals(fieldOrbit.getMu(), fieldOrbitWithOtherFrame.getMu());
        final FieldVector3D<Binary64> relativePosition = fieldOrbit.getPosition(fieldOrbitWithOtherFrame.getFrame()).subtract(
                fieldOrbitWithOtherFrame.getPosition());
        Assertions.assertEquals(0., relativePosition.getNorm().getReal(), 1e-6);
        Assertions.assertEquals(fieldOrbit.hasNonKeplerianAcceleration(),
                fieldOrbitWithOtherFrame.hasNonKeplerianAcceleration());
    }

    @Test
    void testKepToKep() {
          doTestKeplerianToKeplerian(Binary64Field.getInstance());
    }

    @Test
    void testKepToCart() {
          doTestKeplerianToCartesian(Binary64Field.getInstance());
    }

    @Test
    void testKepToEquin() {
          doTestKeplerianToEquinoctial(Binary64Field.getInstance());
    }

    @Test
    void testAnomaly() {
          doTestAnomaly(Binary64Field.getInstance());
    }

    @Test
    void testPositionVelocityNorms() {
        doTestPositionVelocityNorms(Binary64Field.getInstance());
    }

    @Test
    void testGeometry() {
        doTestGeometry(Binary64Field.getInstance());
    }

    @Test
    void testSymmetry() {
        doTestSymmetry(Binary64Field.getInstance());
    }

    @Test
    void testNonInertialFrame() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> {
            doTestNonInertialFrame(Binary64Field.getInstance());
        });
    }

    @Test
    void testPeriod() {
        doTestPeriod(Binary64Field.getInstance());
    }

    @Test
    void testHyperbola1() {
        doTestHyperbola1(Binary64Field.getInstance());
    }

    @Test
    void testHyperbola2() {
        doTestHyperbola2(Binary64Field.getInstance());
    }

    @Test
    void testToOrbitWithoutDerivatives() {
        doTestToOrbitWithoutDerivatives(Binary64Field.getInstance());
    }

    @Test
    void testToOrbitWithDerivatives() {
        doTestToOrbitWithDerivatives(Binary64Field.getInstance());
    }

    @Test
    void testDerivativesConversionSymmetry() {
        doTestDerivativesConversionSymmetry(Binary64Field.getInstance());
    }

    @Test
    void testDerivativesConversionSymmetryHyperbolic() {
        doTestDerivativesConversionSymmetryHyperbolic(Binary64Field.getInstance());
    }

    @Test
    void testToString() {
        doTestToString(Binary64Field.getInstance());
    }

    @Test
    void testInconsistentHyperbola() {
        doTestInconsistentHyperbola(Binary64Field.getInstance());
    }

    @Test
    void testVeryLargeEccentricity() {
        doTestVeryLargeEccentricity(Binary64Field.getInstance());
    }

    @Test
    void testKeplerEquation() {
        doTestKeplerEquation(Binary64Field.getInstance());
    }

    @Test
    void testNumericalIssue() {
        doTestNumericalIssue25(Binary64Field.getInstance());
    }

    @Test
    void testPerfectlyEquatorial() {
        doTestPerfectlyEquatorial(Binary64Field.getInstance());
    }

    @Test
    void testJacobianReferenceEllipse() {
        doTestJacobianReferenceEllipse(Binary64Field.getInstance());
    }

    @Test
    void testJacobianFinitedDiff() {
        doTestJacobianFinitedifferencesEllipse(Binary64Field.getInstance());
    }

    @Test
    void testJacobianReferenceHyperbola() {
        doTestJacobianReferenceHyperbola(Binary64Field.getInstance());
    }

    @Test
    void testJacobianFinitDiffHyperbola() {
        doTestJacobianFinitedifferencesHyperbola(Binary64Field.getInstance());
    }

    @Test
    void testKeplerianDerivatives() {
        doTestKeplerianDerivatives(Binary64Field.getInstance());
    }

    @Test
    void testNonKeplerianEllipticDerivatives() {
        doTestNonKeplerianEllipticDerivatives(Binary64Field.getInstance());
    }

    @Test
    void testNonKeplerianHyperbolicDerivatives() {
        doTestNonKeplerianHyperbolicDerivatives(Binary64Field.getInstance());
    }

    @Test
    void testPositionAngleDerivatives() {
        doTestPositionAngleDerivatives(Binary64Field.getInstance());
    }

    @Test
    void testPositionAngleHyperbolicDerivatives() {
        doTestPositionAngleHyperbolicDerivatives(Binary64Field.getInstance());
    }

    @Test
    void testEquatorialRetrograde() {
        doTestEquatorialRetrograde(Binary64Field.getInstance());
    }

    @Test
    void testOutOfRangeV() {
        Assertions.assertThrows(IllegalArgumentException.class, () -> {
            doTestOutOfRangeV(Binary64Field.getInstance());
        });
    }

    @Test
    void testPerfectlyEquatorialConversion() {
        doTestPerfectlyEquatorialConversion(Binary64Field.getInstance());
    }

    @Test
    void testCopyNonKeplerianAcceleration() {
        doTestCopyNonKeplerianAcceleration(Binary64Field.getInstance());
    }

    @Test
    void testIssue674() {
        doTestIssue674(Binary64Field.getInstance());
    }

    @Test
    void testNormalize() {
        doTestNormalize(Binary64Field.getInstance());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void testGetPosition(final boolean withDerivatives) {
        // GIVEN
        final ComplexField field = ComplexField.getInstance();
        final KeplerianOrbit expectedOrbit = createOrbitForTestFromKeplerianOrbit(withDerivatives);
        final FieldKeplerianOrbit<Complex> fieldOrbit = new FieldKeplerianOrbit<>(field, expectedOrbit);
        final Frame frame = FramesFactory.getEME2000();
        final FieldAbsoluteDate<Complex> date = new FieldAbsoluteDate<>(field, expectedOrbit.getDate()).shiftedBy(Complex.I);
        // WHEN
        final FieldVector3D<Complex> position = fieldOrbit.getPosition(date, frame);
        // THEN
        final FieldKeplerianOrbit<Complex> expected = fieldOrbit.shiftedBy(date.durationFrom(expectedOrbit));
        Assertions.assertArrayEquals(expected.getPosition(frame).toVector3D().toArray(), position.toVector3D().toArray(), 1e-7);
    }

    @Test
    void testKeplerianShiftedBy() {
        // GIVEN
        final ComplexField field = ComplexField.getInstance();
        final KeplerianOrbit expectedOrbit = createOrbitForTestFromKeplerianOrbit(false);
        final FieldKeplerianOrbit<Complex> fieldOrbit = new FieldKeplerianOrbit<>(field, expectedOrbit);
        // WHEN
        final FieldKeplerianOrbit<Complex> actualFieldOrbit = fieldOrbit.keplerianShiftedBy(Complex.ONE);
        // THEN
        final FieldKeplerianOrbit<Complex> expected = fieldOrbit.shiftedBy(new TimeOffset(1.));
        Assertions.assertEquals(expected.getMu(), actualFieldOrbit.getMu());
        Assertions.assertEquals(expected.getDate(), actualFieldOrbit.getDate());
        Assertions.assertEquals(expected.getFrame(), actualFieldOrbit.getFrame());
        Assertions.assertEquals(expected.getKeplerianParameters(), actualFieldOrbit.getKeplerianParameters());
    }

    @Test
    void testShiftedBy() {
        // GIVEN
        final ComplexField field = ComplexField.getInstance();
        final KeplerianOrbit expectedOrbit = createOrbitForTestFromKeplerianOrbit(true);
        final FieldKeplerianOrbit<Complex> fieldOrbit = new FieldKeplerianOrbit<>(field, expectedOrbit);
        final double dt = 1;
        // WHEN
        final FieldKeplerianOrbit<Complex> actualFieldOrbit = fieldOrbit.shiftedBy(dt);
        // THEN
        final FieldKeplerianOrbit<Complex> expected = fieldOrbit.shiftedBy(new TimeOffset(dt));
        Assertions.assertEquals(expected.getMu(), actualFieldOrbit.getMu());
        Assertions.assertEquals(expected.getDate(), actualFieldOrbit.getDate());
        Assertions.assertEquals(expected.getFrame(), actualFieldOrbit.getFrame());
        Assertions.assertEquals(expected.getPosition(), actualFieldOrbit.getPosition());
        Assertions.assertEquals(expected.getVelocity(), actualFieldOrbit.getVelocity());
    }

    @Test
    void testWithKeplerianRates() {
        // GIVEN
        final ComplexField field = ComplexField.getInstance();
        final KeplerianOrbit expectedOrbit = createOrbitForTestFromKeplerianOrbit(true);
        final FieldKeplerianOrbit<Complex> fieldOrbit = new FieldKeplerianOrbit<>(field, expectedOrbit);
        // WHEN
        final FieldKeplerianOrbit<Complex> actualFieldOrbit = fieldOrbit.withKeplerianRates();
        // THEN
        Assertions.assertFalse(actualFieldOrbit.hasNonKeplerianRates());
        Assertions.assertEquals(fieldOrbit.getMu(), actualFieldOrbit.getMu());
        Assertions.assertEquals(fieldOrbit.getDate(), actualFieldOrbit.getDate());
        Assertions.assertEquals(fieldOrbit.getFrame(), actualFieldOrbit.getFrame());
        Assertions.assertEquals(fieldOrbit.getPosition(), actualFieldOrbit.getPosition());
    }

    @Test
    void testShiftedByZeroField() {
        // GIVEN
        final Vector3D position = new Vector3D(-29536113.0, 30329259.0, -100125.0);
        final Vector3D velocity = new Vector3D(-2194.0, -2141.0, -8.0);
        final Vector3D acceleration = new Vector3D(1.0, 0.0, 0.0);
        final PVCoordinates pvCoordinates = new PVCoordinates(position, velocity, acceleration);
        final KeplerianOrbit orbit = new KeplerianOrbit(pvCoordinates, FramesFactory.getGCRF(),
                AbsoluteDate.ARBITRARY_EPOCH, mu);
        final FieldKeplerianOrbit<Binary64> expected = new FieldKeplerianOrbit<>(Binary64Field.getInstance(), orbit);
        // WHEN
        final FieldKeplerianOrbit<Binary64> actual = expected.shiftedBy(Binary64.ZERO);
        // THEN
        Assertions.assertEquals(expected.getMu(), actual.getMu());
        Assertions.assertEquals(expected.getDate(), actual.getDate());
        Assertions.assertEquals(expected.getFrame(), actual.getFrame());
        final Binary64[] actualElements = MathArrays.buildArray(Binary64Field.getInstance(), 6);
        final Binary64[] actualRates = actualElements.clone();
        final Binary64[] expectedElements = actualElements.clone();
        final Binary64[] expectedRates = expectedElements.clone();
        final OrbitParamsType orbitType = expected.getType();
        orbitType.mapOrbitToArray(expected, expected.getCachedPositionAngleType(), expectedElements, expectedRates);
        orbitType.mapOrbitToArray(actual, actual.getCachedPositionAngleType(), actualElements, actualRates);
        Assertions.assertArrayEquals(expectedElements, actualElements);
        Assertions.assertArrayEquals(expectedRates, actualRates);
    }

    @Test
    void testShiftedByZeroTimeOffset() {
        // GIVEN
        final Vector3D position = new Vector3D(-29536113.0, 30329259.0, -100125.0);
        final Vector3D velocity = new Vector3D(-2194.0, -2141.0, -8.0);
        final Vector3D acceleration = new Vector3D(1.0, 0.0, 0.0);
        final PVCoordinates pvCoordinates = new PVCoordinates(position, velocity, acceleration);
        final KeplerianOrbit orbit = new KeplerianOrbit(pvCoordinates, FramesFactory.getGCRF(),
                AbsoluteDate.ARBITRARY_EPOCH, mu);
        final FieldKeplerianOrbit<Binary64> expected = new FieldKeplerianOrbit<>(Binary64Field.getInstance(), orbit);
        // WHEN
        final FieldKeplerianOrbit<Binary64> actual = expected.shiftedBy(TimeOffset.ZERO);
        // THEN
        Assertions.assertEquals(expected.getMu(), actual.getMu());
        Assertions.assertEquals(expected.getDate(), actual.getDate());
        Assertions.assertEquals(expected.getFrame(), actual.getFrame());
        final double[] actualElements = new double[6];
        final double[] actualRates = actualElements.clone();
        final double[] expectedElements = new double[6];
        final double[] expectedRates = expectedElements.clone();
        final OrbitParamsType orbitType = expected.getType();
        orbitType.mapOrbitToArray(expected.toOrbit(), expected.getCachedPositionAngleType(), expectedElements, expectedRates);
        orbitType.mapOrbitToArray(actual.toOrbit(), actual.getCachedPositionAngleType(), actualElements, actualRates);
        Assertions.assertArrayEquals(expectedElements, actualElements, 1e-7);
        Assertions.assertArrayEquals(expectedRates, actualRates, 1e-8);
    }

    @Test
    void testFromKeplerianOrbitWithDerivatives() {
        // GIVEN
        final ComplexField field = ComplexField.getInstance();
        final KeplerianOrbit expectedOrbit = createOrbitForTestFromKeplerianOrbit(true);
        // WHEN
        final FieldKeplerianOrbit<Complex> fieldOrbit = new FieldKeplerianOrbit<>(field, expectedOrbit);
        // THEN
        compareFieldOrbitToOrbit(fieldOrbit, expectedOrbit);
    }

    @Test
    void testFromKeplerianOrbitWithoutDerivatives() {
        // GIVEN
        final ComplexField field = ComplexField.getInstance();
        final KeplerianOrbit expectedOrbit = createOrbitForTestFromKeplerianOrbit(false);
        // WHEN
        final FieldKeplerianOrbit<Complex> fieldOrbit = new FieldKeplerianOrbit<>(field, expectedOrbit);
        // THEN
        compareFieldOrbitToOrbit(fieldOrbit, expectedOrbit);
    }

    private KeplerianOrbit createOrbitForTestFromKeplerianOrbit(final boolean withDerivatives) {
        final PositionAngleType positionAngleType = PositionAngleType.TRUE;
        final AbsoluteDate date = AbsoluteDate.ARBITRARY_EPOCH;
        final Frame frame = FramesFactory.getEME2000();
        final double a = 10000.e3;
        final double e = 1e-4;
        final double i = 1;
        final double raan = 3.;
        final double aop = -2;
        final double f = 0.5;
        if (withDerivatives) {
            final double derivative = 0.;
            return new KeplerianOrbit(a, e, i, aop, raan, f, derivative, derivative, derivative, derivative, derivative,
                    derivative, positionAngleType, frame, date, mu);
        } else {
            return new KeplerianOrbit(a, e, i, aop, raan, f, positionAngleType, frame, date, mu);
        }
    }

    private <T extends CalculusFieldElement<T>> void compareFieldOrbitToOrbit(final FieldKeplerianOrbit<T> fieldOrbit,
                                                                              final KeplerianOrbit orbit) {
        Assertions.assertEquals(orbit.getFrame(), fieldOrbit.getFrame());
        Assertions.assertEquals(orbit.getMu(), fieldOrbit.getMu().getReal());
        Assertions.assertEquals(orbit.getDate(), fieldOrbit.getDate().toAbsoluteDate());
        Assertions.assertEquals(orbit.getA(), fieldOrbit.getA().getReal(), 1e-6);
        Assertions.assertEquals(orbit.getE(), fieldOrbit.getE().getReal(), 1e-10);
        final double toleranceAngle = 1e-10;
        Assertions.assertEquals(orbit.getI(), fieldOrbit.getI().getReal(), toleranceAngle);
        Assertions.assertEquals(orbit.getRightAscensionOfAscendingNode(),
                fieldOrbit.getRightAscensionOfAscendingNode().getReal(), toleranceAngle);
        Assertions.assertEquals(orbit.getPeriapsisArgument(), fieldOrbit.getPeriapsisArgument().getReal(), toleranceAngle);
        Assertions.assertEquals(orbit.getTrueAnomaly(), fieldOrbit.getTrueAnomaly().getReal(), toleranceAngle);
        Assertions.assertEquals(orbit.hasNonKeplerianAcceleration(), fieldOrbit.hasNonKeplerianAcceleration());
        Assertions.assertEquals(orbit.getADot(), fieldOrbit.getADot().getReal());
        Assertions.assertEquals(orbit.getEDot(), fieldOrbit.getEDot().getReal());
        Assertions.assertEquals(orbit.getIDot(), fieldOrbit.getIDot().getReal());
        Assertions.assertEquals(orbit.getRightAscensionOfAscendingNodeDot(),
                fieldOrbit.getRightAscensionOfAscendingNodeDot().getReal());
        Assertions.assertEquals(orbit.getPeriapsisArgumentDot(), fieldOrbit.getPeriapsisArgumentDot().getReal());
        Assertions.assertEquals(orbit.getTrueAnomalyDot(), fieldOrbit.getTrueAnomalyDot().getReal());
    }

    @ParameterizedTest
    @EnumSource(PositionAngleType.class)
    void testGetAnomaly(final PositionAngleType positionAngleType) {
        // GIVEN
        final double a = 1;
        final double e = 0.1;
        final double expectedAnomaly = 0.5;
        final double expectedRate = -0.2;
        final Binary64Field field = Binary64Field.getInstance();
        // WHEN & THEN
        for (final PositionAngleType inputPositionAngleType: PositionAngleType.values()) {
            final KeplerianParameters elements = new KeplerianParameters(a, e, 0, 0, 0, expectedAnomaly, inputPositionAngleType);
            final KeplerianOrbit keplerianOrbit = new KeplerianOrbit(elements, 0., 0., 0., 0., 0., expectedRate, positionAngleType,
                    FramesFactory.getGCRF(), AbsoluteDate.ARBITRARY_EPOCH, mu);
            final FieldKeplerianOrbit<Binary64> fieldOrbit = new FieldKeplerianOrbit<>(field, keplerianOrbit);
            Assertions.assertEquals(expectedAnomaly, fieldOrbit.getAnomaly(inputPositionAngleType).getReal(), 1e-12);
            Assertions.assertEquals(expectedRate, fieldOrbit.getAnomalyDot(inputPositionAngleType).getReal(), 1e-10);
        }
    }

    @Test
    void testCoverageCachedPositionAngleTypeWithRates() {
        // GIVEN
        final double semiMajorAxis = 1e4;
        final double eccentricity = 0.;
        final double expectedAnomaly = 0.;
        final double expectedAnomalyDot = 0.;
        final AbsoluteDate date = AbsoluteDate.ARBITRARY_EPOCH;
        final Binary64Field field = Binary64Field.getInstance();
        final Binary64 zero = field.getZero();
        // WHEN & THEN
        for (final PositionAngleType inputPositionAngleType: PositionAngleType.values()) {
            for (final PositionAngleType cachedPositionAngleType: PositionAngleType.values()) {
                final FieldKeplerianParameters<Binary64> fieldElements = new FieldKeplerianParameters<>(zero.newInstance(semiMajorAxis),
                        zero.newInstance(eccentricity), zero, zero, zero,
                        zero.newInstance(expectedAnomaly), inputPositionAngleType);
                final FieldKeplerianOrbit<Binary64> fieldOrbit = new FieldKeplerianOrbit<>(
                        fieldElements, zero, zero, zero, zero, zero,
                        zero.newInstance(expectedAnomalyDot), cachedPositionAngleType,
                        FramesFactory.getGCRF(), new FieldAbsoluteDate<>(field, date), zero.newInstance(mu));
                Assertions.assertEquals(cachedPositionAngleType, fieldOrbit.getCachedPositionAngleType());
                Assertions.assertEquals(expectedAnomaly, fieldOrbit.getTrueAnomaly().getReal());
                Assertions.assertEquals(expectedAnomaly, fieldOrbit.getEccentricAnomaly().getReal());
                Assertions.assertEquals(expectedAnomaly, fieldOrbit.getMeanAnomaly().getReal());
                Assertions.assertEquals(expectedAnomalyDot, fieldOrbit.getTrueAnomalyDot().getReal());
                Assertions.assertEquals(expectedAnomalyDot, fieldOrbit.getEccentricAnomalyDot().getReal());
                Assertions.assertEquals(expectedAnomalyDot, fieldOrbit.getMeanAnomalyDot().getReal());
            }
        }
    }

    @Test
    void testGetAnomalyVersusDouble() {
        // GIVEN
        final double semiMajorAxis = 1e6;
        final double eccentricity = 1e-2;
        final double expectedAnomaly = 3.;
        // WHE & THEN
        compareAnomalies(semiMajorAxis, eccentricity, expectedAnomaly);
    }

    @Test
    void testGetAnomalyVersusDoubleHyperbolic() {
        // GIVEN
        final double semiMajorAxis = -1e6;
        final double eccentricity = 1.5;
        final double expectedAnomaly = 1.;
        // WHEN & THEN
        compareAnomalies(semiMajorAxis, eccentricity, expectedAnomaly);
    }

    private void compareAnomalies(final double semiMajorAxis, final double eccentricity, final double anomaly) {
        final AbsoluteDate date = AbsoluteDate.ARBITRARY_EPOCH;
        final Binary64Field field = Binary64Field.getInstance();
        final Binary64 zero = field.getZero();
        final double tolerance = 1e-10;
        for (final PositionAngleType inputPositionAngleType: PositionAngleType.values()) {
            for (final PositionAngleType cachedPositionAngleType: PositionAngleType.values()) {
                final FieldKeplerianParameters<Binary64> fieldElements = new FieldKeplerianParameters<>(zero.newInstance(semiMajorAxis),
                        zero.newInstance(eccentricity), zero, zero, zero,
                        zero.newInstance(anomaly), inputPositionAngleType);
                final FieldKeplerianOrbit<Binary64> fieldOrbit = new FieldKeplerianOrbit<>(fieldElements.withPositionAngleType(cachedPositionAngleType),
                        FramesFactory.getGCRF(), new FieldAbsoluteDate<>(field, date), zero.newInstance(mu));
                final KeplerianOrbit keplerianOrbit = fieldOrbit.toOrbit();
                Assertions.assertEquals(keplerianOrbit.getTrueAnomaly(), fieldOrbit.getTrueAnomaly().getReal(),
                        tolerance);
                Assertions.assertEquals(keplerianOrbit.getEccentricAnomaly(), fieldOrbit.getEccentricAnomaly().getReal(),
                        tolerance);
                Assertions.assertEquals(keplerianOrbit.getMeanAnomaly(), fieldOrbit.getMeanAnomaly().getReal(),
                        tolerance);
            }
        }
    }

    @Test
    void testGetAnomalyDotVersusDoubleHyperbolic() {
        final double semiMajorAxis = -1e6;
        final double eccentricity = 1.5;
        final double anomaly = 1.;
        final double anomalyDot = 0.1;
        final AbsoluteDate date = AbsoluteDate.ARBITRARY_EPOCH;
        final Binary64Field field = Binary64Field.getInstance();
        final Binary64 zero = field.getZero();
        final double tolerance = 1e-10;
        for (final PositionAngleType inputPositionAngleType: PositionAngleType.values()) {
            for (final PositionAngleType cachedPositionAngleType: PositionAngleType.values()) {
                final FieldKeplerianParameters<Binary64> fieldElements = new FieldKeplerianParameters<>(zero.newInstance(semiMajorAxis),
                        zero.newInstance(eccentricity), zero, zero, zero, zero.newInstance(anomaly), inputPositionAngleType);
                final FieldKeplerianOrbit<Binary64> fieldOrbit = new FieldKeplerianOrbit<>(
                        fieldElements, zero, zero, zero, zero, zero, zero.newInstance(anomalyDot), cachedPositionAngleType,
                        FramesFactory.getGCRF(), new FieldAbsoluteDate<>(field, date), zero.newInstance(mu));
                final KeplerianOrbit keplerianOrbit = fieldOrbit.toOrbit();
                Assertions.assertEquals(keplerianOrbit.getTrueAnomaly(), fieldOrbit.getTrueAnomaly().getReal(),
                        tolerance);
                Assertions.assertEquals(keplerianOrbit.getEccentricAnomaly(), fieldOrbit.getEccentricAnomaly().getReal(),
                        tolerance);
                Assertions.assertEquals(keplerianOrbit.getMeanAnomaly(), fieldOrbit.getMeanAnomaly().getReal(),
                        tolerance);
            }
        }
    }

    private <T extends CalculusFieldElement<T>> void doTestKeplerianToKeplerian(final Field<T> field) {

        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);
        T a=        field.getZero().add(24464560.0);

        T e=        field.getZero().add(0.7311);
        T i=        field.getZero().add(0.122138);
        T pa=       field.getZero().add(3.10686);
        T raan=     field.getZero().add(1.00681);
        T anomaly=  field.getZero().add(0.048363);
        //

        // elliptic orbit
        FieldKeplerianOrbit<T> kep =
            new FieldKeplerianOrbit<>(a, e, i, pa, raan, anomaly, PositionAngleType.MEAN,
                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));

        FieldVector3D<T> pos = kep.getPosition();

        FieldVector3D<T> vit = kep.getVelocity();

        FieldKeplerianOrbit<T> param = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(pos, vit),
                                                                 FramesFactory.getEME2000(), date, field.getZero().add(mu));

        Assertions.assertEquals(param.getA().getReal(), kep.getA().getReal(), kep.getA().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(param.getE().getReal(), kep.getE().getReal(), kep.getE().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(param.getI(), kep.getI()).getReal(), kep.getI().getReal(), kep.getI().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(param.getPeriapsisArgument(), kep.getPeriapsisArgument()).getReal(), kep.getPeriapsisArgument().getReal(), kep.getPeriapsisArgument().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(param.getRightAscensionOfAscendingNode(), kep.getRightAscensionOfAscendingNode()).getReal(), kep.getRightAscensionOfAscendingNode().getReal(), kep.getRightAscensionOfAscendingNode().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(param.getMeanAnomaly(), kep.getMeanAnomaly()).getReal(), kep.getMeanAnomaly().getReal(), kep.getMeanAnomaly().abs().multiply(Utils.epsilonTest).getReal());



        // circular orbit
        T aC=        field.getZero().add(24464560.0);

        T eC=        field.getZero().add(0.0);
        T iC=        field.getZero().add(0.122138);
        T paC=       field.getZero().add(3.10686);
        T raanC=     field.getZero().add(1.00681);
        T anomalyC=  field.getZero().add(0.048363);


        FieldKeplerianOrbit<T> kepCir =
            new FieldKeplerianOrbit<>(aC, eC, iC, paC, raanC, anomalyC, PositionAngleType.MEAN,
                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));

        FieldVector3D<T> posCir = kepCir.getPosition();
        FieldVector3D<T> vitCir = kepCir.getVelocity();

        FieldKeplerianOrbit<T> paramCir = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(posCir, vitCir),
                                                                    FramesFactory.getEME2000(), date, field.getZero().add(mu));
        Assertions.assertEquals(paramCir.getA().getReal(), kepCir.getA().getReal(), kep.getA().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(paramCir.getE().getReal(), kepCir.getE().getReal(), kep.getE().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(paramCir.getI(), kepCir.getI()).getReal(), kepCir.getI().getReal(), kep.getI().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(paramCir.getLM(), kepCir.getLM()).getReal(), kepCir.getLM().getReal(), kep.getLM().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(paramCir.getLE(), kepCir.getLE()).getReal(), kepCir.getLE().getReal(), kep.getLM().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(paramCir.getLv(), kepCir.getLv()).getReal(), kepCir.getLv().getReal(), kep.getLv().abs().multiply(Utils.epsilonTest).getReal());

        // hyperbolic orbit
        T aH=        field.getZero().add(-24464560.0);

        T eH=        field.getZero().add(1.7311);
        T iH=        field.getZero().add(0.122138);
        T paH=       field.getZero().add(3.10686);
        T raanH=     field.getZero().add(1.00681);
        T anomalyH=  field.getZero().add(0.048363);



        FieldKeplerianOrbit<T> kepHyp =
            new FieldKeplerianOrbit<>(aH, eH, iH, paH, raanH,
                                      anomalyH, PositionAngleType.MEAN,
                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));

        FieldVector3D<T> posHyp = kepHyp.getPosition();

        FieldVector3D<T> vitHyp = kepHyp.getVelocity();

        FieldKeplerianOrbit<T> paramHyp = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(posHyp, vitHyp),
                                                                    FramesFactory.getEME2000(), date, field.getZero().add(mu));

        Assertions.assertEquals(paramHyp.getA().getReal(), kepHyp.getA().getReal(), kepHyp.getA().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(paramHyp.getE().getReal(), kepHyp.getE().getReal(), kepHyp.getE().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(paramHyp.getI(), kepHyp.getI()).getReal(), kepHyp.getI().getReal(), kepHyp.getI().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(paramHyp.getPeriapsisArgument(), kepHyp.getPeriapsisArgument()).getReal(), kepHyp.getPeriapsisArgument().getReal(), kepHyp.getPeriapsisArgument().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(paramHyp.getRightAscensionOfAscendingNode(), kepHyp.getRightAscensionOfAscendingNode()).getReal(), kepHyp.getRightAscensionOfAscendingNode().getReal(), kepHyp.getRightAscensionOfAscendingNode().abs().multiply(Utils.epsilonTest).getReal());
        Assertions.assertEquals(MathUtils.normalizeAngle(paramHyp.getMeanAnomaly(), kepHyp.getMeanAnomaly()).getReal(), kepHyp.getMeanAnomaly().getReal(), kepHyp.getMeanAnomaly().abs().multiply(Utils.epsilonTest).getReal());
    }

    private <T extends CalculusFieldElement<T>> void doTestKeplerianToCartesian(final Field<T> field) {

        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);

        T a=        field.getZero().add(24464560.0);
        T e=        field.getZero().add(0.7311);
        T i=        field.getZero().add(0.122138);
        T pa=       field.getZero().add(3.10686);
        T raan=     field.getZero().add(1.00681);
        T anomaly=  field.getZero().add(0.048363);

        // elliptic orbit
        FieldKeplerianOrbit<T> kep =
            new FieldKeplerianOrbit<>(a, e, i, pa, raan, anomaly, PositionAngleType.MEAN,
                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));

        FieldVector3D<T> pos = kep.getPosition();
        FieldVector3D<T> vit = kep.getVelocity();
        Assertions.assertEquals(-0.107622532467967e+07, pos.getX().getReal(), Utils.epsilonTest * FastMath.abs(pos.getX().getReal()));
        Assertions.assertEquals(-0.676589636432773e+07, pos.getY().getReal(), Utils.epsilonTest * FastMath.abs(pos.getY().getReal()));
        Assertions.assertEquals(-0.332308783350379e+06, pos.getZ().getReal(), Utils.epsilonTest * FastMath.abs(pos.getZ().getReal()));

        Assertions.assertEquals( 0.935685775154103e+04, vit.getX().getReal(), Utils.epsilonTest * FastMath.abs(vit.getX().getReal()));
        Assertions.assertEquals(-0.331234775037644e+04, vit.getY().getReal(), Utils.epsilonTest * FastMath.abs(vit.getY().getReal()));
        Assertions.assertEquals(-0.118801577532701e+04, vit.getZ().getReal(), Utils.epsilonTest * FastMath.abs(vit.getZ().getReal()));
    }

    private <T extends CalculusFieldElement<T>> void doTestKeplerianToEquinoctial(final Field<T> field) {
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);
        T a=        field.getZero().add(24464560.0);

        T e=        field.getZero().add(0.7311);
        T i=        field.getZero().add(0.122138);
        T pa=       field.getZero().add(3.10686);
        T raan=     field.getZero().add(1.00681);
        T anomaly=  field.getZero().add(0.048363);

        // elliptic orbit
        FieldKeplerianOrbit<T> kep =
            new FieldKeplerianOrbit<>(a, e, i, pa, raan, anomaly, PositionAngleType.MEAN,
                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));

        Assertions.assertEquals(24464560.0, kep.getA().getReal(), Utils.epsilonTest * kep.getA().getReal());
        Assertions.assertEquals(-0.412036802887626, kep.getEquinoctialEx().getReal(), Utils.epsilonE * FastMath.abs(kep.getE().getReal()));
        Assertions.assertEquals(-0.603931190671706, kep.getEquinoctialEy().getReal(), Utils.epsilonE * FastMath.abs(kep.getE().getReal()));
        Assertions.assertEquals(MathUtils.normalizeAngle(2*FastMath.asin(FastMath.sqrt((FastMath.pow(0.652494417368829e-01, 2)+FastMath.pow(0.103158450084864, 2))/4.)), kep.getI().getReal()), kep.getI().getReal(), Utils.epsilonAngle * FastMath.abs(kep.getI().getReal()));
        Assertions.assertEquals(MathUtils.normalizeAngle(0.416203300000000e+01, kep.getLM().getReal()), kep.getLM().getReal(), Utils.epsilonAngle * FastMath.abs(kep.getLM().getReal()));

    }

    private <T extends CalculusFieldElement<T>> void doTestAnomaly(final Field<T> field) {
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);
        FieldVector3D<T> position = new FieldVector3D<>(field.getZero().add(7.0e6), field.getZero().add(1.0e6), field.getZero().add(4.0e6));
        FieldVector3D<T> velocity = new FieldVector3D<>(field.getZero().add(-500.0), field.getZero().add(8000.0), field.getZero().add(1000.0));
        FieldKeplerianOrbit<T> p = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(position, velocity),
                                                             FramesFactory.getEME2000(), date, field.getZero().add(mu));

        // elliptic orbit
        T e = p.getE();
        T eRatio = (e.multiply(-1).add(1)).divide(e.add(1)).sqrt();

        T v = field.getZero().add(1.1);
        // formulations for elliptic case
        T E = v.divide(2).tan().multiply(eRatio).atan().multiply(2);
        T M = E.sin().multiply(e).multiply(-1).add(E);

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), v , PositionAngleType.TRUE,
                                      p.getFrame(), p.getDate(), p.getMu());

        Assertions.assertEquals(p.getTrueAnomaly().getReal(), v.getReal(), Utils.epsilonAngle * FastMath.abs(v.getReal()));
        Assertions.assertEquals(p.getEccentricAnomaly().getReal(), E.getReal(), Utils.epsilonAngle * FastMath.abs(E.getReal()));
        Assertions.assertEquals(p.getMeanAnomaly().getReal(), M.getReal(), Utils.epsilonAngle * FastMath.abs(M.getReal()));

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), field.getZero() , PositionAngleType.TRUE,
                                      p.getFrame(), p.getDate(), p.getMu());

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), E , PositionAngleType.ECCENTRIC,
                                      p.getFrame(), p.getDate(), p.getMu());

        Assertions.assertEquals(p.getTrueAnomaly().getReal(), v.getReal(), Utils.epsilonAngle * FastMath.abs(v.getReal()));
        Assertions.assertEquals(p.getEccentricAnomaly().getReal(), E.getReal(), Utils.epsilonAngle * FastMath.abs(E.getReal()));
        Assertions.assertEquals(p.getMeanAnomaly().getReal(), M.getReal(), Utils.epsilonAngle * FastMath.abs(M.getReal()));

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), field.getZero() , PositionAngleType.TRUE,
                                      p.getFrame(), p.getDate(), p.getMu());

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), M, PositionAngleType.MEAN,
                                      p.getFrame(), p.getDate(), p.getMu());
        Assertions.assertEquals(p.getTrueAnomaly().getReal(), v.getReal(), Utils.epsilonAngle * FastMath.abs(v.getReal()));
        Assertions.assertEquals(p.getEccentricAnomaly().getReal(), E.getReal(), Utils.epsilonAngle * FastMath.abs(E.getReal()));
        Assertions.assertEquals(p.getMeanAnomaly().getReal(), M.getReal(), Utils.epsilonAngle * FastMath.abs(M.getReal()));

        // circular orbit
        p = new FieldKeplerianOrbit<>(p.getA(), field.getZero(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), p.getLv() , PositionAngleType.TRUE,
                                      p.getFrame(), p.getDate(), p.getMu());

        E = v;
        M = E;

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), v , PositionAngleType.TRUE,
                                      p.getFrame(), p.getDate(), p.getMu());
        Assertions.assertEquals(p.getTrueAnomaly().getReal(), v.getReal(), Utils.epsilonAngle * FastMath.abs(v.getReal()));
        Assertions.assertEquals(p.getEccentricAnomaly().getReal(), E.getReal(), Utils.epsilonAngle * FastMath.abs(E.getReal()));
        Assertions.assertEquals(p.getMeanAnomaly().getReal(), M.getReal(), Utils.epsilonAngle * FastMath.abs(M.getReal()));

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), field.getZero() , PositionAngleType.TRUE,
                                      p.getFrame(), p.getDate(), p.getMu());

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), E , PositionAngleType.ECCENTRIC, p.getFrame(), p.getDate(), p.getMu());
        Assertions.assertEquals(p.getTrueAnomaly().getReal(), v.getReal(), Utils.epsilonAngle * FastMath.abs(v.getReal()));
        Assertions.assertEquals(p.getEccentricAnomaly().getReal(), E.getReal(), Utils.epsilonAngle * FastMath.abs(E.getReal()));
        Assertions.assertEquals(p.getMeanAnomaly().getReal(), M.getReal(), Utils.epsilonAngle * FastMath.abs(M.getReal()));

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), field.getZero() , PositionAngleType.TRUE,
                                      p.getFrame(), p.getDate(), p.getMu());

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), M, PositionAngleType.MEAN,
                                      p.getFrame(), p.getDate(), p.getMu());

        Assertions.assertEquals(p.getTrueAnomaly().getReal(), v.getReal(), Utils.epsilonAngle * FastMath.abs(v.getReal()));
        Assertions.assertEquals(p.getEccentricAnomaly().getReal(), E.getReal(), Utils.epsilonAngle * FastMath.abs(E.getReal()));
        Assertions.assertEquals(p.getMeanAnomaly().getReal(), M.getReal(), Utils.epsilonAngle * FastMath.abs(M.getReal()));

    }

    private <T extends CalculusFieldElement<T>> void doTestPositionVelocityNorms(final Field<T> field) {
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);
        T aa=       field.getZero().add(24464560.0);
        T ee=       field.getZero().add(0.7311);
        T i=        field.getZero().add(2.1);
        T pa=       field.getZero().add(3.10686);
        T raan=     field.getZero().add(1.00681);
        T anomaly=  field.getZero().add(0.67);

        // elliptic orbit
        FieldKeplerianOrbit<T> p =
            new FieldKeplerianOrbit<>(aa, ee, i, pa, raan, anomaly, PositionAngleType.MEAN,
                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));



        T e       = p.getE();
        T v       = p.getTrueAnomaly();
        T ksi     = v.cos().multiply(e).add(1);
        T nu      = v.sin().multiply(e);
        T epsilon = e.multiply(-1).add(1).multiply(e.add(1)).sqrt();

        T a  = p.getA();
        T na = a.reciprocal().multiply(mu).sqrt();

        // validation of: r = a .(1 - e2) / (1 + e.cos(v))
        Assertions.assertEquals(a.getReal() * epsilon.getReal() * epsilon.getReal() / ksi.getReal(),
                            p.getPosition().getNorm().getReal(),
                            Utils.epsilonTest * FastMath.abs(p.getPosition().getNorm().getReal()));

        // validation of: V = sqrt(mu.(1+2e.cos(v)+e2)/a.(1-e2) )
        Assertions.assertEquals(na.getReal() * FastMath.sqrt(ksi.getReal() * ksi.getReal() + nu.getReal() * nu.getReal()) / epsilon.getReal(),
                            p.getVelocity().getNorm().getReal(),
                            Utils.epsilonTest * FastMath.abs(p.getVelocity().getNorm().getReal()));


        //  circular and equatorial orbit
        FieldKeplerianOrbit<T> pCirEqua =
            new FieldKeplerianOrbit<>(field.getZero().add(24464560.0), field.getZero().add(0.1e-10), field.getZero().add(0.1e-8), field.getZero().add(3.10686), field.getZero().add(1.00681),
                                      field.getZero().add(0.67), PositionAngleType.TRUE,
                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));

        e       = pCirEqua.getE();
        v       = pCirEqua.getTrueAnomaly();
        ksi     = v.cos().multiply(e).add(1);
        nu      = v.sin().multiply(e);
        epsilon = e.multiply(-1).add(1).multiply(e.add(1)).sqrt();

        a  = pCirEqua.getA();
        na = a.reciprocal().multiply(mu).sqrt();

        // validation of: r = a .(1 - e2) / (1 + e.cos(v))
        Assertions.assertEquals(a.getReal() * epsilon.getReal() * epsilon.getReal() / ksi.getReal(),
                            pCirEqua.getPosition().getNorm().getReal(),
                            Utils.epsilonTest * FastMath.abs(pCirEqua.getPosition().getNorm().getReal()));

        // validation of: V = sqrt(mu.(1+2e.cos(v)+e2)/a.(1-e2) )
        Assertions.assertEquals(na.getReal() * FastMath.sqrt(ksi.getReal() * ksi.getReal() + nu.getReal() * nu.getReal()) / epsilon.getReal(),
                            pCirEqua.getVelocity().getNorm().getReal(),
                            Utils.epsilonTest * FastMath.abs(pCirEqua.getVelocity().getNorm().getReal()));
    }

    private <T extends CalculusFieldElement<T>> void doTestGeometry(final Field<T> field) {
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);
        // elliptic and non equatorial orbit
        FieldKeplerianOrbit<T> p =
            new FieldKeplerianOrbit<>(field.getZero().add(24464560.0), field.getZero().add(0.7311), field.getZero().add(2.1), field.getZero().add(3.10686), field.getZero().add(1.00681),
                                      field.getZero().add(0.67), PositionAngleType.TRUE,
                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));

        FieldVector3D<T> position = p.getPosition();
        FieldVector3D<T> velocity = p.getVelocity();
        FieldVector3D<T> momentum = p.getPVCoordinates().getMomentum().normalize();

        T apoapsisRadius  = p.getA().multiply(p.getE().add(1));
        T periapsisRadius = p.getA().multiply(p.getE().multiply(-1).add(1));

        for (T lv = field.getZero(); lv.getReal() <= field.getZero().add(2 * FastMath.PI).getReal(); lv =lv.add(2 * FastMath.PI/100.)) {
            p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                          p.getRightAscensionOfAscendingNode(), lv , PositionAngleType.TRUE,
                                          p.getFrame(), p.getDate(), p.getMu());
            position = p.getPosition();


            // test if the norm of the position is in the range [periapsis radius, apoapsis radius]


            Assertions.assertTrue((position.getNorm().getReal() - apoapsisRadius.getReal())  <= (  apoapsisRadius.getReal() * Utils.epsilonTest));
            Assertions.assertTrue((position.getNorm().getReal() - periapsisRadius.getReal()) >= (- periapsisRadius.getReal() * Utils.epsilonTest));

            position = position.normalize();
            velocity = p.getVelocity();
            velocity = velocity.normalize();

            // at this stage of computation, all the vectors (position, velocity and momemtum) are normalized here

            // test of orthogonality between position and momentum
            Assertions.assertTrue(FastMath.abs(FieldVector3D.dotProduct(position, momentum).getReal()) < Utils.epsilonTest);
            // test of orthogonality between velocity and momentum
            Assertions.assertTrue(FastMath.abs(FieldVector3D.dotProduct(velocity, momentum).getReal()) < Utils.epsilonTest);

        }

        // apsides
        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), field.getZero(), PositionAngleType.TRUE, p.getFrame(), p.getDate(), p.getMu());
        Assertions.assertEquals(p.getPosition().getNorm().getReal(), periapsisRadius.getReal(), periapsisRadius.getReal() * Utils.epsilonTest);

        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), field.getZero().add(FastMath.PI) , PositionAngleType.TRUE, p.getFrame(), p.getDate(), p.getMu());
        Assertions.assertEquals(p.getPosition().getNorm().getReal(), apoapsisRadius.getReal(), apoapsisRadius.getReal() * Utils.epsilonTest);

        // nodes
        // descending node
        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), field.getZero().add(FastMath.PI).subtract(p.getPeriapsisArgument()) , PositionAngleType.TRUE,
                                      p.getFrame(), p.getDate(), p.getMu());

        Assertions.assertTrue(FastMath.abs(p.getPosition().getZ().getReal()) < p.getPosition().getNorm().getReal() * Utils.epsilonTest);

        Assertions.assertTrue(p.getVelocity().getZ().getReal() < 0);

        // ascending node
        p = new FieldKeplerianOrbit<>(p.getA(), p.getE(), p.getI(), p.getPeriapsisArgument(),
                                      p.getRightAscensionOfAscendingNode(), field.getZero().add(2.0 * FastMath.PI - p.getPeriapsisArgument().getReal()) , PositionAngleType.TRUE,
                                      p.getFrame(), p.getDate(), p.getMu());
        Assertions.assertTrue(FastMath.abs(p.getPosition().getZ().getReal()) < p.getPosition().getNorm().getReal() * Utils.epsilonTest);
        Assertions.assertTrue(p.getVelocity().getZ().getReal() > 0);

        //  circular and equatorial orbit
        FieldKeplerianOrbit<T> pCirEqua =
            new FieldKeplerianOrbit<>(field.getZero().add(24464560.0),
                                      field.getZero().add(0.1e-10),
                                      field.getZero().add(0.1e-8),
                                      field.getZero().add(3.10686),
                                      field.getZero().add(1.00681),
                                      field.getZero().add(0.67),
                                      PositionAngleType.TRUE,
                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));

        position = pCirEqua.getPosition();
        velocity = pCirEqua.getVelocity();
        momentum = FieldVector3D.crossProduct(position, velocity).normalize();

        apoapsisRadius  = pCirEqua.getA().multiply(pCirEqua.getE().add(1));
        periapsisRadius = pCirEqua.getA().multiply(pCirEqua.getE().multiply(-1).add(1));

        // test if apoapsis equals periapsis
        Assertions.assertEquals(periapsisRadius.getReal(), apoapsisRadius.getReal(), 1.e+4 * Utils.epsilonTest * apoapsisRadius.getReal());
//TESTED UNTIL HERE


       for (T lv = field.getZero(); lv.getReal() <= 2 * FastMath.PI; lv = lv.add(2*FastMath.PI/100.)) {

           pCirEqua = new FieldKeplerianOrbit<>(pCirEqua.getA(), pCirEqua.getE(), pCirEqua.getI(), pCirEqua.getPeriapsisArgument(),
                                                pCirEqua.getRightAscensionOfAscendingNode(), lv, PositionAngleType.TRUE,
                                                pCirEqua.getFrame(), pCirEqua.getDate(), pCirEqua.getMu());
            position = pCirEqua.getPosition();

            // test if the norm pf the position is in the range [periapsis radius, apoapsis radius]
            // Warning: these tests are without absolute value by choice
            Assertions.assertTrue((position.getNorm().getReal() - apoapsisRadius.getReal())  <= (  apoapsisRadius.getReal() * Utils.epsilonTest));
            Assertions.assertTrue((position.getNorm().getReal() - periapsisRadius.getReal()) >= (- periapsisRadius.getReal() * Utils.epsilonTest));

            position = position.normalize();
            velocity = pCirEqua.getVelocity();
            velocity = velocity.normalize();

            // at this stage of computation, all the vectors (position, velocity and momemtum) are normalized here

            // test of orthogonality between position and momentum
          Assertions.assertTrue(FastMath.abs(FieldVector3D.dotProduct(position, momentum).getReal()) < Utils.epsilonTest);
            // test of orthogonality between velocity and momentum
            Assertions.assertTrue(FastMath.abs(FieldVector3D.dotProduct(velocity, momentum).getReal()) < Utils.epsilonTest);
        }
    }

    private <T extends CalculusFieldElement<T>> void doTestSymmetry(final Field<T> field) {
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);
        // elliptic and non equatorial orbit
        FieldVector3D<T> position = new FieldVector3D<>(field.getZero().add(-4947831.), field.getZero().add(-3765382.), field.getZero().add(-3708221.));
        FieldVector3D<T> velocity = new FieldVector3D<>(field.getZero().add(-2079.), field.getZero().add(5291.), field.getZero().add(-7842.));

        FieldKeplerianOrbit<T> p = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(position, velocity),
                                                             FramesFactory.getEME2000(), date, field.getZero().add(mu));
        FieldVector3D<T> positionOffset = p.getPosition().subtract(position);
        FieldVector3D<T> velocityOffset = p.getVelocity().subtract(velocity);

       Assertions.assertEquals(0, positionOffset.getNorm().getReal(), 2.9e-9);
       Assertions.assertEquals(0, velocityOffset.getNorm().getReal(), 1.0e-15);

        // circular and equatorial orbit
        position = new FieldVector3D<>(field.getZero().add(1742382.), field.getZero().add(-2.440243e7), field.getZero().add(-0.014517));
        velocity = new FieldVector3D<>(field.getZero().add(4026.2), field.getZero().add(287.479), field.getZero().add(-3.e-6));


        p = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(position, velocity),
                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));
        positionOffset = p.getPosition().subtract(position);
        velocityOffset = p.getVelocity().subtract(velocity);

       Assertions.assertEquals(0, positionOffset.getNorm().getReal(), 4.8e-9);
       Assertions.assertEquals(0, velocityOffset.getNorm().getReal(), 1.0e-15);

    }

    private <T extends CalculusFieldElement<T>> void doTestNonInertialFrame(final Field<T> field) throws IllegalArgumentException {
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);
        FieldVector3D<T> position = new FieldVector3D<>(field.getZero().add(-4947831.), field.getZero().add(-3765382.), field.getZero().add(-3708221.));
        FieldVector3D<T> velocity = new FieldVector3D<>(field.getZero().add(-2079.), field.getZero().add(5291.), field.getZero().add(-7842.));
        FieldPVCoordinates<T> pvCoordinates = new FieldPVCoordinates<>( position, velocity);
        new FieldKeplerianOrbit<>(pvCoordinates,
                           new Frame(FramesFactory.getEME2000(), Transform.IDENTITY, "non-inertial", false),
                           date, field.getZero().add(mu));
    }

    private <T extends CalculusFieldElement<T>> void doTestPeriod(final Field<T> field) {
        FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(field.getZero().add(7654321.0), field.getZero().add(0.1), field.getZero().add(0.2), field.getZero(), field.getZero(), field.getZero(),
                                                                 PositionAngleType.TRUE,
                                                                 FramesFactory.getEME2000(), new FieldAbsoluteDate<>(field),
                                                                 field.getZero().add(mu));
        Assertions.assertEquals(6664.5521723383589487, orbit.getKeplerianPeriod().getReal(), 1.0e-12);
        Assertions.assertEquals(0.00094277682051291315229, orbit.getKeplerianMeanMotion().getReal(), 1.0e-16);
    }

    private <T extends CalculusFieldElement<T>> void doTestHyperbola1(final Field<T> field) {
        T zero = field.getZero();
        FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(zero.add(-10000000.0), zero.add(2.5), zero.add(0.3),
                                                                 zero, zero, zero,
                                                                 PositionAngleType.TRUE,
                                                                 FramesFactory.getEME2000(), new FieldAbsoluteDate<>(field),
                                                                 field.getZero().add(mu));
        FieldVector3D<T> periapsisP  = orbit.getPosition();
        FieldVector3D<T> u = periapsisP.normalize();
        FieldVector3D<T> focus1 = new FieldVector3D<>(zero, zero, zero);
        FieldVector3D<T> focus2 = new FieldVector3D<>(orbit.getA().multiply(-2).multiply(orbit.getE()), u);
        for (T dt = zero.add(-5000); dt.getReal() < 5000; dt = dt.add(60)) {
            FieldPVCoordinates<T> pv = orbit.shiftedBy(dt).getPVCoordinates();
            T d1 = FieldVector3D.distance(pv.getPosition(), focus1);
            T d2 = FieldVector3D.distance(pv.getPosition(), focus2);
            Assertions.assertEquals(orbit.getA().multiply(-2).getReal(), d1.subtract(d2).abs().getReal(), 1.0e-6);
            FieldKeplerianOrbit<T> rebuilt =
                            new FieldKeplerianOrbit<>(pv, orbit.getFrame(), orbit.getDate().shiftedBy(dt), field.getZero().add(mu));
            Assertions.assertEquals(-10000000.0, rebuilt.getA().getReal(), 1.0e-6);
            Assertions.assertEquals(2.5, rebuilt.getE().getReal(), 1.0e-13);
        }
    }

    private <T extends CalculusFieldElement<T>> void doTestHyperbola2(final Field<T> field) {
        T zero = field.getZero();
        FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(zero.add(-10000000.0), zero.add(1.2), zero.add(0.3),
                                                                 zero, zero, zero.add(-1.75),
                                                                 PositionAngleType.MEAN,
                                                                 FramesFactory.getEME2000(), new FieldAbsoluteDate<>(field),
                                                                 field.getZero().add(mu));
        FieldVector3D<T> periapsisP  = new FieldKeplerianOrbit<>(orbit.getA(), orbit.getE(), orbit.getI(),
                                                               orbit.getPeriapsisArgument(), orbit.getRightAscensionOfAscendingNode(),
                                                               zero, PositionAngleType.TRUE, orbit.getFrame(),
                                                               orbit.getDate(), orbit.getMu()).getPosition();
        FieldVector3D<T> u = periapsisP.normalize();
        FieldVector3D<T> focus1 = new FieldVector3D<>(zero, zero, zero);
        FieldVector3D<T> focus2 = new FieldVector3D<>(orbit.getA().multiply(-2).multiply(orbit.getE()), u);
        for (T dt = zero.add(-5000); dt.getReal() < 5000; dt = dt.add(60)) {
            FieldPVCoordinates<T> pv = orbit.shiftedBy(dt).getPVCoordinates();
            T d1 = FieldVector3D.distance(pv.getPosition(), focus1);
            T d2 = FieldVector3D.distance(pv.getPosition(), focus2);
            Assertions.assertEquals(orbit.getA().multiply(-2).getReal(), d1.subtract(d2).abs().getReal(), 1.0e-6);
            FieldKeplerianOrbit<T> rebuilt =
                            new FieldKeplerianOrbit<>(pv, orbit.getFrame(), orbit.getDate().shiftedBy(dt), field.getZero().add(mu));
            Assertions.assertEquals(-10000000.0, rebuilt.getA().getReal(), 1.0e-6);
            Assertions.assertEquals(1.2, rebuilt.getE().getReal(), 1.0e-13);
        }
    }

    private <T extends CalculusFieldElement<T>> void doTestToOrbitWithoutDerivatives(Field<T> field) {
        T zero =  field.getZero();
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);

        FieldVector3D<T> position = new FieldVector3D<>(zero.add(7.0e6), zero.add(1.0e6), zero.add(4.0e6));
        FieldVector3D<T> velocity = new FieldVector3D<>(zero.add(-500.0), zero.add(8000.0), zero.add(1000.0));
        FieldPVCoordinates<T> pvCoordinates = new FieldPVCoordinates<>(position, velocity);
        FieldKeplerianOrbit<T>  fieldOrbit = new FieldKeplerianOrbit<>(pvCoordinates, FramesFactory.getEME2000(), date, field.getZero().add(mu));
        KeplerianOrbit orbit = fieldOrbit.toOrbit();
        Assertions.assertFalse(orbit.hasNonKeplerianAcceleration());
        MatcherAssert.assertThat(orbit.getA(),                             relativelyCloseTo(fieldOrbit.getA().getReal(),                             0));
        MatcherAssert.assertThat(orbit.getE(),                             relativelyCloseTo(fieldOrbit.getE().getReal(),                             0));
        MatcherAssert.assertThat(orbit.getI(),                             relativelyCloseTo(fieldOrbit.getI().getReal(),                             0));
        MatcherAssert.assertThat(orbit.getPeriapsisArgument(),               relativelyCloseTo(fieldOrbit.getPeriapsisArgument().getReal(),               0));
        MatcherAssert.assertThat(orbit.getRightAscensionOfAscendingNode(), relativelyCloseTo(fieldOrbit.getRightAscensionOfAscendingNode().getReal(), 0));
        MatcherAssert.assertThat(orbit.getTrueAnomaly(),                   relativelyCloseTo(fieldOrbit.getTrueAnomaly().getReal(),                   0));
    }

    private <T extends CalculusFieldElement<T>> void doTestToOrbitWithDerivatives(Field<T> field) {
        T zero =  field.getZero();
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);

        FieldVector3D<T> position = new FieldVector3D<>(zero.add(7.0e6), zero.add(1.0e6), zero.add(4.0e6));
        FieldVector3D<T> velocity = new FieldVector3D<>(zero.add(-500.0), zero.add(8000.0), zero.add(1000.0));
        T r2 = position.getNorm2Sq();
        T r = r2.sqrt();
        final FieldVector3D<T> keplerianAcceleration = new FieldVector3D<>(r.multiply(r2).reciprocal().multiply(zero.add(mu).negate()),
                position);
        final FieldVector3D<T> nonKeplerianAcceleration = keplerianAcceleration.scalarMultiply(1.1);
        final FieldPVCoordinates<T> pvCoordinates = new FieldPVCoordinates<>(position, velocity, nonKeplerianAcceleration);
        FieldKeplerianOrbit<T>  fieldOrbit = new FieldKeplerianOrbit<>(pvCoordinates, FramesFactory.getEME2000(), date, field.getZero().add(mu));
        KeplerianOrbit orbit = fieldOrbit.toOrbit();
        Assertions.assertTrue(orbit.hasNonKeplerianAcceleration());
        MatcherAssert.assertThat(orbit.getA(),                             relativelyCloseTo(fieldOrbit.getA().getReal(),                             0));
        MatcherAssert.assertThat(orbit.getE(),                             relativelyCloseTo(fieldOrbit.getE().getReal(),                             0));
        MatcherAssert.assertThat(orbit.getI(),                             relativelyCloseTo(fieldOrbit.getI().getReal(),                             0));
        MatcherAssert.assertThat(orbit.getPeriapsisArgument(),               relativelyCloseTo(fieldOrbit.getPeriapsisArgument().getReal(),               0));
        MatcherAssert.assertThat(orbit.getRightAscensionOfAscendingNode(), relativelyCloseTo(fieldOrbit.getRightAscensionOfAscendingNode().getReal(), 0));
        MatcherAssert.assertThat(orbit.getTrueAnomaly(),                   relativelyCloseTo(fieldOrbit.getTrueAnomaly().getReal(),                   0));
        MatcherAssert.assertThat(orbit.getADot(),                              relativelyCloseTo(fieldOrbit.getADot().getReal(),                              0));
        MatcherAssert.assertThat(orbit.getEDot(),                              relativelyCloseTo(fieldOrbit.getEDot().getReal(),                              0));
        MatcherAssert.assertThat(orbit.getIDot(),                              relativelyCloseTo(fieldOrbit.getIDot().getReal(),                              0));
        MatcherAssert.assertThat(orbit.getPeriapsisArgumentDot(),                relativelyCloseTo(fieldOrbit.getPeriapsisArgumentDot().getReal(),                0));
        MatcherAssert.assertThat(orbit.getRightAscensionOfAscendingNodeDot(),  relativelyCloseTo(fieldOrbit.getRightAscensionOfAscendingNodeDot().getReal(),  0));
        MatcherAssert.assertThat(orbit.getTrueAnomalyDot(),                    relativelyCloseTo(fieldOrbit.getTrueAnomalyDot().getReal(),                    0));
        MatcherAssert.assertThat(orbit.getEccentricAnomalyDot(),               relativelyCloseTo(fieldOrbit.getEccentricAnomalyDot().getReal(),               0));
        MatcherAssert.assertThat(orbit.getMeanAnomalyDot(),                    relativelyCloseTo(fieldOrbit.getMeanAnomalyDot().getReal(),                    0));
        MatcherAssert.assertThat(orbit.getAnomalyDot(PositionAngleType.TRUE),      relativelyCloseTo(fieldOrbit.getAnomalyDot(PositionAngleType.TRUE).getReal(),      0));
        MatcherAssert.assertThat(orbit.getAnomalyDot(PositionAngleType.ECCENTRIC), relativelyCloseTo(fieldOrbit.getAnomalyDot(PositionAngleType.ECCENTRIC).getReal(), 0));
        MatcherAssert.assertThat(orbit.getAnomalyDot(PositionAngleType.MEAN),      relativelyCloseTo(fieldOrbit.getAnomalyDot(PositionAngleType.MEAN).getReal(),      0));
    }

    private <T extends CalculusFieldElement<T>> void doTestInconsistentHyperbola(final Field<T> field) {
        try {
            new FieldKeplerianOrbit<>(field.getZero().add(+10000000.0), field.getZero().add(2.5), field.getZero().add(0.3),
                                      field.getZero(), field.getZero(), field.getZero(),
                                      PositionAngleType.TRUE,
                                      FramesFactory.getEME2000(),
                                      FieldAbsoluteDate.getJ2000Epoch(field),
                                      field.getZero().add(mu));
            Assertions.fail("an exception should have been thrown");
        } catch (OrekitIllegalArgumentException oe) {
            Assertions.assertEquals(OrekitMessages.ORBIT_A_E_MISMATCH_WITH_CONIC_TYPE, oe.getSpecifier());
            Assertions.assertEquals(+10000000.0, ((Double) oe.getParts()[0]).doubleValue(), 1.0e-3);
            Assertions.assertEquals(2.5,         ((Double) oe.getParts()[1]).doubleValue(), 1.0e-15);
        }
    }

    private <T extends CalculusFieldElement<T>> void doTestVeryLargeEccentricity(final Field<T> field) {
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);
        final Frame eme2000 = FramesFactory.getEME2000();
        final double meanAnomaly = 1.;
        final FieldKeplerianOrbit<T> orb0 = new FieldKeplerianOrbit<>(field.getZero().add(42600e3), field.getZero().add(0.9), field.getZero().add(0.00001), field.getZero().add(0), field.getZero().add(0),
                                                                      field.getZero().add(FastMath.toRadians(meanAnomaly)),
                                                                      PositionAngleType.MEAN, eme2000, date, field.getZero().add(mu));
        // big dV along Y
        final FieldVector3D<T> deltaV = new FieldVector3D<>(field.getZero().add(0.0), field.getZero().add(110000.0), field.getZero());
        final FieldPVCoordinates<T> pv1 = new FieldPVCoordinates<>(orb0.getPosition(),
                                                                   orb0.getVelocity().add(deltaV));
        final FieldKeplerianOrbit<T> orb1 = new FieldKeplerianOrbit<>(pv1, eme2000, date, field.getZero().add(mu));

        // Despite large eccentricity, the conversion of mean anomaly to hyperbolic eccentric anomaly
        // converges in less than 50 iterations (issue #114)
        final FieldPVCoordinates<T> pvTested    = orb1.shiftedBy(field.getZero()).getPVCoordinates();
        final FieldVector3D<T>      pTested     = pvTested.getPosition();
        final FieldVector3D<T>      vTested     = pvTested.getVelocity();


        final FieldPVCoordinates<T> pvReference = orb1.getPVCoordinates();
        final FieldVector3D<T>      pReference  = pvReference.getPosition();
        final FieldVector3D<T>      vReference  = pvReference.getVelocity();

        final double threshold = 1.e-15;
        Assertions.assertEquals(0, pTested.subtract(pReference).getNorm().getReal(), pReference.getNorm().multiply(threshold).getReal());
        Assertions.assertEquals(0, vTested.subtract(vReference).getNorm().getReal(), vReference.getNorm().multiply(threshold).getReal());

    }

    private <T extends CalculusFieldElement<T>> void doTestKeplerEquation(final Field<T> field) {
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);
        for (T M = field.getZero().add(-6 * FastMath.PI); M.getReal() < 6 * FastMath.PI; M = M.add(0.01)) {
            FieldKeplerianOrbit<T> pElliptic =
                            new FieldKeplerianOrbit<>(field.getZero().add(24464560.0), field.getZero().add(0.7311), field.getZero().add(2.1), field.getZero().add(3.10686), field.getZero().add(1.00681),
                                                      field.getZero().add(M), PositionAngleType.MEAN,
                                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));
            T E = pElliptic.getEccentricAnomaly();
            T e = pElliptic.getE();
            Assertions.assertEquals(M.getReal(), E.getReal() - e.getReal() * FastMath.sin(E.getReal()), 2.0e-14);
        }

        for (T M = field.getZero().add(-6 * FastMath.PI); M.getReal() < 6 * FastMath.PI; M = M.add(0.01)) {

            FieldKeplerianOrbit<T> pAlmostParabolic =
                            new FieldKeplerianOrbit<>(field.getZero().add(24464560.0), field.getZero().add(0.9999), field.getZero().add(2.1), field.getZero().add(3.10686), field.getZero().add(1.00681),
                                                      field.getZero().add(M), PositionAngleType.MEAN,
                                                      FramesFactory.getEME2000(), date, field.getZero().add(mu));

            T E = pAlmostParabolic.getEccentricAnomaly();
            T e = pAlmostParabolic.getE();
            Assertions.assertEquals(M.getReal(), E.getReal() - e.getReal() * FastMath.sin(E.getReal()), 3.0e-13);
        }

    }

    private <T extends CalculusFieldElement<T>> void doTestOutOfRangeV(Field<T> field) {
        T zero = field.getZero();
        new FieldKeplerianOrbit<>(zero.add(-7000434.460140012),
                                  zero.add(1.1999785407363386),
                                  zero.add(1.3962787004479158),
                                  zero.add(1.3962320168955138),
                                  zero.add(0.3490728321331678),
                                  zero.add(-2.55593407037698),
                                  PositionAngleType.TRUE, FramesFactory.getEME2000(),
                                  new FieldAbsoluteDate<>(field, "2000-01-01T12:00:00.391", TimeScalesFactory.getUTC()),
                                  field.getZero().add(mu));
    }

    private <T extends CalculusFieldElement<T>> void doTestNumericalIssue25(Field<T> field) {
        FieldVector3D<T> position = new FieldVector3D<>(field.getZero().add(3782116.14107698), field.getZero().add(416663.11924914), field.getZero().add(5875541.62103057));
        FieldVector3D<T> velocity = new FieldVector3D<>(field.getZero().add(-6349.7848910501), field.getZero().add(288.4061811651), field.getZero().add(4066.9366759691));
        FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(position, velocity),
                                                                 FramesFactory.getEME2000(),
                                                                 new FieldAbsoluteDate<>(field, "2004-01-01T23:00:00.000",
                                                                                         TimeScalesFactory.getUTC()),
                                                                 field.getZero().add(3.986004415E14));
        Assertions.assertEquals(0.0, orbit.getE().getReal(), 2.0e-14);
    }


    private <T extends CalculusFieldElement<T>> void doTestPerfectlyEquatorial(final Field<T> field) {

        FieldVector3D<T> position = new FieldVector3D<>(field.getZero().add(6957904.3624652653594), field.getZero().add(766529.11411558074507), field.getZero());
        FieldVector3D<T> velocity = new FieldVector3D<>(field.getZero().add(-7538.2817012412102845), field.getZero().add(342.38751001881413381), field.getZero());
        FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(position, velocity),
                                                                 FramesFactory.getEME2000(),
                                                                 new FieldAbsoluteDate<>(field, "2004-01-01T23:00:00.000",
                                                                                         TimeScalesFactory.getUTC()),
                                                                 field.getZero().add(mu));
        Assertions.assertEquals(0.0, orbit.getI().getReal(), 2.0e-14);
        Assertions.assertEquals(0.0, orbit.getRightAscensionOfAscendingNode().getReal(), 2.0e-14);
    }

    private <T extends CalculusFieldElement<T>> void doTestJacobianReferenceEllipse(final Field<T>  field) {

        FieldAbsoluteDate<T> dateTca = new FieldAbsoluteDate<>(field, 2000, 04, 01, 0, 0, 0.000, TimeScalesFactory.getUTC());
        double mu =  3.986004415e+14;
        FieldKeplerianOrbit<T> orbKep = new FieldKeplerianOrbit<>(field.getZero().add(7000000.0),
                                                                  field.getZero().add(0.01),
                                                                  field.getZero().add(FastMath.toRadians(80.)),
                                                                  field.getZero().add(FastMath.toRadians(80.)),
                                                                  field.getZero().add(FastMath.toRadians(20.)),
                                                                  field.getZero().add(FastMath.toRadians(40.)),
                                                                  PositionAngleType.MEAN,
                                                                  FramesFactory.getEME2000(), dateTca, field.getZero().add(mu));

        // the following reference values have been computed using the free software
        // version 6.2 of the MSLIB fortran library by the following program:
        //        program kep_jacobian
        //
        //        use mslib
        //        implicit none
        //
        //        integer, parameter :: nb = 11
        //        integer :: i,j
        //        type(tm_code_retour)      ::  code_retour
        //
        //        real(pm_reel), parameter :: mu= 3.986004415e+14_pm_reel
        //        real(pm_reel),dimension(3)::vit_car,pos_car
        //        type(tm_orb_kep)::kep
        //        real(pm_reel), dimension(6,6)::jacob
        //        real(pm_reel)::norme
        //
        //        kep%a=7000000_pm_reel
        //        kep%e=0.01_pm_reel
        //        kep%i=80_pm_reel*pm_deg_rad
        //        kep%pom=80_pm_reel*pm_deg_rad
        //        kep%gom=20_pm_reel*pm_deg_rad
        //        kep%M=40_pm_reel*pm_deg_rad
        //
        //        call mv_kep_car(mu,kep,pos_car,vit_car,code_retour)
        //        write(*,*)code_retour%valeur
        //        write(*,1000)pos_car,vit_car
        //
        //
        //        call mu_norme(pos_car,norme,code_retour)
        //        write(*,*)norme
        //
        //        call mv_car_kep (mu, pos_car, vit_car, kep, code_retour, jacob)
        //        write(*,*)code_retour%valeur
        //
        //        write(*,*)"kep = ", kep%a, kep%e, kep%i*pm_rad_deg,&
        //                            kep%pom*pm_rad_deg, kep%gom*pm_rad_deg, kep%M*pm_rad_deg
        //
        //        do i = 1,6
        //           write(*,*) " ",(jacob(i,j),j=1,6)
        //        end do
        //
        //        1000 format (6(f24.15,1x))
        //        end program kep_jacobian
        FieldVector3D<T> pRef = new FieldVector3D<>(field.getZero().add(-3691555.569874833337963), field.getZero().add(-240330.253992714860942), field.getZero().add(5879700.285850423388183));
        FieldVector3D<T> vRef = new FieldVector3D<>(field.getZero().add(-5936.229884450408463), field.getZero().add(-2871.067660163344044), field.getZero().add(-3786.209549192726627));

        double[][] jRef = {
                           { -1.0792090588217809,       -7.02594292049818631E-002,  1.7189029642216496,       -1459.4829009393857,       -705.88138246206040,       -930.87838644776593       },
                           { -1.31195762636625214E-007, -3.90087231593959271E-008,  4.65917592901869866E-008, -2.02467187867647177E-004, -7.89767994436215424E-005, -2.81639203329454407E-005 },
                           {  4.18334478744371316E-008, -1.14936453412947957E-007,  2.15670500707930151E-008, -2.26450325965329431E-005,  6.22167157217876380E-005, -1.16745469637130306E-005 },
                           {  3.52735168061691945E-006,  3.82555734454450974E-006,  1.34715077236557634E-005, -8.06586262922115264E-003, -6.13725651685311825E-003, -1.71765290503914092E-002 },
                           {  2.48948022169790885E-008, -6.83979069529389238E-008,  1.28344057971888544E-008,  3.86597661353874888E-005, -1.06216834498373629E-004,  1.99308724078785540E-005 },
                           { -3.41911705254704525E-006, -3.75913623359912437E-006, -1.34013845492518465E-005,  8.19851888816422458E-003,  6.16449264680494959E-003,  1.69495878276556648E-002 }
        };




        FieldPVCoordinates<T> pv = orbKep.getPVCoordinates();
        Assertions.assertEquals(0, pv.getPosition().subtract(pRef).getNorm().getReal(), 2.0e-16 * pRef.getNorm().getReal());
        Assertions.assertEquals(0, pv.getVelocity().subtract(vRef).getNorm().getReal(), 2.0e-16 * vRef.getNorm().getReal());

        T[][] jacobian = MathArrays.buildArray(field, 6 , 6);
        orbKep.getJacobianWrtCartesian(PositionAngleType.MEAN, jacobian);

        for (int i = 0; i < jacobian.length; i++) {
            T[] row    = jacobian[i];
            double[] rowRef = jRef[i];
            for (int j = 0; j < row.length; j++) {
                Assertions.assertEquals(0, (row[j].getReal() - rowRef[j]) / rowRef[j], 2.0e-12);
            }
        }

    }

    private <T extends CalculusFieldElement<T>> void doTestJacobianFinitedifferencesEllipse(final Field<T> field) {

        FieldAbsoluteDate<T> dateTca = new FieldAbsoluteDate<>(field, 2000, 04, 01, 0, 0, 0.000, TimeScalesFactory.getUTC());
        double mu =  3.986004415e+14;
        FieldKeplerianOrbit<T> orbKep = new FieldKeplerianOrbit<>(field.getZero().add(7000000.0), field.getZero().add(0.01), field.getZero().add(FastMath.toRadians(80.)), field.getZero().add(FastMath.toRadians(80.)), field.getZero().add(FastMath.toRadians(20.)),
                                                                  field.getZero().add(FastMath.toRadians(40.)), PositionAngleType.MEAN,
                                                                  FramesFactory.getEME2000(), dateTca, field.getZero().add(mu));

        for (PositionAngleType type : PositionAngleType.values()) {
            T hP = field.getZero().add(2.0);
            T[][] finiteDiffJacobian = finiteDifferencesJacobian(type, orbKep, hP, field);
            T[][] jacobian = MathArrays.buildArray(field, 6, 6);
            orbKep.getJacobianWrtCartesian(type, jacobian);



            for (int i = 0; i < jacobian.length; i++) {
                T[] row    = jacobian[i];
                T[] rowRef = finiteDiffJacobian[i];
                for (int j = 0; j < row.length; j++) {
                    Assertions.assertEquals(0, (row[j].getReal() - rowRef[j].getReal()) / rowRef[j].getReal(), 2.0e-7);
                }
            }

            T[][] invJacobian = MathArrays.buildArray(field, 6, 6);
            orbKep.getJacobianWrtParameters(type, invJacobian);
            MatrixUtils.createFieldMatrix(jacobian).
            multiply(MatrixUtils.createFieldMatrix(invJacobian)).
            walkInRowOrder(new FieldMatrixPreservingVisitor<T>() {
                public void start(int rows, int columns,
                                  int startRow, int endRow, int startColumn, int endColumn) {
                }

                public void visit(int row, int column, T value) {
                    Assertions.assertEquals(row == column ? 1.0 : 0.0, value.getReal(), 1.0e-9);
                }

                public T end() {
                    return null;
                }
            });
        }

    }

    private <T extends CalculusFieldElement<T>> void doTestJacobianReferenceHyperbola(final Field<T> field) {

        FieldAbsoluteDate<T> dateTca = new FieldAbsoluteDate<>(field, 2000, 04, 01, 0, 0, 0.000, TimeScalesFactory.getUTC());
        double mu =  3.986004415e+14;
        FieldKeplerianOrbit<T> orbKep = new FieldKeplerianOrbit<>(field.getZero().add(-7000000.0), field.getZero().add(1.2), field.getZero().add(FastMath.toRadians(80.)), field.getZero().add(FastMath.toRadians(80.)), field.getZero().add(FastMath.toRadians(20.)),
                                                                  field.getZero().add(FastMath.toRadians(40.)), PositionAngleType.MEAN,
                                                                  FramesFactory.getEME2000(), dateTca, field.getZero().add(mu));

        // the following reference values have been computed using the free software
        // version 6.2 of the MSLIB fortran library by the following program:
        //        program kep_hyperb_jacobian
        //
        //        use mslib
        //        implicit none
        //
        //        integer, parameter :: nb = 11
        //        integer :: i,j
        //        type(tm_code_retour)      ::  code_retour
        //
        //        real(pm_reel), parameter :: mu= 3.986004415e+14_pm_reel
        //        real(pm_reel),dimension(3)::vit_car,pos_car
        //        type(tm_orb_kep)::kep
        //        real(pm_reel), dimension(6,6)::jacob
        //        real(pm_reel)::norme
        //
        //        kep%a=7000000_pm_reel
        //        kep%e=1.2_pm_reel
        //        kep%i=80_pm_reel*pm_deg_rad
        //        kep%pom=80_pm_reel*pm_deg_rad
        //        kep%gom=20_pm_reel*pm_deg_rad
        //        kep%M=40_pm_reel*pm_deg_rad
        //
        //        call mv_kep_car(mu,kep,pos_car,vit_car,code_retour)
        //        write(*,*)code_retour%valeur
        //        write(*,1000)pos_car,vit_car
        //
        //
        //        call mu_norme(pos_car,norme,code_retour)
        //        write(*,*)norme
        //
        //        call mv_car_kep (mu, pos_car, vit_car, kep, code_retour, jacob)
        //        write(*,*)code_retour%valeur
        //
        //        write(*,*)"kep = ", kep%a, kep%e, kep%i*pm_rad_deg,&
        //                            kep%pom*pm_rad_deg, kep%gom*pm_rad_deg, kep%M*pm_rad_deg
        //
        //        ! convert the sign of da row since mslib uses a > 0 for all orbits
        //        ! whereas we use a < 0 for hyperbolic orbits
        //        write(*,*) " ",(-jacob(1,j),j=1,6)
        //        do i = 2,6
        //           write(*,*) " ",(jacob(i,j),j=1,6)
        //        end do
        //
        //        1000 format (6(f24.15,1x))
        //        end program kep_hyperb_jacobian

        FieldVector3D<T> pRef = new FieldVector3D<>(field.getZero().add(-7654711.206549182534218), field.getZero().add(-3460171.872979687992483), field.getZero().add(-3592374.514463655184954));
        FieldVector3D<T> vRef = new FieldVector3D<>(field.getZero().add(-7886.368091820805603), field.getZero().add(-4359.739012331759113),  field.getZero().add(  -7937.060044548694350));
        double[][] jRef = {
                           {  -0.98364725131848019,      -0.44463970750901238,      -0.46162803814668391,       -1938.9443476028839,       -1071.8864775981751,       -1951.4074832397598      },
                           {  -1.10548813242982574E-007, -2.52906747183730431E-008,  7.96500937398593591E-008, -9.70479823470940108E-006, -2.93209076428001017E-005, -1.37434463892791042E-004 },
                           {   8.55737680891616672E-008, -2.35111995522618220E-007,  4.41171797903162743E-008, -8.05235180390949802E-005,  2.21236547547460423E-004, -4.15135455876865407E-005 },
                           {  -1.52641427784095578E-007,  1.10250447958827901E-008,  1.21265251605359894E-007,  7.63347077200903542E-005, -3.54738331412232378E-005, -2.31400737283033359E-004 },
                           {   7.86711766048035274E-008, -2.16147281283624453E-007,  4.05585791077187359E-008, -3.56071805267582894E-005,  9.78299244677127374E-005, -1.83571253224293247E-005 },
                           {  -2.41488884881911384E-007, -1.00119615610276537E-007, -6.51494225096757969E-008, -2.43295075073248163E-004, -1.43273725071890463E-004, -2.91625510452094873E-004 }
        };

        FieldPVCoordinates<T> pv = orbKep.getPVCoordinates();
        Assertions.assertEquals(0, pv.getPosition().subtract(pRef).getNorm().getReal() / pRef.getNorm().getReal(), 1.0e-16);
        Assertions.assertEquals(0, pv.getVelocity().subtract(vRef).getNorm().getReal() / vRef.getNorm().getReal(), 5.0e-16);

        T[][] jacobian = MathArrays.buildArray(field, 6, 6);
        orbKep.getJacobianWrtCartesian(PositionAngleType.MEAN, jacobian);

        for (int i = 0; i < jacobian.length; i++) {

            T[] row    = jacobian[i];
            double[] rowRef = jRef[i];
            for (int j = 0; j < row.length; j++) {


                Assertions.assertEquals(0, (row[j].getReal() - rowRef[j]) / rowRef[j], 1.0e-14);
            }

        }

    }

    private <T extends CalculusFieldElement<T>> void doTestJacobianFinitedifferencesHyperbola(final Field<T> field) {

        FieldAbsoluteDate<T> dateTca = new FieldAbsoluteDate<>(field, 2000, 04, 01, 0, 0, 0.000, TimeScalesFactory.getUTC());
        double mu =  3.986004415e+14;
        FieldKeplerianOrbit<T> orbKep = new FieldKeplerianOrbit<>(field.getZero().add(-7000000.0), field.getZero().add(1.2), field.getZero().add(FastMath.toRadians(80.)), field.getZero().add(FastMath.toRadians(80.)), field.getZero().add(FastMath.toRadians(20.)),
                                                                  field.getZero().add(FastMath.toRadians(40.)), PositionAngleType.MEAN,
                                                                  FramesFactory.getEME2000(), dateTca, field.getZero().add(mu));

        for (PositionAngleType type : PositionAngleType.values()) {
            T hP =field.getZero().add(2.0);
            T[][] finiteDiffJacobian = finiteDifferencesJacobian(type, orbKep, hP, field);
            T[][] jacobian = MathArrays.buildArray(field, 6, 6);
            orbKep.getJacobianWrtCartesian(type, jacobian);
            for (int i = 0; i < jacobian.length; i++) {
                T[] row    = jacobian[i];
                T[] rowRef = finiteDiffJacobian[i];

                for (int j = 0; j < row.length; j++) {
                    Assertions.assertEquals(0, (row[j].getReal() - rowRef[j].getReal()) / rowRef[j].getReal(), 3.0e-8);
                }
            }

            T[][] invJacobian = MathArrays.buildArray(field, 6, 6);
            orbKep.getJacobianWrtParameters(type, invJacobian);
            MatrixUtils.createFieldMatrix(jacobian).
            multiply(MatrixUtils.createFieldMatrix(invJacobian)).
            walkInRowOrder(new FieldMatrixPreservingVisitor<T>() {
                public void start(int rows, int columns,
                                  int startRow, int endRow, int startColumn, int endColumn) {
                }

                public void visit(int row, int column, T value) {
                    Assertions.assertEquals(row == column ? 1.0 : 0.0, value.getReal(), 2.0e-8);
                }

                public T end() {
                    return null;
                }
            });
        }

    }

    private <T extends CalculusFieldElement<T>> T[][] finiteDifferencesJacobian(PositionAngleType type, FieldKeplerianOrbit<T> orbit, T hP, final Field<T> field)
                    {
        T[][] jacobian = MathArrays.buildArray(field, 6, 6);
        for (int i = 0; i < 6; ++i) {
            fillColumn(type, i, orbit, hP, jacobian);
        }
        return jacobian;
    }

    private <T extends CalculusFieldElement<T>> void fillColumn(PositionAngleType type, int i, FieldKeplerianOrbit<T> orbit, T hP, T[][] jacobian) {

        // at constant energy (i.e. constant semi major axis), we have dV = -mu dP / (V * r^2)
        // we use this to compute a velocity step size from the position step size
        FieldVector3D<T> p = orbit.getPosition();
        FieldVector3D<T> v = orbit.getVelocity();
        T hV = hP.multiply(orbit.getMu()).divide(v.getNorm().multiply(p.getNorm2Sq()));
        T h;
        FieldVector3D<T> dP = new FieldVector3D<>(p.getX().getField().getZero(), p.getX().getField().getZero(), p.getX().getField().getZero());
        FieldVector3D<T> dV = new FieldVector3D<>(p.getX().getField().getZero(), p.getX().getField().getZero(), p.getX().getField().getZero());
        switch (i) {
            case 0:
                h = hP;
                dP = new FieldVector3D<>(hP, p.getX().getField().getZero(), p.getX().getField().getZero());
                break;
            case 1:
                h = hP;
                dP = new FieldVector3D<>(p.getX().getField().getZero(), hP, p.getX().getField().getZero());
                break;
            case 2:
                h = hP;
                dP = new FieldVector3D<>(p.getX().getField().getZero(), p.getX().getField().getZero(), hP);
                break;
            case 3:
                h = hV;
                dV = new FieldVector3D<>(hV, p.getX().getField().getZero(), p.getX().getField().getZero());
                break;
            case 4:
                h = hV;
                dV = new FieldVector3D<>(p.getX().getField().getZero(), hV, p.getX().getField().getZero());
                break;
            default:
                h = hV;
                dV = new FieldVector3D<>(p.getX().getField().getZero(), p.getX().getField().getZero(), hV);
                break;
        }

        FieldKeplerianOrbit<T> oM4h = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(new FieldVector3D<>(1, p, -4, dP), new FieldVector3D<>(1, v, -4, dV)),
                                                                                         orbit.getFrame(), orbit.getDate(), orbit.getMu());
        FieldKeplerianOrbit<T> oM3h = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(new FieldVector3D<>(1, p, -3, dP), new FieldVector3D<>(1, v, -3, dV)),
                                                                                         orbit.getFrame(), orbit.getDate(), orbit.getMu());
        FieldKeplerianOrbit<T> oM2h = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(new FieldVector3D<>(1, p, -2, dP), new FieldVector3D<>(1, v, -2, dV)),
                                                                                         orbit.getFrame(), orbit.getDate(), orbit.getMu());
        FieldKeplerianOrbit<T> oM1h = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(new FieldVector3D<>(1, p, -1, dP), new FieldVector3D<>(1, v, -1, dV)),
                                                                                         orbit.getFrame(), orbit.getDate(), orbit.getMu());
        FieldKeplerianOrbit<T> oP1h = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(new FieldVector3D<>(1, p, +1, dP), new FieldVector3D<>(1, v, +1, dV)),
                                                                                         orbit.getFrame(), orbit.getDate(), orbit.getMu());
        FieldKeplerianOrbit<T> oP2h = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(new FieldVector3D<>(1, p, +2, dP), new FieldVector3D<>(1, v, +2, dV)),
                                                                                         orbit.getFrame(), orbit.getDate(), orbit.getMu());
        FieldKeplerianOrbit<T> oP3h = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(new FieldVector3D<>(1, p, +3, dP), new FieldVector3D<>(1, v, +3, dV)),
                                                                                         orbit.getFrame(), orbit.getDate(), orbit.getMu());
        FieldKeplerianOrbit<T> oP4h = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(new FieldVector3D<>(1, p, +4, dP), new FieldVector3D<>(1, v, +4, dV)),
                                                                                         orbit.getFrame(), orbit.getDate(), orbit.getMu());

        jacobian[0][i] = (oP4h.getA().subtract(oM4h.getA()).multiply(-3)).
                        add(oP3h.getA().subtract(oM3h.getA()).multiply(32)).
                        subtract(oP2h.getA().subtract(oM2h.getA()).multiply(168)).
                        add(oP1h.getA().subtract(oM1h.getA()).multiply(672)).
                        divide(h.multiply(840));

        jacobian[1][i] = (oP4h.getE().subtract(oM4h.getE()).multiply(-3)).
                        add(oP3h.getE().subtract(oM3h.getE()).multiply(32)).
                        subtract(oP2h.getE().subtract(oM2h.getE()).multiply(168)).
                        add(oP1h.getE().subtract(oM1h.getE()).multiply(672)).
                        divide(h.multiply(840));

        jacobian[2][i] = (oP4h.getI().subtract(oM4h.getI()).multiply(-3)).
                        add(oP3h.getI().subtract(oM3h.getI()).multiply(32)).
                        subtract(oP2h.getI().subtract(oM2h.getI()).multiply(168)).
                        add(oP1h.getI().subtract(oM1h.getI()).multiply(672)).
                        divide(h.multiply(840));
        jacobian[3][i] = (oP4h.getPeriapsisArgument().subtract(oM4h.getPeriapsisArgument()).multiply(-3)).
                        add(oP3h.getPeriapsisArgument().subtract(oM3h.getPeriapsisArgument()).multiply(32)).
                        subtract(oP2h.getPeriapsisArgument().subtract(oM2h.getPeriapsisArgument()).multiply(168)).
                        add(oP1h.getPeriapsisArgument().subtract(oM1h.getPeriapsisArgument()).multiply(672)).
                        divide(h.multiply(840));

        jacobian[4][i] =  (oP4h.getRightAscensionOfAscendingNode().subtract(oM4h.getRightAscensionOfAscendingNode()).multiply(-3)).
                        add(oP3h.getRightAscensionOfAscendingNode().subtract(oM3h.getRightAscensionOfAscendingNode()).multiply(32)).
                        subtract(oP2h.getRightAscensionOfAscendingNode().subtract(oM2h.getRightAscensionOfAscendingNode()).multiply(168)).
                        add(oP1h.getRightAscensionOfAscendingNode().subtract(oM1h.getRightAscensionOfAscendingNode()).multiply(672)).
                        divide(h.multiply(840));
        jacobian[5][i] = (oP4h.getAnomaly(type).subtract(oM4h.getAnomaly(type)).multiply(-3)).
                        add(oP3h.getAnomaly(type).subtract(oM3h.getAnomaly(type)).multiply(32)).
                        subtract(oP2h.getAnomaly(type).subtract(oM2h.getAnomaly(type)).multiply(168)).
                        add(oP1h.getAnomaly(type).subtract(oM1h.getAnomaly(type)).multiply(672)).
                        divide(h.multiply(840));

    }

    private <T extends CalculusFieldElement<T>> void doTestPerfectlyEquatorialConversion(final Field<T> field) {
        FieldAbsoluteDate<T> dateTca = new FieldAbsoluteDate<>(field, 2000, 04, 01, 0, 0, 0.000, TimeScalesFactory.getUTC());

        FieldKeplerianOrbit<T> initial = new FieldKeplerianOrbit<>(field.getZero().add(13378000.0),
                                                                   field.getZero().add(0.05),
                                                                   field.getZero().add(0.0),
                                                                   field.getZero().add(0.0),
                                                                   field.getZero().add(FastMath.PI),
                                                                   field.getZero().add(0.0), PositionAngleType.MEAN,
                                                                   FramesFactory.getEME2000(), dateTca,
                                                                   field.getZero().add(Constants.EIGEN5C_EARTH_MU));
        FieldEquinoctialOrbit<T> equ = (FieldEquinoctialOrbit<T>) OrbitParamsType.EQUINOCTIAL.convertType(initial);
        FieldKeplerianOrbit<T> converted = (FieldKeplerianOrbit<T>) OrbitParamsType.KEPLERIAN.convertType(equ);
        Assertions.assertEquals(FastMath.PI,
                            MathUtils.normalizeAngle(converted.getRightAscensionOfAscendingNode().getReal() +
                                                     converted.getPeriapsisArgument().getReal(), FastMath.PI),
                            1.0e-10);
    }

    private <T extends CalculusFieldElement<T>> void doTestKeplerianDerivatives(final Field<T> field) {
        FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field);
        final FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(new FieldPVCoordinates<>(new FieldVector3D<>(field.getZero().add(-4947831.),
                                                                                                                    field.getZero().add(-3765382.),
                                                                                                                    field.getZero().add(-3708221.)),
                                                                                                new FieldVector3D<>(field.getZero().add(-2079.),
                                                                                                                    field.getZero().add(5291.),
                                                                                                                    field.getZero().add(-7842.))),
                                                                       FramesFactory.getEME2000(), date, field.getZero().add(mu));
        final FieldVector3D<T> p = orbit.getPosition();
        final FieldVector3D<T> v = orbit.getVelocity();
        final FieldVector3D<T> a = orbit.getPVCoordinates().getAcceleration();

        // check that despite we did not provide acceleration, it got recomputed
        Assertions.assertEquals(7.605422, a.getNorm().getReal(), 1.0e-6);

        // check velocity is the derivative of position
        Assertions.assertEquals(differentiate(orbit, shifted -> shifted.getPosition().getX()),
                            orbit.getVelocity().getX().getReal(),
                            4.0e-12 * v.getNorm().getReal());
        Assertions.assertEquals(differentiate(orbit, shifted -> shifted.getPosition().getY()),
                            orbit.getVelocity().getY().getReal(),
                            4.0e-12 * v.getNorm().getReal());
        Assertions.assertEquals(differentiate(orbit, shifted -> shifted.getPosition().getZ()),
                            orbit.getVelocity().getZ().getReal(),
                            4.0e-12 * v.getNorm().getReal());

        // check acceleration is the derivative of velocity
        Assertions.assertEquals(differentiate(orbit, shifted -> shifted.getVelocity().getX()),
                            orbit.getPVCoordinates().getAcceleration().getX().getReal(),
                            6.0e-12 * a.getNorm().getReal());
        Assertions.assertEquals(differentiate(orbit, shifted -> shifted.getVelocity().getY()),
                            orbit.getPVCoordinates().getAcceleration().getY().getReal(),
                            6.0e-12 * a.getNorm().getReal());
        Assertions.assertEquals(differentiate(orbit, shifted -> shifted.getVelocity().getZ()),
                            orbit.getPVCoordinates().getAcceleration().getZ().getReal(),
                            6.0e-12 * a.getNorm().getReal());

        // check jerk is the derivative of acceleration
        final T r2 = p.getNorm2Sq();
        final T r  = r2.sqrt();
        FieldVector3D<T> keplerianJerk = new FieldVector3D<>(FieldVector3D.dotProduct(p, v).multiply(-3).divide(r2), a,
                                                             a.getNorm().divide(r).multiply(-1), v);
        Assertions.assertEquals(differentiate(orbit, shifted -> shifted.getPVCoordinates().getAcceleration().getX()),
                            keplerianJerk.getX().getReal(),
                            5.0e-12 * keplerianJerk.getNorm().getReal());
        Assertions.assertEquals(differentiate(orbit, shifted -> shifted.getPVCoordinates().getAcceleration().getY()),
                            keplerianJerk.getY().getReal(),
                            5.0e-12 * keplerianJerk.getNorm().getReal());
        Assertions.assertEquals(differentiate(orbit, shifted -> shifted.getPVCoordinates().getAcceleration().getZ()),
                            keplerianJerk.getZ().getReal(),
                            5.0e-12 * keplerianJerk.getNorm().getReal());

        final T zero = a.getX().getField().getZero();
        Assertions.assertEquals(zero, orbit.getADot());
        Assertions.assertEquals(zero, orbit.getEquinoctialExDot());
        Assertions.assertEquals(zero, orbit.getEquinoctialEyDot());
        Assertions.assertEquals(zero, orbit.getHxDot());
        Assertions.assertEquals(zero, orbit.getHyDot());
        Assertions.assertEquals(zero, orbit.getEDot());
        Assertions.assertEquals(zero, orbit.getIDot());
        Assertions.assertEquals(zero, orbit.getPeriapsisArgumentDot());
        Assertions.assertEquals(zero, orbit.getRightAscensionOfAscendingNodeDot());

    }

    private <T extends CalculusFieldElement<T>, S extends Function<FieldKeplerianOrbit<T>, T>>
    double differentiate(FieldKeplerianOrbit<T> orbit, S picker) {
        final DSFactory factory = new DSFactory(1, 1);
        FiniteDifferencesDifferentiator differentiator = new FiniteDifferencesDifferentiator(8, 0.1);
        UnivariateDifferentiableFunction diff = differentiator.differentiate(new UnivariateFunction() {
            public double value(double dt) {
                return picker.apply(orbit.shiftedBy(orbit.getDate().getField().getZero().add(dt))).getReal();
            }
        });
        return diff.value(factory.variable(0, 0.0)).getPartialDerivative(1);
    }

    private <T extends CalculusFieldElement<T>> void doTestNonKeplerianEllipticDerivatives(Field<T> field) {
        final T zero = field.getZero();

        final FieldAbsoluteDate<T> date         = new FieldAbsoluteDate<>(field, "2003-05-01T00:00:20.000", TimeScalesFactory.getUTC());
        final FieldVector3D<T>     position     = new FieldVector3D<>(field.getZero().add(6896874.444705),  field.getZero().add(1956581.072644),  field.getZero().add(-147476.245054));
        final FieldVector3D<T>     velocity     = new FieldVector3D<>(field.getZero().add(166.816407662), field.getZero().add(-1106.783301861), field.getZero().add(-7372.745712770));
        final FieldVector3D <T>    acceleration = new FieldVector3D<>(field.getZero().add(-7.466182457944), field.getZero().add(-2.118153357345),  field.getZero().add(0.160004048437));
        final TimeStampedFieldPVCoordinates<T> pv = new TimeStampedFieldPVCoordinates<>(date, position, velocity, acceleration);
        final Frame frame = FramesFactory.getEME2000();
        final T mu   = zero.add(Constants.EIGEN5C_EARTH_MU);
        final FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(pv, frame, mu);

        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getA()),
                            orbit.getADot().getReal(),
                            4.3e-8);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getEquinoctialEx()),
                            orbit.getEquinoctialExDot().getReal(),
                            2.1e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getEquinoctialEy()),
                            orbit.getEquinoctialEyDot().getReal(),
                            5.3e-16);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getHx()),
                            orbit.getHxDot().getReal(),
                            1.6e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getHy()),
                            orbit.getHyDot().getReal(),
                            7.3e-17);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getLv()),
                            orbit.getLvDot().getReal(),
                            1.1e-14);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getLE()),
                            orbit.getLEDot().getReal(),
                            7.2e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getLM()),
                            orbit.getLMDot().getReal(),
                            4.7e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getE()),
                            orbit.getEDot().getReal(),
                            6.9e-16);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getI()),
                            orbit.getIDot().getReal(),
                            5.7e-16);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getPeriapsisArgument()),
                            orbit.getPeriapsisArgumentDot().getReal(),
                            1.5e-12);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getRightAscensionOfAscendingNode()),
                            orbit.getRightAscensionOfAscendingNodeDot().getReal(),
                            1.5e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getTrueAnomaly()),
                            orbit.getTrueAnomalyDot().getReal(),
                            1.5e-12);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getEccentricAnomaly()),
                            orbit.getEccentricAnomalyDot().getReal(),
                            1.5e-12);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getMeanAnomaly()),
                            orbit.getMeanAnomalyDot().getReal(),
                            1.5e-12);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getAnomaly(PositionAngleType.TRUE)),
                            orbit.getAnomalyDot(PositionAngleType.TRUE).getReal(),
                            1.5e-12);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getAnomaly(PositionAngleType.ECCENTRIC)),
                            orbit.getAnomalyDot(PositionAngleType.ECCENTRIC).getReal(),
                            1.5e-12);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getAnomaly(PositionAngleType.MEAN)),
                            orbit.getAnomalyDot(PositionAngleType.MEAN).getReal(),
                            1.5e-12);

    }

    private <T extends CalculusFieldElement<T>> void doTestNonKeplerianHyperbolicDerivatives(final Field<T> field) {
        final T zero = field.getZero();

        final FieldAbsoluteDate<T> date         = new FieldAbsoluteDate<>(field, "2003-05-01T00:00:20.000", TimeScalesFactory.getUTC());
        final FieldVector3D<T>     position     = new FieldVector3D<>(field.getZero().add(224267911.905821),  field.getZero().add(290251613.109399),  field.getZero().add(45534292.777492));
        final FieldVector3D<T>     velocity     = new FieldVector3D<>(field.getZero().add(-1494.068165293), field.getZero().add(1124.771027677), field.getZero().add(526.915286134));
        final FieldVector3D <T>    acceleration = new FieldVector3D<>(field.getZero().add(-0.001295920501), field.getZero().add(-0.002233045187),  field.getZero().add(-0.000349906292));
        final TimeStampedFieldPVCoordinates<T> pv = new TimeStampedFieldPVCoordinates<>(date, position, velocity, acceleration);
        final Frame frame = FramesFactory.getEME2000();
        final T mu   = zero.add(Constants.EIGEN5C_EARTH_MU);
        final FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(pv, frame, mu);

        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getA()),
                            orbit.getADot().getReal(),
                            9.6e-8);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getEquinoctialEx()),
                            orbit.getEquinoctialExDot().getReal(),
                            2.8e-16);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getEquinoctialEy()),
                            orbit.getEquinoctialEyDot().getReal(),
                            3.6e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getHx()),
                            orbit.getHxDot().getReal(),
                            1.4e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getHy()),
                            orbit.getHyDot().getReal(),
                            9.4e-16);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getLv()),
                            orbit.getLvDot().getReal(),
                            5.6e-16);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getLE()),
                            orbit.getLEDot().getReal(),
                            1.e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getLM()),
                            orbit.getLMDot().getReal(),
                            1.8e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getE()),
                            orbit.getEDot().getReal(),
                            1.8e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getI()),
                            orbit.getIDot().getReal(),
                            3.6e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getPeriapsisArgument()),
                            orbit.getPeriapsisArgumentDot().getReal(),
                            9.4e-16);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getRightAscensionOfAscendingNode()),
                            orbit.getRightAscensionOfAscendingNodeDot().getReal(),
                            1.1e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getTrueAnomaly()),
                            orbit.getTrueAnomalyDot().getReal(),
                            1.4e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getEccentricAnomaly()),
                            orbit.getEccentricAnomalyDot().getReal(),
                            9.2e-16);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getMeanAnomaly()),
                            orbit.getMeanAnomalyDot().getReal(),
                            1.4e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getAnomaly(PositionAngleType.TRUE)),
                            orbit.getAnomalyDot(PositionAngleType.TRUE).getReal(),
                            1.4e-15);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getAnomaly(PositionAngleType.ECCENTRIC)),
                            orbit.getAnomalyDot(PositionAngleType.ECCENTRIC).getReal(),
                            9.2e-16);
        Assertions.assertEquals(differentiate(pv, frame, mu, shifted -> shifted.getAnomaly(PositionAngleType.MEAN)),
                            orbit.getAnomalyDot(PositionAngleType.MEAN).getReal(),
                            1.4e-15);

    }

    private <T extends CalculusFieldElement<T>, S extends Function<FieldKeplerianOrbit<T>, T>>
    double differentiate(TimeStampedFieldPVCoordinates<T> pv, Frame frame, T mu, S picker) {
        final DSFactory factory = new DSFactory(1, 1);
        FiniteDifferencesDifferentiator differentiator = new FiniteDifferencesDifferentiator(8, 0.1);
        UnivariateDifferentiableFunction diff = differentiator.differentiate(new UnivariateFunction() {
            public double value(double dt) {
                return picker.apply(new FieldKeplerianOrbit<>(pv.shiftedBy(dt), frame, mu)).getReal();
            }
        });
        return diff.value(factory.variable(0, 0.0)).getPartialDerivative(1);
     }

    private <T extends CalculusFieldElement<T>> void doTestPositionAngleDerivatives(final Field<T> field) {
        final FieldAbsoluteDate<T> date         = new FieldAbsoluteDate<>(field, "2003-05-01T00:00:20.000", TimeScalesFactory.getUTC());
        final FieldVector3D<T>     position     = new FieldVector3D<>(field.getZero().add(6896874.444705),  field.getZero().add(1956581.072644),  field.getZero().add(-147476.245054));
        final FieldVector3D<T>     velocity     = new FieldVector3D<>(field.getZero().add(166.816407662), field.getZero().add(-1106.783301861), field.getZero().add(-7372.745712770));
        final FieldVector3D <T>    acceleration = new FieldVector3D<>(field.getZero().add(-7.466182457944), field.getZero().add(-2.118153357345),  field.getZero().add(0.160004048437));
        final TimeStampedFieldPVCoordinates<T> pv = new TimeStampedFieldPVCoordinates<>(date, position, velocity, acceleration);
        final Frame frame = FramesFactory.getEME2000();
        final double mu   = Constants.EIGEN5C_EARTH_MU;
        final FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(pv, frame, field.getZero().add(mu));

        for (PositionAngleType type : PositionAngleType.values()) {
            final FieldKeplerianOrbit<T> rebuilt = new FieldKeplerianOrbit<>(orbit.getA(),
                                                                             orbit.getE(),
                                                                             orbit.getI(),
                                                                             orbit.getPeriapsisArgument(),
                                                                             orbit.getRightAscensionOfAscendingNode(),
                                                                             orbit.getAnomaly(type),
                                                                             orbit.getADot(),
                                                                             orbit.getEDot(),
                                                                             orbit.getIDot(),
                                                                             orbit.getPeriapsisArgumentDot(),
                                                                             orbit.getRightAscensionOfAscendingNodeDot(),
                                                                             orbit.getAnomalyDot(type),
                                                                             type, orbit.getFrame(), orbit.getDate(), orbit.getMu());
            MatcherAssert.assertThat(rebuilt.getA().getReal(),                                relativelyCloseTo(orbit.getA().getReal(),                                1));
            MatcherAssert.assertThat(rebuilt.getE().getReal(),                                relativelyCloseTo(orbit.getE().getReal(),                                1));
            MatcherAssert.assertThat(rebuilt.getI().getReal(),                                relativelyCloseTo(orbit.getI().getReal(),                                1));
            MatcherAssert.assertThat(rebuilt.getPeriapsisArgument().getReal(),                  relativelyCloseTo(orbit.getPeriapsisArgument().getReal(),                  1));
            MatcherAssert.assertThat(rebuilt.getRightAscensionOfAscendingNode().getReal(),    relativelyCloseTo(orbit.getRightAscensionOfAscendingNode().getReal(),    1));
            MatcherAssert.assertThat(rebuilt.getADot().getReal(),                             relativelyCloseTo(orbit.getADot().getReal(),                             1));
            MatcherAssert.assertThat(rebuilt.getEDot().getReal(),                             relativelyCloseTo(orbit.getEDot().getReal(),                             1));
            MatcherAssert.assertThat(rebuilt.getIDot().getReal(),                             relativelyCloseTo(orbit.getIDot().getReal(),                             1));
            MatcherAssert.assertThat(rebuilt.getPeriapsisArgumentDot().getReal(),               relativelyCloseTo(orbit.getPeriapsisArgumentDot().getReal(),               1));
            MatcherAssert.assertThat(rebuilt.getRightAscensionOfAscendingNodeDot().getReal(), relativelyCloseTo(orbit.getRightAscensionOfAscendingNodeDot().getReal(), 1));
            for (PositionAngleType type2 : PositionAngleType.values()) {
                MatcherAssert.assertThat(rebuilt.getAnomaly(type2).getReal(),    relativelyCloseTo(orbit.getAnomaly(type2).getReal(),    1));
                MatcherAssert.assertThat(rebuilt.getAnomalyDot(type2).getReal(), relativelyCloseTo(orbit.getAnomalyDot(type2).getReal(), 1));
            }
        }

    }

    private <T extends CalculusFieldElement<T>> void doTestPositionAngleHyperbolicDerivatives(final Field<T> field) {
        final FieldAbsoluteDate<T> date         = new FieldAbsoluteDate<>(field, "2003-05-01T00:00:20.000", TimeScalesFactory.getUTC());
        final FieldVector3D<T>     position     = new FieldVector3D<>(field.getZero().add(224267911.905821),  field.getZero().add(290251613.109399),  field.getZero().add(45534292.777492));
        final FieldVector3D<T>     velocity     = new FieldVector3D<>(field.getZero().add(-1494.068165293), field.getZero().add(1124.771027677), field.getZero().add(526.915286134));
        final FieldVector3D <T>    acceleration = new FieldVector3D<>(field.getZero().add(-0.001295920501), field.getZero().add(-0.002233045187),  field.getZero().add(-0.000349906292));
        final TimeStampedFieldPVCoordinates<T> pv = new TimeStampedFieldPVCoordinates<>(date, position, velocity, acceleration);
        final Frame frame = FramesFactory.getEME2000();
        final double mu   = Constants.EIGEN5C_EARTH_MU;
        final FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(pv, frame, field.getZero().add(mu));

        for (PositionAngleType type : PositionAngleType.values()) {
            final FieldKeplerianOrbit<T> rebuilt = new FieldKeplerianOrbit<>(orbit.getA(),
                                                                             orbit.getE(),
                                                                             orbit.getI(),
                                                                             orbit.getPeriapsisArgument(),
                                                                             orbit.getRightAscensionOfAscendingNode(),
                                                                             orbit.getAnomaly(type),
                                                                             orbit.getADot(),
                                                                             orbit.getEDot(),
                                                                             orbit.getIDot(),
                                                                             orbit.getPeriapsisArgumentDot(),
                                                                             orbit.getRightAscensionOfAscendingNodeDot(),
                                                                             orbit.getAnomalyDot(type),
                                                                             type, orbit.getFrame(), orbit.getDate(), orbit.getMu());
            MatcherAssert.assertThat(rebuilt.getA().getReal(),                                relativelyCloseTo(orbit.getA().getReal(),                                1));
            MatcherAssert.assertThat(rebuilt.getE().getReal(),                                relativelyCloseTo(orbit.getE().getReal(),                                1));
            MatcherAssert.assertThat(rebuilt.getI().getReal(),                                relativelyCloseTo(orbit.getI().getReal(),                                1));
            MatcherAssert.assertThat(rebuilt.getPeriapsisArgument().getReal(),                  relativelyCloseTo(orbit.getPeriapsisArgument().getReal(),                  1));
            MatcherAssert.assertThat(rebuilt.getRightAscensionOfAscendingNode().getReal(),    relativelyCloseTo(orbit.getRightAscensionOfAscendingNode().getReal(),    1));
            MatcherAssert.assertThat(rebuilt.getADot().getReal(),                             relativelyCloseTo(orbit.getADot().getReal(),                             1));
            MatcherAssert.assertThat(rebuilt.getEDot().getReal(),                             relativelyCloseTo(orbit.getEDot().getReal(),                             1));
            MatcherAssert.assertThat(rebuilt.getIDot().getReal(),                             relativelyCloseTo(orbit.getIDot().getReal(),                             1));
            MatcherAssert.assertThat(rebuilt.getPeriapsisArgumentDot().getReal(),               relativelyCloseTo(orbit.getPeriapsisArgumentDot().getReal(),               1));
            MatcherAssert.assertThat(rebuilt.getRightAscensionOfAscendingNodeDot().getReal(), relativelyCloseTo(orbit.getRightAscensionOfAscendingNodeDot().getReal(), 1));
            for (PositionAngleType type2 : PositionAngleType.values()) {
                MatcherAssert.assertThat(rebuilt.getAnomaly(type2).getReal(),    relativelyCloseTo(orbit.getAnomaly(type2).getReal(),    3));
                MatcherAssert.assertThat(rebuilt.getAnomalyDot(type2).getReal(), relativelyCloseTo(orbit.getAnomalyDot(type2).getReal(), 4));
            }
        }

    }

    private <T extends CalculusFieldElement<T>> void doTestEquatorialRetrograde(final Field<T> field) {
        FieldVector3D<T> position = new FieldVector3D<>(field.getZero().add(10000000.0), field.getZero(), field.getZero());
        FieldVector3D<T> velocity = new FieldVector3D<>(field.getZero(), field.getZero().add(-6500.0), field.getZero().add(1.0e-10));
        T r2 = position.getNorm2Sq();
        T r  = r2.sqrt();
        FieldVector3D<T> acceleration = new FieldVector3D<>(r.multiply(r2.reciprocal().multiply(-mu)), position,
                                                            field.getOne(), new FieldVector3D<>(field.getZero().add(-0.1),
                                                                                                field.getZero().add(0.2),
                                                                                                field.getZero().add(0.3)));
        FieldPVCoordinates<T> pvCoordinates = new FieldPVCoordinates<>(position, velocity, acceleration);
        FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(pvCoordinates, FramesFactory.getEME2000(),
                                                                 FieldAbsoluteDate.getJ2000Epoch(field), field.getZero().add(mu));
        Assertions.assertEquals(10637829.465, orbit.getA().getReal(), 1.0e-3);
        Assertions.assertEquals(-738.145, orbit.getADot().getReal(), 1.0e-3);
        Assertions.assertEquals(0.05995861, orbit.getE().getReal(), 1.0e-8);
        Assertions.assertEquals(-6.523e-5, orbit.getEDot().getReal(), 1.0e-8);
        Assertions.assertEquals(FastMath.PI, orbit.getI().getReal(), 2.0e-14);
        Assertions.assertEquals(-4.615e-5, orbit.getIDot().getReal(), 1.0e-8);
        Assertions.assertTrue(Double.isNaN(orbit.getHx().getReal()));
        Assertions.assertTrue(Double.isNaN(orbit.getHxDot().getReal()));
        Assertions.assertTrue(Double.isNaN(orbit.getHy().getReal()));
        Assertions.assertTrue(Double.isNaN(orbit.getHyDot().getReal()));
    }

    private <T extends CalculusFieldElement<T>> void doTestDerivativesConversionSymmetry(Field<T> field) {
        T zero = field.getZero();
        final FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field, "2003-05-01T00:01:20.000", TimeScalesFactory.getUTC());
        FieldVector3D<T> position     = new FieldVector3D<>(zero.add(6893443.400234382),
                                                            zero.add(1886406.1073757345),
                                                            zero.add(-589265.1150359757));
        FieldVector3D<T> velocity     = new FieldVector3D<>(zero.add(-281.1261461082365),
                                                            zero.add(-1231.6165642450928),
                                                            zero.add(-7348.756363469432));
        FieldVector3D<T> acceleration = new FieldVector3D<>(zero.add(-7.460341170581685),
                                                            zero.add(-2.0415957334584527),
                                                            zero.add(0.6393322823627762));
        FieldPVCoordinates<T> pvCoordinates = new FieldPVCoordinates<>( position, velocity, acceleration);
        FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(pvCoordinates, FramesFactory.getEME2000(),
                                                                 date, zero.add(Constants.EIGEN5C_EARTH_MU));
        Assertions.assertTrue(orbit.hasNonKeplerianAcceleration());
        T r2 = position.getNorm2Sq();
        T r  = r2.sqrt();
        FieldVector3D<T> keplerianAcceleration = new FieldVector3D<>(r.multiply(r2).reciprocal().multiply(orbit.getMu().negate()),
                                                                     position);
        Assertions.assertEquals(0.0101, FieldVector3D.distance(keplerianAcceleration, acceleration).getReal(), 1.0e-4);

        for (OrbitParamsType type : OrbitParamsType.values()) {
            FieldOrbit<T> converted = type.convertType(orbit);
            Assertions.assertTrue(converted.hasNonKeplerianAcceleration());
            FieldKeplerianOrbit<T> rebuilt = (FieldKeplerianOrbit<T>) OrbitParamsType.KEPLERIAN.convertType(converted);
            Assertions.assertTrue(rebuilt.hasNonKeplerianAcceleration());
            Assertions.assertEquals(orbit.getADot().getReal(),                             rebuilt.getADot().getReal(),                             3.0e-13);
            Assertions.assertEquals(orbit.getEDot().getReal(),                             rebuilt.getEDot().getReal(),                             1.0e-15);
            Assertions.assertEquals(orbit.getIDot().getReal(),                             rebuilt.getIDot().getReal(),                             1.0e-15);
            Assertions.assertEquals(orbit.getPeriapsisArgumentDot().getReal(),               rebuilt.getPeriapsisArgumentDot().getReal(),               2.0e-15);
            Assertions.assertEquals(orbit.getRightAscensionOfAscendingNodeDot().getReal(), rebuilt.getRightAscensionOfAscendingNodeDot().getReal(), 1.0e-15);
            Assertions.assertEquals(orbit.getTrueAnomalyDot().getReal(),                   rebuilt.getTrueAnomalyDot().getReal(),                   2.0e-15);
        }

    }

    private <T extends CalculusFieldElement<T>> void doTestDerivativesConversionSymmetryHyperbolic(Field<T> field) {
        T zero = field.getZero();
        final FieldAbsoluteDate<T> date = new FieldAbsoluteDate<>(field, "2003-05-01T00:00:20.000", TimeScalesFactory.getUTC());
        FieldVector3D<T> position     = new FieldVector3D<>(zero.add(224267911.905821),
                                                            zero.add(290251613.109399),
                                                            zero.add(45534292.777492));
        FieldVector3D<T> velocity     = new FieldVector3D<>(zero.add(-1494.068165293),
                                                            zero.add(1124.771027677),
                                                            zero.add(526.915286134));
        FieldVector3D<T> acceleration = new FieldVector3D<>(zero.add(-0.001295920501),
                                                            zero.add(-0.002233045187),
                                                            zero.add(-0.000349906292));
        FieldPVCoordinates<T> pvCoordinates = new FieldPVCoordinates<>( position, velocity, acceleration);
        FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(pvCoordinates, FramesFactory.getEME2000(),
                                                                 date, zero.add(Constants.EIGEN5C_EARTH_MU));
        Assertions.assertTrue(orbit.hasNonKeplerianAcceleration());
        T r2 = position.getNorm2Sq();
        T r  = r2.sqrt();
        FieldVector3D<T> keplerianAcceleration = new FieldVector3D<>(r.multiply(r2).reciprocal().multiply(orbit.getMu().negate()),
                                                                     position);
        Assertions.assertEquals(4.78e-4, FieldVector3D.distance(keplerianAcceleration, acceleration).getReal(), 1.0e-6);

        OrbitParamsType type = OrbitParamsType.CARTESIAN;
        FieldOrbit<T> converted = type.convertType(orbit);
        Assertions.assertTrue(converted.hasNonKeplerianAcceleration());
        FieldKeplerianOrbit<T> rebuilt = (FieldKeplerianOrbit<T>) OrbitParamsType.KEPLERIAN.convertType(converted);
        Assertions.assertTrue(rebuilt.hasNonKeplerianAcceleration());
        Assertions.assertEquals(orbit.getADot().getReal(),                             rebuilt.getADot().getReal(),                             3.0e-13);
        Assertions.assertEquals(orbit.getEDot().getReal(),                             rebuilt.getEDot().getReal(),                             1.0e-15);
        Assertions.assertEquals(orbit.getIDot().getReal(),                             rebuilt.getIDot().getReal(),                             1.0e-15);
        Assertions.assertEquals(orbit.getPeriapsisArgumentDot().getReal(),               rebuilt.getPeriapsisArgumentDot().getReal(),               1.0e-15);
        Assertions.assertEquals(orbit.getRightAscensionOfAscendingNodeDot().getReal(), rebuilt.getRightAscensionOfAscendingNodeDot().getReal(), 1.0e-15);
        Assertions.assertEquals(orbit.getTrueAnomalyDot().getReal(),                   rebuilt.getTrueAnomalyDot().getReal(),                   1.0e-15);

    }

    private <T extends CalculusFieldElement<T>> void doTestToString(Field<T> field) {
        FieldVector3D<T> position = new FieldVector3D<>(field.getZero().add(-29536113.0),
                                                        field.getZero().add(30329259.0),
                                                        field.getZero().add(-100125.0));
        FieldVector3D<T> velocity = new FieldVector3D<>(field.getZero().add(-2194.0),
                                                        field.getZero().add(-2141.0),
                                                        field.getZero().add(-8.0));
        FieldPVCoordinates<T> pvCoordinates = new FieldPVCoordinates<>(position, velocity);
        FieldKeplerianOrbit<T> orbit = new FieldKeplerianOrbit<>(pvCoordinates, FramesFactory.getEME2000(),
                                                                 FieldAbsoluteDate.getJ2000Epoch(field), field.getZero().add(mu));
        Assertions.assertEquals("Keplerian parameters: {a: 4.225517000282565E7; e: 0.002146216321416967; i: 0.20189257051515358; pa: 13.949966363606599; raan: -87.91788415673473; v: -151.79096272977213;}",
                            orbit.toString());
    }

    private <T extends CalculusFieldElement<T>> void doTestCopyNonKeplerianAcceleration(Field<T> field)
        {

        final Frame eme2000     = FramesFactory.getEME2000();

        // Define GEO satellite position
        final FieldVector3D<T> position = new FieldVector3D<>(field.getZero().add(42164140),
                                                              field.getZero(),
                                                              field.getZero());
        // Build PVCoodrinates starting from its position and computing the corresponding circular velocity
        final FieldPVCoordinates<T> pv  =
                        new FieldPVCoordinates<>(position,
                                                 new FieldVector3D<>(field.getZero(),
                                                                     position.getNorm().reciprocal().multiply(mu).sqrt(),
                                                                     field.getZero()));
        // Build a KeplerianOrbit in eme2000
        final FieldOrbit<T> orbit = new FieldKeplerianOrbit<>(pv, eme2000, FieldAbsoluteDate.getJ2000Epoch(field), field.getZero().add(mu));

        // Build another KeplerianOrbit as a copy of the first one
        final FieldOrbit<T> orbitCopy = new FieldKeplerianOrbit<>(orbit);

        // Shift the orbit of a time-interval
        final FieldOrbit<T> shiftedOrbit     = orbit.shiftedBy(10); // This works good
        final FieldOrbit<T> shiftedOrbitCopy = orbitCopy.shiftedBy(10); // This does not work

        Assertions.assertEquals(0.0,
                            FieldVector3D.distance(shiftedOrbit.getPosition(),
                                                   shiftedOrbitCopy.getPosition()).getReal(),
                            1.0e-10);
        Assertions.assertEquals(0.0,
                            FieldVector3D.distance(shiftedOrbit.getVelocity(),
                                                   shiftedOrbitCopy.getVelocity()).getReal(),
                            1.0e-10);

    }

    private <T extends CalculusFieldElement<T>> void doTestIssue674(Field<T> field) {
        try {
            final T zero = field.getZero();
            final FieldAbsoluteDate<T> date = FieldAbsoluteDate.getJ2000Epoch(field);
            new FieldKeplerianOrbit<>(zero.add(24464560.0), zero.add(-0.7311), zero.add(0.122138),
                                      zero.add(3.10686), zero.add(1.00681),
                                      zero.add(0.048363), PositionAngleType.MEAN,
                                      FramesFactory.getEME2000(), date, zero.add(mu));
            Assertions.fail("an exception should have been thrown");
        } catch (OrekitException oe) {
            Assertions.assertEquals(OrekitMessages.INVALID_PARAMETER_RANGE, oe.getSpecifier());
            Assertions.assertEquals("eccentricity", oe.getParts()[0]);
            Assertions.assertEquals(-0.7311, ((Double) oe.getParts()[1]).doubleValue(), Double.MIN_VALUE);
            Assertions.assertEquals(0.0, ((Double) oe.getParts()[2]).doubleValue(), Double.MIN_VALUE);
            Assertions.assertEquals(Double.POSITIVE_INFINITY, ((Double) oe.getParts()[3]).doubleValue(), Double.MIN_VALUE);
        }
    }

    private <T extends CalculusFieldElement<T>> void doTestNormalize(Field<T> field) {
        final T zero = field.getZero();
        FieldKeplerianOrbit<T> withoutDerivatives =
                        new FieldKeplerianOrbit<>(zero.newInstance(42166712.0), zero.newInstance(0.005),
                                                  zero.newInstance(1.6), zero.newInstance(-0.3),
                                                  zero.newInstance(1.25), zero.newInstance(0.4), PositionAngleType.MEAN,
                                                  FramesFactory.getEME2000(), FieldAbsoluteDate.getJ2000Epoch(field),
                                                  zero.newInstance(mu));
        FieldKeplerianOrbit<T> ref =
                        new FieldKeplerianOrbit<>(zero.newInstance(24000000.0), zero.newInstance(0.012),
                                                  zero.newInstance(1.9), zero.newInstance(-6.28),
                                                  zero.newInstance(6.28), zero.newInstance(12.56), PositionAngleType.MEAN,
                                                  FramesFactory.getEME2000(), FieldAbsoluteDate.getJ2000Epoch(field),
                                                  zero.newInstance(mu));

        FieldKeplerianOrbit<T> normalized1 = (FieldKeplerianOrbit<T>) OrbitParamsType.KEPLERIAN.normalize(withoutDerivatives, ref);
        Assertions.assertFalse(normalized1.hasNonKeplerianAcceleration());
        Assertions.assertEquals(0.0, normalized1.getA().subtract(withoutDerivatives.getA()).getReal(), 1.0e-6);
        Assertions.assertEquals(0.0, normalized1.getE().subtract(withoutDerivatives.getE()).getReal(), 1.0e-10);
        Assertions.assertEquals(0.0, normalized1.getI().subtract(withoutDerivatives.getI()).getReal(), 1.0e-10);
        Assertions.assertEquals(-MathUtils.TWO_PI, normalized1.getPeriapsisArgument().subtract(withoutDerivatives.getPeriapsisArgument()).getReal(),          1.0e-10);
        Assertions.assertEquals(+MathUtils.TWO_PI, normalized1.getRightAscensionOfAscendingNode().subtract(withoutDerivatives.getRightAscensionOfAscendingNode()).getReal(), 1.0e-10);
        Assertions.assertEquals(2 * MathUtils.TWO_PI, normalized1.getTrueAnomaly().subtract(withoutDerivatives.getTrueAnomaly()).getReal(), 1.0e-10);

        T[] p    = MathArrays.buildArray(field, 6);
        T[] pDot = MathArrays.buildArray(field, 6);
        for (int i = 0; i < pDot.length; ++i) {
            pDot[i] = zero.newInstance(i);
        }
        OrbitParamsType.KEPLERIAN.mapOrbitToArray(withoutDerivatives, PositionAngleType.TRUE, p, null);
        FieldKeplerianOrbit<T> withDerivatives = (FieldKeplerianOrbit<T>) OrbitParamsType.KEPLERIAN.mapArrayToOrbit(p, pDot,
                                                                                                              PositionAngleType.TRUE,
                                                                                                              withoutDerivatives.getDate(),
                                                                                                              withoutDerivatives.getMu(),
                                                                                                              withoutDerivatives.getFrame());
        FieldKeplerianOrbit<T> normalized2 = (FieldKeplerianOrbit<T>) OrbitParamsType.KEPLERIAN.normalize(withDerivatives, ref);
        Assertions.assertTrue(normalized2.hasNonKeplerianAcceleration());
        Assertions.assertEquals(0.0, normalized2.getA().subtract(withDerivatives.getA()).getReal(),          1.0e-6);
        Assertions.assertEquals(0.0, normalized2.getE().subtract(withDerivatives.getE()).getReal(), 1.0e-10);
        Assertions.assertEquals(0.0, normalized2.getI().subtract(withDerivatives.getI()).getReal(), 1.0e-10);
        Assertions.assertEquals(-MathUtils.TWO_PI, normalized2.getPeriapsisArgument().subtract(withDerivatives.getPeriapsisArgument()).getReal(), 1.0e-10);
        Assertions.assertEquals(+MathUtils.TWO_PI, normalized2.getRightAscensionOfAscendingNode().subtract(withDerivatives.getRightAscensionOfAscendingNode()).getReal(), 1.0e-10);
        Assertions.assertEquals(2 * MathUtils.TWO_PI, normalized2.getTrueAnomaly().subtract(withDerivatives.getTrueAnomaly()).getReal(), 1.0e-10);
        Assertions.assertEquals(0.0, normalized2.getADot().subtract(withDerivatives.getADot()).getReal(),          1.0e-6);
        Assertions.assertEquals(0.0, normalized2.getEDot().subtract(withDerivatives.getEDot()).getReal(), 1.0e-10);
        Assertions.assertEquals(0.0, normalized2.getIDot().subtract(withDerivatives.getIDot()).getReal(), 1.0e-10);
        Assertions.assertEquals(0.0, normalized2.getPeriapsisArgumentDot().subtract(withDerivatives.getPeriapsisArgumentDot()).getReal(),          1.0e-10);
        Assertions.assertEquals(0.0, normalized2.getRightAscensionOfAscendingNodeDot().subtract(withDerivatives.getRightAscensionOfAscendingNodeDot()).getReal(), 1.0e-10);
        Assertions.assertEquals(0.0, normalized2.getTrueAnomalyDot().subtract(withDerivatives.getTrueAnomalyDot()).getReal(), 1.0e-10);

    }

    @Test
    void testGetPositionVelocity() {
        final Orbit orbit =
                new KeplerianOrbit(new PVCoordinates(new Vector3D(1, 0.1, 10),
                        new Vector3D(-1, -0.1, 10), new Vector3D(10, 1.0, 100)),
                        FramesFactory.getEME2000(), AbsoluteDate.J2000_EPOCH, 1.);
        final FieldOrbit<Binary64> fieldOrbit = new FieldKeplerianOrbit<>(Binary64Field.getInstance(), orbit);
        Assertions.assertArrayEquals(fieldOrbit.getPosition().toArray(), fieldOrbit.getPosition(orbit.getFrame()).toArray());
        Assertions.assertArrayEquals(fieldOrbit.getVelocity().toArray(), fieldOrbit.getVelocity(orbit.getFrame()).toArray());
    }

    @Test
    void testGetPVCoordinates() {
        final Orbit orbit =
                new KeplerianOrbit(new PVCoordinates(new Vector3D(1, 0.1, 10),
                        new Vector3D(-1, -0.1, 10), new Vector3D(10, 1.0, 100)),
                        FramesFactory.getEME2000(), AbsoluteDate.J2000_EPOCH, 1.);
        final Frame frame = FramesFactory.getGCRF();
        final FieldOrbit<Binary64> fieldOrbit = new FieldKeplerianOrbit<>(Binary64Field.getInstance(), orbit);
        final PVCoordinates pv = fieldOrbit.getPVCoordinates(frame).toPVCoordinates();
        Assertions.assertArrayEquals(pv.getPosition().toArray(), fieldOrbit.getPosition(frame).toVector3D().toArray(), 1e-10);
        Assertions.assertArrayEquals(pv.getVelocity().toArray(), fieldOrbit.getVelocity(frame).toVector3D().toArray());
    }
    /** Elliptical orbits with reference apsides radii (m).
     * @return arguments: a, e, i, pa, raan, anomaly, anomaly type, periapsis radius, apoapsis radius
     */
    private static Stream<Arguments> ellipticalApsides() {
        return Stream.of(
            Arguments.of(24464560.0, 0.7311, 0.122138, 3.10686, 1.00681, 0.048363, PositionAngleType.MEAN,
                         6578520.184, 42350599.816),
            Arguments.of(7200000.0, 0.001, 1.0, 0.5, 0.3, 2.0, PositionAngleType.TRUE,
                         7192800.0, 7207200.0),
            Arguments.of(42166712.0, 0.9, 0.2, 1.0, 2.0, 3.0, PositionAngleType.ECCENTRIC,
                         4216671.2, 80116752.8));
    }

    /** Hyperbolic orbits with reference periapsis radius (m).
     * @return arguments: a, e, i, pa, raan, anomaly, anomaly type, periapsis radius
     */
    private static Stream<Arguments> hyperbolicApsides() {
        return Stream.of(
            Arguments.of(-42166712.0, 1.9, 0.5, 0.01, -0.02, 5.300, PositionAngleType.MEAN, 37950040.8),
            Arguments.of(-7000000.0, 1.0001, 0.3, 0.2, 0.1, 0.5, PositionAngleType.TRUE, 700.0));
    }
    @ParameterizedTest
    @MethodSource("ellipticalApsides")
    void testPeriapsisElliptical(final double a, final double e, final double i,
                                 final double pa, final double raan, final double anomaly,
                                 final PositionAngleType type,
                                 final double periapsis, final double apoapsis) {
        final FieldKeplerianOrbit<Binary64> orbit = new FieldKeplerianOrbit<>(Binary64Field.getInstance(),
                new KeplerianOrbit(a, e, i, pa, raan, anomaly, type, FramesFactory.getEME2000(), AbsoluteDate.J2000_EPOCH, mu));
        Assertions.assertEquals(periapsis, orbit.getPeriapsisRadius().getReal(), 1.0e-11 * periapsis);
    }

    @ParameterizedTest
    @MethodSource("ellipticalApsides")
    void testApoapsisElliptical(final double a, final double e, final double i,
                                final double pa, final double raan, final double anomaly,
                                final PositionAngleType type,
                                final double periapsis, final double apoapsis) {
        final FieldKeplerianOrbit<Binary64> orbit = new FieldKeplerianOrbit<>(Binary64Field.getInstance(),
                new KeplerianOrbit(a, e, i, pa, raan, anomaly, type, FramesFactory.getEME2000(), AbsoluteDate.J2000_EPOCH, mu));
        Assertions.assertEquals(apoapsis, orbit.getApoapsisRadius().getReal(), 1.0e-11 * apoapsis);
    }

    @ParameterizedTest
    @MethodSource("hyperbolicApsides")
    void testPeriapsisHyperbolic(final double a, final double e, final double i,
                                 final double pa, final double raan, final double anomaly,
                                 final PositionAngleType type, final double periapsis) {
        final FieldKeplerianOrbit<Binary64> orbit = new FieldKeplerianOrbit<>(Binary64Field.getInstance(),
                new KeplerianOrbit(a, e, i, pa, raan, anomaly, type, FramesFactory.getEME2000(), AbsoluteDate.J2000_EPOCH, mu));
        Assertions.assertFalse(orbit.isElliptical());
        Assertions.assertEquals(periapsis, orbit.getPeriapsisRadius().getReal(), 1.0e-11 * periapsis);
    }

    @ParameterizedTest
    @MethodSource("hyperbolicApsides")
    void testApoapsisHyperbolic(final double a, final double e, final double i,
                                final double pa, final double raan, final double anomaly,
                                final PositionAngleType type, final double periapsis) {
        // hyperbolic orbits have no apoapsis
        final FieldKeplerianOrbit<Binary64> orbit = new FieldKeplerianOrbit<>(Binary64Field.getInstance(),
                new KeplerianOrbit(a, e, i, pa, raan, anomaly, type, FramesFactory.getEME2000(), AbsoluteDate.J2000_EPOCH, mu));
        final OrekitException exception =
                Assertions.assertThrows(OrekitException.class, orbit::getApoapsisRadius);
        Assertions.assertEquals(OrekitMessages.HYPERBOLIC_ORBIT_DOES_NOT_HAVE_AN_APOAPSIS,
                                exception.getSpecifier());
    }
}
