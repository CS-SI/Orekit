/* Copyright 2022-2025 Romain Serra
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
package org.orekit.propagation.semianalytical.dsst.forces;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.hipparchus.complex.Complex;
import org.hipparchus.complex.ComplexField;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.hipparchus.util.FastMath;
import org.hipparchus.util.MathArrays;
import org.hipparchus.util.MathUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.orekit.attitudes.FrameAlignedProvider;
import org.orekit.forces.ForceModel;
import org.orekit.frames.FramesFactory;
import org.orekit.orbits.EquinoctialOrbit;
import org.orekit.orbits.FieldEquinoctialOrbit;
import org.orekit.orbits.FieldOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.propagation.FieldSpacecraftState;
import org.orekit.propagation.PropagationType;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.semianalytical.dsst.utilities.AuxiliaryElements;
import org.orekit.propagation.semianalytical.dsst.utilities.FieldAuxiliaryElements;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.Constants;
import org.orekit.utils.ParameterDriver;

import java.util.Collections;
import java.util.List;

class AbstractGaussianContributionTest {

    /** Central attraction coefficient of the short-period tests. */
    private static final double MU = Constants.EIGEN5C_EARTH_MU;

    /** Semi-major axis of the short-period tests. */
    private static final double A = 7.0e6;

    @Test
    @DisplayName("Coverage test for attitude building when not depending on rate")
    void testGetMeanElementRateWhenNotDependingOnAttitudeRate() {
        testTemplateGetMeanElementRate(false);
    }

    @Test
    @DisplayName("Coverage test for attitude building when depending on rate")
    void testGetMeanElementRateWhenDependingOnAttitudeRate() {
        testTemplateGetMeanElementRate(true);
    }

    void testTemplateGetMeanElementRate(final boolean dependsOnAttitudeRate) {
        // GIVEN
        final double mu = Constants.EIGEN5C_EARTH_MU;
        final EquinoctialOrbit orbit = new EquinoctialOrbit(7e6, 0., 0.001, 0.01, 0., 0., PositionAngleType.ECCENTRIC,
                FramesFactory.getGCRF(), AbsoluteDate.ARBITRARY_EPOCH, mu);
        final ForceModel mockedForce = Mockito.mock(ForceModel.class);
        Mockito.when(mockedForce.dependsOnAttitudeRate()).thenReturn(dependsOnAttitudeRate);
        Mockito.when(mockedForce.acceleration(Mockito.any(SpacecraftState.class), Mockito.any())).thenReturn(Vector3D.ZERO);
        final TestContribution testContribution = new TestContribution("", 1., mockedForce,
                mu);
        final SpacecraftState state = new SpacecraftState(orbit);
        final AuxiliaryElements elements = new AuxiliaryElements(orbit, 1);
        testContribution.registerAttitudeProvider(new FrameAlignedProvider(orbit.getFrame()));
        // WHEN
        final double[] rates = testContribution.getMeanElementRate(state, elements, new double[1]);
        // THEN
        Assertions.assertEquals(6, rates.length);
    }

    @Test
    @DisplayName("Coverage test for Field attitude building when depending on rate")
    void testFieldGetMeanElementRateWhenDependingOnAttitudeRate() {
        testTemplateFieldGetMeanElementRate(true);
    }

    @Test
    @DisplayName("Coverage test for Field attitude building when not depending on rate")
    void testFieldGetMeanElementRateWhenNotDependingOnAttitudeRate() {
        testTemplateFieldGetMeanElementRate(false);
    }

    @SuppressWarnings("unchecked")
    void testTemplateFieldGetMeanElementRate(final boolean dependsOnAttitudeRate) {
        // GIVEN
        final Field<Complex> field = ComplexField.getInstance();
        final double mu = Constants.EIGEN5C_EARTH_MU;
        final EquinoctialOrbit orbit = new EquinoctialOrbit(7e6, 0., 0.001, 0.01, 0., 0., PositionAngleType.ECCENTRIC,
                FramesFactory.getGCRF(), AbsoluteDate.ARBITRARY_EPOCH, mu);
        final FieldOrbit<Complex> fieldOrbit = new FieldEquinoctialOrbit<>(field, orbit);
        final ForceModel mockedForce = Mockito.mock(ForceModel.class);
        Mockito.when(mockedForce.dependsOnAttitudeRate()).thenReturn(dependsOnAttitudeRate);
        Mockito.when(mockedForce.acceleration(Mockito.any(FieldSpacecraftState.class), Mockito.any()))
                .thenReturn(FieldVector3D.getZero(field));
        final TestContribution testContribution = new TestContribution("", 1., mockedForce,
                mu);
        final FieldAuxiliaryElements<Complex> elements = new FieldAuxiliaryElements<>(fieldOrbit, 1);
        testContribution.registerAttitudeProvider(new FrameAlignedProvider(orbit.getFrame()));
        final Complex[] parameters = MathArrays.buildArray(field, 1);
        parameters[0] = field.getOne();
        // WHEN
        final Complex[] rates = testContribution.getMeanElementRate(new FieldSpacecraftState<>(fieldOrbit), elements, parameters);
        // THEN
        Assertions.assertEquals(6, rates.length);
    }

    @Test
    void testShortPeriodFourierCoefficientsAfterOrderSelection() {
        // on a circular orbit, a semi-major axis rate c exp(z cos L) has the Fourier coefficients
        // Cʲ = 2 c Iⱼ(z), so the short-period coefficient of sin jL is 2 c Iⱼ(z) / (j n);
        // the mean rates are computed first, which selects the Gauss order as a propagation does;
        // at z = 5 the remaining error is that of the 48 points Gauss-Legendre rule
        final double amplitude = 1.0e-6;
        final double[] zs         = { 1.0, 5.0 };
        final double[] tolerances = { 1.0e-14, 1.0e-8 };
        for (int iz = 0; iz < zs.length; ++iz) {
            final double z = zs[iz];
            final EquinoctialOrbit orbit = circularOrbit();
            final DragThresholdContribution contribution = new DragThresholdContribution(tangentialRate(amplitude, z));
            contribution.registerAttitudeProvider(new FrameAlignedProvider(orbit.getFrame()));
            final double[] parameters = new double[] { orbit.getMu() };
            final AuxiliaryElements aux = new AuxiliaryElements(orbit, 1);
            contribution.getMeanElementRate(new SpacecraftState(orbit), aux, parameters);
            final ShortPeriodTerms spt =
                            contribution.initializeShortPeriodTerms(aux, PropagationType.OSCULATING, parameters).get(0);
            contribution.updateShortPeriodTerms(parameters, new SpacecraftState(orbit));
            final double n = orbit.getKeplerianMeanMotion();
            for (int j = 1; j <= 12; ++j) {
                final String key = "full-turn-s[" + j + "]";
                final double[] s = spt.getCoefficients(orbit.getDate(), Collections.singleton(key)).get(key);
                Assertions.assertEquals(2 * amplitude * besselI(j, z) / (j * n), s[0], tolerances[iz] * amplitude / n);
            }
        }
    }

    @Test
    void testFieldShortPeriodFourierCoefficientsAfterOrderSelection() {
        final double amplitude = 1.0e-6;
        final Field<Binary64> field = Binary64Field.getInstance();
        final double[] zs         = { 1.0, 5.0 };
        final double[] tolerances = { 1.0e-14, 1.0e-8 };
        for (int iz = 0; iz < zs.length; ++iz) {
            final double z = zs[iz];
            final FieldEquinoctialOrbit<Binary64> orbit = new FieldEquinoctialOrbit<>(field, circularOrbit());
            final DragThresholdContribution contribution = new DragThresholdContribution(tangentialRate(amplitude, z));
            contribution.registerAttitudeProvider(new FrameAlignedProvider(orbit.getFrame()));
            final Binary64[] parameters = MathArrays.buildArray(field, 1);
            parameters[0] = orbit.getMu();
            final FieldAuxiliaryElements<Binary64> aux = new FieldAuxiliaryElements<>(orbit, 1);
            contribution.getMeanElementRate(new FieldSpacecraftState<>(orbit), aux, parameters);
            final FieldShortPeriodTerms<Binary64> spt =
                            contribution.initializeShortPeriodTerms(aux, PropagationType.OSCULATING, parameters).get(0);
            contribution.updateShortPeriodTerms(parameters, new FieldSpacecraftState<>(orbit));
            final double n = orbit.getKeplerianMeanMotion().getReal();
            for (int j = 1; j <= 12; ++j) {
                final String key = "full-turn-s[" + j + "]";
                final Binary64[] s = spt.getCoefficients(orbit.getDate(), Collections.singleton(key)).get(key);
                Assertions.assertEquals(2 * amplitude * besselI(j, z) / (j * n), s[0].getReal(), tolerances[iz] * amplitude / n);
            }
        }
    }

    private static EquinoctialOrbit circularOrbit() {
        return new EquinoctialOrbit(7.0e6, 0.0, 0.0, 0.1, -0.2, 0.3, PositionAngleType.MEAN,
                                    FramesFactory.getGCRF(), AbsoluteDate.ARBITRARY_EPOCH, Constants.EIGEN5C_EARTH_MU);
    }

    /** Modified Bessel function of the first kind Iⱼ(z), from its power series. */
    private static double besselI(final int j, final double z) {
        double term = 1;
        for (int m = 1; m <= j; ++m) {
            term *= z / (2 * m);
        }
        double sum = term;
        for (int m = 1; m < 60; ++m) {
            term *= z * z / (4.0 * m * (m + j));
            sum  += term;
        }
        return sum;
    }

    /**
     * Tangential force giving a circular orbit the semi-major axis rate c exp(z cos L),
     * L the true longitude: da/dt = 2 T / n for a tangential acceleration T.
     */
    @SuppressWarnings("unchecked")
    private static ForceModel tangentialRate(final double c, final double z) {
        final ForceModel force = Mockito.mock(ForceModel.class);
        Mockito.when(force.acceleration(Mockito.any(SpacecraftState.class), Mockito.any()))
               .thenAnswer(invocation -> tangentialAcceleration(((SpacecraftState) invocation.getArgument(0)).getOrbit().getPVCoordinates().getVelocity(),
                                                                ((SpacecraftState) invocation.getArgument(0)).getOrbit().getLv(),
                                                                ((SpacecraftState) invocation.getArgument(0)).getOrbit().getKeplerianMeanMotion(),
                                                                c, z));
        Mockito.when(force.acceleration(Mockito.any(FieldSpacecraftState.class), Mockito.any()))
               .thenAnswer(invocation -> {
                   final FieldSpacecraftState<Binary64> state = invocation.getArgument(0);
                   return new FieldVector3D<>(Binary64Field.getInstance(),
                                              tangentialAcceleration(state.getOrbit().getPVCoordinates().getVelocity().toVector3D(),
                                                                     state.getOrbit().getLv().getReal(),
                                                                     state.getOrbit().getKeplerianMeanMotion().getReal(),
                                                                     c, z));
               });
        return force;
    }

    private static Vector3D tangentialAcceleration(final Vector3D velocity, final double lv, final double n,
                                                   final double c, final double z) {
        return new Vector3D(0.5 * n * c * FastMath.exp(z * FastMath.cos(lv)), velocity.normalize());
    }

    /** Contribution integrated over a full turn of true longitude, with the threshold of the drag contribution. */
    private static class DragThresholdContribution extends AbstractGaussianContribution {

        DragThresholdContribution(final ForceModel contribution) {
            super("full-turn-", 6.0e-10, contribution, Constants.EIGEN5C_EARTH_MU);
        }

        @Override
        protected List<ParameterDriver> getParametersDriversWithoutMu() {
            return Collections.emptyList();
        }

        @Override
        protected double[] getLLimits(final SpacecraftState state, final AuxiliaryElements auxiliaryElements) {
            return new double[] { -FastMath.PI, FastMath.PI };
        }

        @Override
        protected <T extends CalculusFieldElement<T>> T[] getLLimits(final FieldSpacecraftState<T> state,
                                                                     final FieldAuxiliaryElements<T> auxiliaryElements) {
            final T[] limits = MathArrays.buildArray(state.getDate().getField(), 2);
            limits[0] = state.getDate().getField().getZero().getPi().negate();
            limits[1] = state.getDate().getField().getZero().getPi();
            return limits;
        }
    }

    private static class TestContribution extends AbstractGaussianContribution {

        protected TestContribution(String coefficientsKeyPrefix, double threshold, ForceModel contribution, double mu) {
            super(coefficientsKeyPrefix, threshold, contribution, mu);
        }

        @Override
        protected List<ParameterDriver> getParametersDriversWithoutMu() {
            return Collections.emptyList();
        }

        @Override
        protected double[] getLLimits(SpacecraftState state, AuxiliaryElements auxiliaryElements) {
            return new double[] {0., 1.};
        }

        @Override
        protected <T extends CalculusFieldElement<T>> T[] getLLimits(FieldSpacecraftState<T> state, FieldAuxiliaryElements<T> auxiliaryElements) {
            final Field<T> field = state.getDate().getField();
            final T[] array = MathArrays.buildArray(field, 2);
            array[0] = field.getZero();
            array[1] = field.getOne();
            return array;

        }
    }

    @Test
    void testConstantRateHasNoShortPeriod() {
        // F - <F> = 0 for a constant rate, so the semi-major axis and the mean longitude
        // have no short-period variation
        final double rate = 1.0e-3;
        for (final double e : new double[] { 0.01, 0.1 }) {
            final double[][] eta = shortPeriods(prescribedSmaRate(rate, 0.0), 0.8 * e, -0.6 * e);
            final double scale = rate / meanMotion();
            for (final double[] etaAtLambda : eta) {
                Assertions.assertEquals(0.0, etaAtLambda[0], 1.0e-12 * scale);
                Assertions.assertEquals(0.0, etaAtLambda[5], 1.0e-12 * scale / A);
            }
        }
    }

    @Test
    void testCosineRateShortPeriodIsClosedForm() {
        // n dη/dλ = F - <F> with F = cos L for the semi-major axis and 0 for the mean longitude,
        // whose own equation gains -(3/2)(n/a) η_a; the closed form solution, in the eccentric
        // longitude F, is η_a = (P sin F + Q cos F + hB/2) / n, with P = 1 - k² - h²/(1 + B),
        // Q = B h k / (1 + B), and η_λ = -3 (G - (kP - 3hQ)/4) / (2 a n), with G the zero-mean
        // antiderivative of n η_a dλ/dF (Maxima-checked)
        final double amplitude = 1.0e-3;
        for (final double e : new double[] { 0.01, 0.1 }) {
            final double k = 0.8 * e;
            final double h = -0.6 * e;
            final double[][] eta = shortPeriods(prescribedSmaRate(0.0, amplitude), k, h);
            final double scale = amplitude / meanMotion();
            for (int m = 0; m < eta.length; ++m) {
                final double[] expected = cosineRateClosedForm(k, h, lambda(m), amplitude);
                Assertions.assertEquals(expected[0], eta[m][0], 1.0e-12 * scale);
                Assertions.assertEquals(expected[1], eta[m][5], 1.0e-12 * scale / A);
            }
        }
    }

    @Test
    void testFieldCosineRateShortPeriodIsClosedForm() {
        final double amplitude = 1.0e-3;
        final Field<Binary64> field = Binary64Field.getInstance();
        for (final double e : new double[] { 0.01, 0.1 }) {
            final double k = 0.8 * e;
            final double h = -0.6 * e;
            final ForceModel force = prescribedSmaRate(0.0, amplitude);
            final FullTurnContribution contribution = new FullTurnContribution(force, MU);
            contribution.registerAttitudeProvider(new FrameAlignedProvider(FramesFactory.getGCRF()));
            final Binary64[] parameters = MathArrays.buildArray(field, 1);
            parameters[0] = new Binary64(MU);
            final FieldOrbit<Binary64> mean = new FieldEquinoctialOrbit<>(field, meanOrbit(k, h, 0.3));
            final FieldShortPeriodTerms<Binary64> spt =
                            contribution.initializeShortPeriodTerms(new FieldAuxiliaryElements<>(mean, 1),
                                                                    PropagationType.OSCULATING, parameters).get(0);
            contribution.updateShortPeriodTerms(parameters, new FieldSpacecraftState<>(mean));
            final double scale = amplitude / meanMotion();
            for (int m = 0; m < 16; ++m) {
                final Binary64[] eta = spt.value(new FieldEquinoctialOrbit<>(field, meanOrbit(k, h, lambda(m))));
                final double[] expected = cosineRateClosedForm(k, h, lambda(m), amplitude);
                Assertions.assertEquals(expected[0], eta[0].getReal(), 1.0e-12 * scale);
                Assertions.assertEquals(expected[1], eta[5].getReal(), 1.0e-12 * scale / A);
            }
        }
    }

    private static double meanMotion() {
        return FastMath.sqrt(MU / (A * A * A));
    }

    private static double lambda(final int m) {
        return 0.1 + MathUtils.TWO_PI * m / 16;
    }

    private static EquinoctialOrbit meanOrbit(final double k, final double h, final double lambda) {
        return new EquinoctialOrbit(A, k, h, 0.1, -0.2, lambda, PositionAngleType.MEAN,
                                    FramesFactory.getGCRF(), AbsoluteDate.ARBITRARY_EPOCH, MU);
    }

    /** Short-period variations at 16 mean longitudes, coefficients computed at mean longitude 0.3. */
    private static double[][] shortPeriods(final ForceModel force, final double k, final double h) {
        final FullTurnContribution contribution = new FullTurnContribution(force, MU);
        contribution.registerAttitudeProvider(new FrameAlignedProvider(FramesFactory.getGCRF()));
        final EquinoctialOrbit mean = meanOrbit(k, h, 0.3);
        final ShortPeriodTerms spt =
                        contribution.initializeShortPeriodTerms(new AuxiliaryElements(mean, 1),
                                                                PropagationType.OSCULATING, new double[] { MU }).get(0);
        contribution.updateShortPeriodTerms(new double[] { MU }, new SpacecraftState(mean));
        final double[][] eta = new double[16][];
        for (int m = 0; m < eta.length; ++m) {
            eta[m] = spt.value(meanOrbit(k, h, lambda(m)));
        }
        return eta;
    }

    /** Closed-form η_a and η_λ for a semi-major axis rate amplitude × cos L. */
    private static double[] cosineRateClosedForm(final double k, final double h, final double lambda,
                                                 final double amplitude) {
        // eccentric longitude from Kepler's equation λ = F - k sin F + h cos F
        double f = lambda;
        for (int i = 0; i < 50; ++i) {
            f -= (f - k * FastMath.sin(f) + h * FastMath.cos(f) - lambda) / (1 - k * FastMath.cos(f) - h * FastMath.sin(f));
        }
        final double sF = FastMath.sin(f);
        final double cF = FastMath.cos(f);
        final double bigB = FastMath.sqrt(1 - k * k - h * h);
        final double b    = 1 / (1 + bigB);
        final double p    = 1 - k * k - b * h * h;
        final double q    = b * bigB * h * k;
        final double r    = h * bigB / 2;
        final double g    = -p * cF + q * sF - (k * p + h * q) * sF * sF / 2 + (h * p - k * q) * sF * cF / 2 -
                            k * r * sF + h * r * cF;
        final double n    = meanMotion();
        return new double[] {
            amplitude * (p * sF + q * cF + r) / n,
            -3 * amplitude * (g - (k * p - 3 * h * q) / 4) / (2 * A * n)
        };
    }

    /**
     * Force giving the semi-major axis the rate c0 + c1 cos L (L the true longitude)
     * and the mean longitude no rate at all.
     */
    @SuppressWarnings("unchecked")
    private static ForceModel prescribedSmaRate(final double c0, final double c1) {
        final ForceModel force = Mockito.mock(ForceModel.class);
        Mockito.when(force.acceleration(Mockito.any(SpacecraftState.class), Mockito.any()))
               .thenAnswer(invocation -> prescribedAcceleration(((SpacecraftState) invocation.getArgument(0)).getOrbit(),
                                                                c0, c1));
        Mockito.when(force.acceleration(Mockito.any(FieldSpacecraftState.class), Mockito.any()))
               .thenAnswer(invocation -> {
                   final FieldOrbit<Binary64> orbit = ((FieldSpacecraftState<Binary64>) invocation.getArgument(0)).getOrbit();
                   return new FieldVector3D<>(Binary64Field.getInstance(), prescribedAcceleration(orbit.toOrbit(), c0, c1));
               });
        return force;
    }

    private static Vector3D prescribedAcceleration(final Orbit orbit, final double c0, final double c1) {
        // the acceleration in the plane of the gradients of a and λ with respect to velocity
        // that gives the prescribed da/dt and dλ/dt = 0
        final double[][] jacobian = new double[6][6];
        new EquinoctialOrbit(orbit).getJacobianWrtCartesian(PositionAngleType.MEAN, jacobian);
        final Vector3D wa  = new Vector3D(jacobian[0][3], jacobian[0][4], jacobian[0][5]);
        final Vector3D wl  = new Vector3D(jacobian[5][3], jacobian[5][4], jacobian[5][5]);
        final double   aa  = wa.dotProduct(wa);
        final double   al  = wa.dotProduct(wl);
        final double   ll  = wl.dotProduct(wl);
        final double   det = aa * ll - al * al;
        final double   rate = c0 + c1 * FastMath.cos(orbit.getLv());
        return new Vector3D(rate * ll / det, wa, -rate * al / det, wl);
    }

    /** Contribution integrated over a full turn of true longitude. */
    private static class FullTurnContribution extends AbstractGaussianContribution {

        FullTurnContribution(final ForceModel contribution, final double mu) {
            super("full-turn-", 6.0e-10, contribution, mu);
        }

        @Override
        protected List<ParameterDriver> getParametersDriversWithoutMu() {
            return Collections.emptyList();
        }

        @Override
        protected double[] getLLimits(final SpacecraftState state, final AuxiliaryElements auxiliaryElements) {
            return new double[] { -FastMath.PI, FastMath.PI };
        }

        @Override
        protected <T extends CalculusFieldElement<T>> T[] getLLimits(final FieldSpacecraftState<T> state,
                                                                     final FieldAuxiliaryElements<T> auxiliaryElements) {
            final T[] limits = MathArrays.buildArray(state.getDate().getField(), 2);
            limits[0] = state.getDate().getField().getZero().getPi().negate();
            limits[1] = state.getDate().getField().getZero().getPi();
            return limits;
        }
    }

}
