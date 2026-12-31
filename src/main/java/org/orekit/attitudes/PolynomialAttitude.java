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

import java.util.List;
import java.util.stream.Stream;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.hipparchus.analysis.differentiation.FieldUnivariateDerivative2;
import org.hipparchus.analysis.differentiation.UnivariateDerivative2;
import org.hipparchus.analysis.polynomials.PolynomialFunction;
import org.hipparchus.analysis.polynomials.PolynomialsUtils;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.geometry.euclidean.threed.FieldRotation;
import org.orekit.errors.OrekitIllegalArgumentException;
import org.orekit.frames.Frame;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.events.FieldEventDetector;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.AngularCoordinates;
import org.orekit.utils.FieldAngularCoordinates;
import org.orekit.utils.FieldPVCoordinatesProvider;
import org.orekit.utils.PVCoordinatesProvider;
import org.orekit.utils.drivers.ParameterDriver;

/** Attitude law applying a polynomial quaternion offset to an underlying attitude law.
 * <p>
 * Over the interval [start, start + duration], the offset quaternion is
 * q(t) = &Sigma;<sub>i</sub> c<sub>i</sub> P<sub>i</sub>(&tau;(t)), where P<sub>i</sub> is the
 * polynomial of degree i of the selected {@link Basis}, &tau;(t) is the time normalized to the
 * interval of the basis and c<sub>i</sub> = {q<sub>0</sub>, q<sub>1</sub>, q<sub>2</sub>,
 * q<sub>3</sub>} are the coefficients of degree i. The polynomial quaternion must have a non-zero
 * norm throughout the interval. The quaternion is normalized, and the rotation rate and rotation
 * acceleration of the offset are derived from the normalized quaternion.
 * </p>
 * <p>
 * The offset is applied after the underlying attitude, i.e. it is expressed in the satellite frame
 * defined by the underlying law. The polynomial offset and its time derivatives are evaluated
 * within the validity interval, including both endpoints. Outside this interval, the underlying
 * attitude is returned unchanged.
 * </p>
 * <p>
 * Continuity of rotation, rotation rate and rotation acceleration at the interval boundaries is
 * the responsibility of the caller through the appropriate selection of polynomial coefficients.
 * This law provides date detectors at both boundaries to reset the derivatives of integration-based
 * propagators at potential discontinuities.
 * </p>
 * @author rocca
 * @since 14.1
 */
public class PolynomialAttitude implements AttitudeProviderModifier {

    /** Polynomial bases, with the normalized time interval they are defined on. */
    public enum Basis {

        /** Monomials &tau;<sup>i</sup>, with &tau; in [0, 1]. */
        MONOMIAL(0.0, 1.0) {

            /** {@inheritDoc} */
            @Override
            PolynomialFunction create(final int degree) {
                final double[] c = new double[degree + 1];
                c[degree] = 1.0;
                return new PolynomialFunction(c);
            }

        },

        /** Chebyshev polynomials of the first kind, with &tau; in [-1, 1]. */
        CHEBYSHEV(-1.0, 2.0) {

            /** {@inheritDoc} */
            @Override
            PolynomialFunction create(final int degree) {
                return PolynomialsUtils.createChebyshevPolynomial(degree);
            }

        },

        /** Legendre polynomials, with &tau; in [-1, 1]. */
        LEGENDRE(-1.0, 2.0) {

            /** {@inheritDoc} */
            @Override
            PolynomialFunction create(final int degree) {
                return PolynomialsUtils.createLegendrePolynomial(degree);
            }

        };

        /** Normalized time at interval start. */
        private final double lower;

        /** Width of the normalized time interval. */
        private final double width;

        /** Simple constructor.
         * @param lower normalized time at interval start
         * @param width width of the normalized time interval
         */
        Basis(final double lower, final double width) {
            this.lower = lower;
            this.width = width;
        }

        /** Create the polynomial of a given degree.
         * @param degree polynomial degree
         * @return polynomial of the given degree
         */
        abstract PolynomialFunction create(int degree);

    }

    /** Underlying attitude provider. */
    private final AttitudeProvider underlying;

    /** Interval start. */
    private final AbsoluteDate start;

    /** Interval end. */
    private final AbsoluteDate end;

    /** Interval duration (s). */
    private final double duration;

    /** Polynomial basis. */
    private final Basis basis;

    /** Basis polynomials, index i corresponds to degree i. */
    private final PolynomialFunction[] polynomials;

    /** Quaternion coefficients {q0, q1, q2, q3}, index i corresponds to degree i. */
    private final double[][] coefficients;

