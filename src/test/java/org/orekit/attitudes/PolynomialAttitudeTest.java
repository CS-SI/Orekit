/* Copyright 2026 rocca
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
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.orekit.errors.OrekitIllegalArgumentException;
import org.orekit.frames.Frame;
import org.orekit.frames.FramesFactory;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;

class PolynomialAttitudeTest {

    @Test
    void testPolynomialKinematics() {
        final Frame frame = FramesFactory.getGCRF();
        final AbsoluteDate start = AbsoluteDate.J2000_EPOCH;
        final double duration = 20.0;
        final AttitudeProvider base = new FrameAlignedProvider(frame);
        final Binary64Field field = Binary64Field.getInstance();
        // Unnormalized quaternion (1, 0, 0, f), with f a quadratic polynomial.
        final double[][] coefficients = {
            { 1.0, 0.0, 0.0, 0.25 },
            { 0.0, 0.0, 0.0, 0.40 },
            { 0.0, 0.0, 0.0, 0.15 }
        };
        for (final PolynomialAttitude.Basis basis : PolynomialAttitude.Basis.values()) {
            final PolynomialAttitude law = new PolynomialAttitude(base, start, duration, basis, coefficients);
            Assertions.assertSame(base, law.getUnderlyingAttitudeProvider());
            // Express the reference polynomial as f = a + b*tau + c*tau^2.
            final double a;
            final double c;
            switch (basis) {
                case MONOMIAL:
                    a = 0.25;
                    c = 0.15;
                    break;
                case CHEBYSHEV:
                    a = 0.25 - 0.15;
                    c = 2.0 * 0.15;
                    break;
                case LEGENDRE:
                    a = 0.25 - 0.5 * 0.15;
                    c = 1.5 * 0.15;
                    break;
                default:
                    throw new AssertionError(basis);
            }
            final double b = 0.40;
            final boolean monomial = basis == PolynomialAttitude.Basis.MONOMIAL;
            final double scale = (monomial ? 1.0 : 2.0) / duration;
            // Include both endpoints, where the polynomial derivatives must still be used.
            for (final double dt : new double[] { 0.0, 1.0, 7.0, 10.0, 19.0, duration }) {
                final double tau = (monomial ? 0.0 : -1.0) + scale * dt;
                final double f = a + b * tau + c * tau * tau;
                final double fDot = scale * (b + 2.0 * c * tau);
                final double fDotDot = 2.0 * c * scale * scale;
                final double denominator = 1.0 + f * f;
                // The normalized quaternion represents a frame rotation of 2 atan(f).
                final Rotation rotation = new Rotation(Vector3D.PLUS_K, 2.0 * FastMath.atan(f),
                                                       RotationConvention.FRAME_TRANSFORM);
                final Vector3D spin = Vector3D.PLUS_K.scalarMultiply(2.0 * fDot / denominator);
                final Vector3D acceleration = Vector3D.PLUS_K.scalarMultiply(
                        2.0 * fDotDot / denominator - 4.0 * f * fDot * fDot / (denominator * denominator));
                final AbsoluteDate date = start.shiftedBy(dt);
                final Attitude expected = new Attitude(date, frame, rotation, spin, acceleration);
                checkAttitude(expected, law.getAttitude(null, date, frame));
                checkAttitude(expected, law.getAttitude(null, new FieldAbsoluteDate<>(field, date), frame).toAttitude());
            }
        }
    }

    @Test
    void testGeneralQuaternionKinematics() {
        final Frame frame = FramesFactory.getGCRF();
        final AbsoluteDate start = AbsoluteDate.J2000_EPOCH;
        final double duration = 8.0;
        final AttitudeProvider base = new FrameAlignedProvider(frame);
        final Binary64Field field = Binary64Field.getInstance();
        final PolynomialAttitude law = new PolynomialAttitude(base, start, duration,
                PolynomialAttitude.Basis.MONOMIAL, new double[][] {
                    { 1.0, 0.1, -0.2, 0.3 },
                    { 0.2, 0.0,  0.4, 0.0 },
                    { 0.0, 0.3,  0.0, -0.15 }
                });
        for (final double dt : new double[] { 0.0, 1.0, 3.0, 6.0, duration }) {
            final double tau = dt / duration;
            // Evaluate the unnormalized quaternion and its time derivatives analytically.
            final double p0 = 1.0 + 0.2 * tau;
            final double p0Dot = 0.2 / duration;
            final Vector3D p = new Vector3D(0.1 + 0.3 * tau * tau, -0.2 + 0.4 * tau,
                                            0.3 - 0.15 * tau * tau);
            final Vector3D pDot = new Vector3D(0.6 * tau / duration, 0.4 / duration,
                                               -0.3 * tau / duration);
            final Vector3D pDotDot = new Vector3D(0.6 / (duration * duration), 0.0,
                                                  -0.3 / (duration * duration));
            final double normSq = p0 * p0 + p.getNormSq();
            final double normSqDot = 2.0 * (p0 * p0Dot + p.dotProduct(pDot));
            // Use the unnormalized quaternion directly; no automatic differentiation.
            final Vector3D spin = pDot.scalarMultiply(p0).subtract(p.scalarMultiply(p0Dot))
                                      .subtract(p.crossProduct(pDot)).scalarMultiply(2.0 / normSq);
            final Vector3D acceleration = pDotDot.scalarMultiply(p0).subtract(p.crossProduct(pDotDot))
                                                 .scalarMultiply(2.0 / normSq)
                                                 .subtract(spin.scalarMultiply(normSqDot / normSq));
            final Rotation rotation = new Rotation(p0, p.getX(), p.getY(), p.getZ(), true);
            final AbsoluteDate date = start.shiftedBy(dt);
            final Attitude expected = new Attitude(date, frame, rotation, spin, acceleration);
            checkAttitude(expected, law.getAttitude(null, date, frame));
            checkAttitude(expected, law.getAttitude(null, new FieldAbsoluteDate<>(field, date), frame).toAttitude());
        }
    }

    @Test
    void testCompositionWithMovingUnderlying() {
        final Frame frame = FramesFactory.getGCRF();
        final AbsoluteDate start = AbsoluteDate.J2000_EPOCH;
        final double duration = 20.0;
        final AttitudeProvider base = new SpinStabilized(
                new SpinStabilized(new FrameAlignedProvider(frame), start, Vector3D.PLUS_I, 0.05),
                start, Vector3D.PLUS_J, 0.03);
        final PolynomialAttitude law = new PolynomialAttitude(base, start, duration,
                PolynomialAttitude.Basis.MONOMIAL, new double[][] {
                    { 1.0, 0.0, 0.0, 0.2 },
                    { 0.0, 0.0, 0.0, 0.5 }
                });
        final Binary64Field field = Binary64Field.getInstance();
        for (final double dt : new double[] { 0.0, 8.0, duration }) {
            final AbsoluteDate date = start.shiftedBy(dt);
            final Attitude nominal = base.getAttitude(null, date, frame);
            final double f = 0.2 + 0.5 * dt / duration;
            final double fDot = 0.5 / duration;
            final double denominator = 1.0 + f * f;
            final Rotation offset = new Rotation(Vector3D.PLUS_K, 2.0 * FastMath.atan(f),
                                                 RotationConvention.FRAME_TRANSFORM);
            final Vector3D offsetSpin = Vector3D.PLUS_K.scalarMultiply(2.0 * fDot / denominator);
            final Vector3D offsetAcceleration = Vector3D.PLUS_K.scalarMultiply(
                    -4.0 * f * fDot * fDot / (denominator * denominator));
            final Vector3D rotatedSpin = offset.applyTo(nominal.getSpin());
            final Rotation rotation = offset.compose(nominal.getRotation(), RotationConvention.VECTOR_OPERATOR);
            final Vector3D spin = offsetSpin.add(rotatedSpin);
            final Vector3D acceleration = offsetAcceleration.add(offset.applyTo(nominal.getRotationAcceleration()))
                                                           .subtract(Vector3D.crossProduct(offsetSpin, rotatedSpin));
            final Attitude expected = new Attitude(date, frame, rotation, spin, acceleration);
            checkAttitude(expected, law.getAttitude(null, date, frame));
            checkAttitude(expected, law.getAttitude(null, new FieldAbsoluteDate<>(field, date), frame).toAttitude());
        }
    }

    @Test
    void testOutsideValidityInterval() {
        final Frame frame = FramesFactory.getGCRF();
        final AbsoluteDate start = AbsoluteDate.J2000_EPOCH;
        final double duration = 20.0;
        final AttitudeProvider base = new SpinStabilized(
                new SpinStabilized(new FrameAlignedProvider(frame), start, Vector3D.PLUS_I, 0.05),
                start, Vector3D.PLUS_J, 0.03);
        final Binary64Field field = Binary64Field.getInstance();
        // Neither endpoint represents the identity; no residual offset is allowed outside.
        final double[][] coefficients = {
            { 1.0, 0.0, 0.0, 0.4 },
            { 0.0, 0.0, 0.0, 0.1 }
        };
        for (final PolynomialAttitude.Basis basis : PolynomialAttitude.Basis.values()) {
            final PolynomialAttitude law = new PolynomialAttitude(base, start, duration, basis, coefficients);
            for (final double dt : new double[] { -30.0, -1.0e-6, duration + 1.0e-6, duration + 30.0 }) {
                final AbsoluteDate date = start.shiftedBy(dt);
                final Attitude expected = base.getAttitude(null, date, frame);
                checkAttitude(expected, law.getAttitude(null, date, frame));
                final FieldAbsoluteDate<Binary64> fieldDate = new FieldAbsoluteDate<>(field, date);
                checkAttitude(base.getAttitude(null, fieldDate, frame).toAttitude(),
                              law.getAttitude(null, fieldDate, frame).toAttitude());
            }
        }
    }

    @Test
    void testNoAdditionalEventDetectors() {
        final Frame frame = FramesFactory.getGCRF();
        final AttitudeProvider base = new FrameAlignedProvider(frame);
        final PolynomialAttitude law = new PolynomialAttitude(base, AbsoluteDate.J2000_EPOCH, 20.0,
                PolynomialAttitude.Basis.MONOMIAL, new double[][] { { 1.0, 0.0, 0.0, 0.0 } });
        Assertions.assertEquals(0L, law.getEventDetectors().count());
        Assertions.assertEquals(0L, law.getFieldEventDetectors(Binary64Field.getInstance()).count());
    }

    @Test
    void testDefensiveCopy() {
        final Frame frame = FramesFactory.getGCRF();
        final AbsoluteDate start = AbsoluteDate.J2000_EPOCH;
        final double[][] coefficients = { { 1.0, 0.0, 0.0, 0.2 }, { 0.0, 0.0, 0.0, 0.3 } };
        final PolynomialAttitude law = new PolynomialAttitude(new FrameAlignedProvider(frame), start, 20.0,
                PolynomialAttitude.Basis.CHEBYSHEV, coefficients);
        final AbsoluteDate date = start.shiftedBy(12.0);
        final Attitude expected = law.getAttitude(null, date, frame);
        coefficients[0][3] = 3.0;
        coefficients[1] = new double[] { 1.0, 1.0, 1.0, 1.0 };
        checkAttitude(expected, law.getAttitude(null, date, frame));
    }

    @Test
    void testInvalidConstructorArguments() {
        final AttitudeProvider base = new FrameAlignedProvider(FramesFactory.getGCRF());
        final AbsoluteDate start = AbsoluteDate.J2000_EPOCH;
        final double[][] coefficients = { { 1.0, 0.0, 0.0, 0.0 } };
        for (final double duration : new double[] { -1.0, 0.0 }) {
            Assertions.assertThrows(OrekitIllegalArgumentException.class,
                    () -> new PolynomialAttitude(base, start, duration, PolynomialAttitude.Basis.MONOMIAL, coefficients));
        }
        Assertions.assertThrows(OrekitIllegalArgumentException.class,
                () -> new PolynomialAttitude(base, start, 20.0, PolynomialAttitude.Basis.MONOMIAL, new double[0][]));
        Assertions.assertThrows(OrekitIllegalArgumentException.class,
                () -> new PolynomialAttitude(base, start, 20.0, PolynomialAttitude.Basis.MONOMIAL,
                                             new double[][] { { 1.0, 0.0, 0.0 } }));
    }

    private void checkAttitude(final Attitude expected, final Attitude actual) {
        Assertions.assertEquals(expected.getDate(), actual.getDate());
        Assertions.assertSame(expected.getReferenceFrame(), actual.getReferenceFrame());
        Assertions.assertEquals(0.0, Rotation.distance(expected.getRotation(), actual.getRotation()), 2.0e-14);
        Assertions.assertEquals(0.0, Vector3D.distance(expected.getSpin(), actual.getSpin()), 2.0e-14);
        Assertions.assertEquals(0.0, Vector3D.distance(expected.getRotationAcceleration(),
                                                      actual.getRotationAcceleration()), 2.0e-14);
    }

}