    /** Simple constructor.
     * <p>
     * The coefficients array is copied, so it can be modified after construction
     * without affecting the attitude law.
     * </p>
     * @param underlying underlying attitude provider
     * @param start interval start
     * @param duration interval duration (s), must be strictly positive
     * @param basis polynomial basis
     * @param coefficients quaternion coefficients, row i holds {q0, q1, q2, q3} for degree i
     */
    public PolynomialAttitude(final AttitudeProvider underlying, final AbsoluteDate start,
                              final double duration, final Basis basis,
                              final double[][] coefficients) {
        if (duration <= 0.0) {
            throw new OrekitIllegalArgumentException(LocalizedCoreFormats.NUMBER_TOO_SMALL_BOUND_EXCLUDED,
                                                     duration, 0.0);
        }
        if (coefficients.length == 0) {
            throw new OrekitIllegalArgumentException(LocalizedCoreFormats.INSUFFICIENT_DIMENSION, 0, 1);
        }
        this.underlying   = underlying;
        this.start        = start;
        this.end          = start.shiftedBy(duration);
        this.duration     = duration;
        this.basis        = basis;
        this.polynomials  = new PolynomialFunction[coefficients.length];
        this.coefficients = new double[coefficients.length][];
        for (int i = 0; i < coefficients.length; ++i) {
            if (coefficients[i].length != 4) {
                throw new OrekitIllegalArgumentException(LocalizedCoreFormats.DIMENSIONS_MISMATCH,
                                                         coefficients[i].length, 4);
            }
            this.polynomials[i]  = basis.create(i);
            this.coefficients[i] = coefficients[i].clone();
        }
    }

    /** {@inheritDoc} */
    @Override
    public AttitudeProvider getUnderlyingAttitudeProvider() {
        return underlying;
    }

    /** {@inheritDoc} */
    @Override
    public Attitude getAttitude(final PVCoordinatesProvider pvProv, final AbsoluteDate date,
                                final Frame frame) {
        final Attitude base = underlying.getAttitude(pvProv, date, frame);
        if (date.compareTo(start) < 0 || date.compareTo(end) > 0) {
            return base;
        }
        return new Attitude(date, frame, getOffset(date).addOffset(base.getOrientation()));
    }

    /** {@inheritDoc} */
    @Override
    public <T extends CalculusFieldElement<T>> FieldAttitude<T> getAttitude(final FieldPVCoordinatesProvider<T> pvProv,
                                                                            final FieldAbsoluteDate<T> date,
                                                                            final Frame frame) {
        final FieldAttitude<T> base = underlying.getAttitude(pvProv, date, frame);
        if (date.durationFrom(start).getReal() < 0.0 ||
            date.durationFrom(end).getReal() > 0.0) {
            return base;
        }
        return new FieldAttitude<>(date, frame, getOffset(date).addOffset(base.getOrientation()));
    }

    /** {@inheritDoc} */
    @Override
    public Stream<EventDetector> getEventDetectors(final List<ParameterDriver> parameterDrivers) {
        return Stream.concat(underlying.getEventDetectors(parameterDrivers),
                             Stream.of(getDateDetector(start, end)));
    }

    /** {@inheritDoc} */
    @Override
    public <T extends CalculusFieldElement<T>> Stream<FieldEventDetector<T>>
        getFieldEventDetectors(final Field<T> field, final List<ParameterDriver> parameterDrivers) {
        return Stream.concat(underlying.getFieldEventDetectors(field, parameterDrivers),
                             Stream.of(getFieldDateDetector(field, start, end)));
    }

    /** Get the offset angular coordinates.
     * @param date current date
     * @return offset rotation, rotation rate and rotation acceleration
     */
    private AngularCoordinates getOffset(final AbsoluteDate date) {
        final double dt    = date.durationFrom(start);
        final double scale = basis.width / duration;
        final UnivariateDerivative2 tau = new UnivariateDerivative2(basis.lower + scale * dt, scale, 0.0);
        return new AngularCoordinates(getRotation(tau));
    }

    /** Get the offset angular coordinates.
     * @param date current date
     * @param <T> type of the field elements
     * @return offset rotation, rotation rate and rotation acceleration
     */
    private <T extends CalculusFieldElement<T>> FieldAngularCoordinates<T> getOffset(final FieldAbsoluteDate<T> date) {
        final T      zero  = date.getField().getZero();
        final T      dt    = date.durationFrom(start);
        final double scale = basis.width / duration;
        final FieldUnivariateDerivative2<T> tau =
                new FieldUnivariateDerivative2<>(dt.multiply(scale).add(basis.lower), zero.newInstance(scale), zero);
        return new FieldAngularCoordinates<>(getRotation(tau));
    }

    /** Evaluate the normalized offset rotation.
     * @param tau normalized time, with its time derivatives
     * @param <U> type of the field elements
     * @return normalized offset rotation, with its time derivatives
     */
    private <U extends CalculusFieldElement<U>> FieldRotation<U> getRotation(final U tau) {
        final U zero = tau.getField().getZero();
        U q0 = zero;
        U q1 = zero;
        U q2 = zero;
        U q3 = zero;
        for (int i = 0; i < polynomials.length; ++i) {
            final U p = polynomials[i].value(tau);
            q0 = q0.add(p.multiply(coefficients[i][0]));
            q1 = q1.add(p.multiply(coefficients[i][1]));
            q2 = q2.add(p.multiply(coefficients[i][2]));
            q3 = q3.add(p.multiply(coefficients[i][3]));
        }
        return new FieldRotation<>(q0, q1, q2, q3, true);
    }

}
