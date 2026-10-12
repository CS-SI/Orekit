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

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.orekit.attitudes.Attitude;
import org.orekit.attitudes.AttitudeProvider;
import org.orekit.attitudes.FieldAttitude;
import org.orekit.attitudes.transitions.providers.AttitudeTransitionProvider;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.Frame;
import org.orekit.propagation.SpacecraftState;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.FieldPVCoordinatesProvider;
import org.orekit.utils.PVCoordinatesProvider;

/** Base class for attitude transition models with a fixed duration.
 * <p>
 * The transition starts (forward propagation) or ends (backward propagation) on the attitude of the
 * spacecraft state at the switch event, the <em>anchor</em>. The opposite boundary is the opposite law
 * (the future law forward, the past law backward) evaluated at the other end of the transition window:
 * </p>
 * <ul>
 *   <li>if a {@link PVCoordinatesProvider} is configured with {@link #withPVCoordinatesProvider(PVCoordinatesProvider)},
 *   the opposite law is evaluated once, at event time, with this provider;</li>
 *   <li>otherwise, the opposite law is evaluated at each query with the position-velocity provider of the
 *   query, so that the transition joins the opposite law along the actual trajectory. The value obtained at
 *   event time with the orbit (or absolute position-velocity) of the spacecraft state is then only an
 *   estimate, returned by {@link AttitudeTransitionProvider#getStartAttitude()} (backward) or
 *   {@link AttitudeTransitionProvider#getEndAttitude()} (forward).</li>
 * </ul>
 * <p>
 * Subclasses only provide the interpolation between the two boundary attitudes.
 * </p>
 * @param <M> type of the transition model
 * @author Jérôme Tabeaud
 * @since 14.0
 */
public abstract class AbstractFixedDurationTransitionModel<M extends AbstractFixedDurationTransitionModel<M>>
    implements AttitudeTransitionModel {

    /** Transition duration (s). */
    private final double transitionDuration;

    /** PVCoordinates provider used to sample the opposite law (null to use the provider of each query). */
    private final PVCoordinatesProvider pvProvider;

    /** Protected constructor.
     * @param transitionDuration transition duration (s)
     * @param pvProvider PVCoordinates provider used to sample the opposite law
     * (may be {@code null} to use the position-velocity provider of each query)
     * @throws OrekitException if the transition duration is not strictly positive and finite
     * (zero, negative, NaN or infinite)
     */
    protected AbstractFixedDurationTransitionModel(final double transitionDuration,
                                                   final PVCoordinatesProvider pvProvider) {
        if (!(transitionDuration > 0) || Double.isInfinite(transitionDuration)) {
            throw new OrekitException(OrekitMessages.NOT_STRICTLY_POSITIVE, transitionDuration);
        }
        this.transitionDuration = transitionDuration;
        this.pvProvider         = pvProvider;
    }

    /** Build a new instance of the model.
     * @param newTransitionDuration transition duration (s)
     * @param newPvProvider PVCoordinates provider used to sample the opposite law (may be {@code null})
     * @return a new model with the same settings as this one, except the transition duration and the
     * PVCoordinates provider
     */
    protected abstract M create(double newTransitionDuration, PVCoordinatesProvider newPvProvider);

    /** Return a copy of this model using a custom {@link PVCoordinatesProvider} to sample the opposite law.
     * <p>
     * The opposite law is then evaluated once, at event time, with this provider, which is considered as
     * the definitive trajectory. Use it when the opposite law depends on a position source distinct from
     * the propagated one (dedicated ephemeris, alternate central body, look-up table…).
     * </p>
     * @param newPvProvider PVCoordinates provider to use, or {@code null} to sample the opposite law with
     * the position-velocity provider of each query
     * @return a new model identical to this one but using {@code newPvProvider}
     */
    public M withPVCoordinatesProvider(final PVCoordinatesProvider newPvProvider) {
        return create(transitionDuration, newPvProvider);
    }

    /** Get the transition duration.
     * @return transition duration (s)
     */
    public double getTransitionDuration() {
        return transitionDuration;
    }

    /** Get the configured PVCoordinates provider.
     * @return configured PVCoordinates provider, or {@code null} if the opposite law is sampled with the
     * position-velocity provider of each query
     */
    public PVCoordinatesProvider getPVCoordinatesProvider() {
        return pvProvider;
    }

    /** {@inheritDoc} */
    @Override
    public boolean isFixedDuration() {
        return true;
    }

    /** {@inheritDoc} */
    @Override
    public AttitudeTransitionProvider withBoundaries(final AttitudeProvider past, final AttitudeProvider future,
                                                     final SpacecraftState state, final boolean forward) {
        final Frame frame = state.getFrame();
        final Attitude anchor = state.getAttitude().withReferenceFrame(frame);
        final PVCoordinatesProvider pv = pvProvider != null ? pvProvider :
                                         state.isOrbitDefined() ? state.getOrbit() : state.getAbsPVA();
        final AttitudeProvider opposite = forward ? future : past;
        final AbsoluteDate oppositeDate = state.getDate().shiftedBy(forward ? transitionDuration : -transitionDuration);
        return new FixedDurationTransitionProvider(anchor, opposite, opposite.getAttitude(pv, oppositeDate, frame),
                                                   oppositeDate, forward);
    }

    /** Interpolate between the two boundary attitudes.
     * @param start attitude at the start of the transition window, in the frame of the spacecraft state
     * @param end attitude at the end of the transition window, in the frame of the spacecraft state
     * @param pvProv position-velocity provider of the query
     * @param date query date
     * @param frame frame in which the attitude is expressed
     * @return attitude at the query date
     */
    protected abstract Attitude interpolate(Attitude start, Attitude end, PVCoordinatesProvider pvProv,
                                            AbsoluteDate date, Frame frame);

    /** Interpolate between the two boundary attitudes.
     * @param start attitude at the start of the transition window, in the frame of the spacecraft state
     * @param end attitude at the end of the transition window, in the frame of the spacecraft state
     * @param pvProv position-velocity provider of the query
     * @param date query date
     * @param frame frame in which the attitude is expressed
     * @param <T> type of the field elements
     * @return attitude at the query date
     */
    protected abstract <T extends CalculusFieldElement<T>> FieldAttitude<T> interpolate(FieldAttitude<T> start,
                                                                                        FieldAttitude<T> end,
                                                                                        FieldPVCoordinatesProvider<T> pvProv,
                                                                                        FieldAbsoluteDate<T> date,
                                                                                        Frame frame);

    /** Fixed-duration transition between the anchor attitude and the opposite law. */
    private final class FixedDurationTransitionProvider implements AttitudeTransitionProvider {

        /** Attitude of the spacecraft state at the switch event. */
        private final Attitude anchor;

        /** Attitude law at the opposite side of the anchor (future law forward, past law backward). */
        private final AttitudeProvider opposite;

        /** Opposite law sampled at event time. */
        private final Attitude estimate;

        /** Date of the opposite boundary. */
        private final AbsoluteDate oppositeDate;

        /** Propagation direction ({@code true} if the anchor is the start of the transition). */
        private final boolean forward;

        /** Simple constructor.
         * @param anchor attitude of the spacecraft state at the switch event
         * @param opposite attitude law at the opposite side of the anchor
         * @param estimate opposite law sampled at event time
         * @param oppositeDate date of the opposite boundary
         * @param forward propagation direction ({@code true} if the anchor is the start of the transition)
         */
        FixedDurationTransitionProvider(final Attitude anchor, final AttitudeProvider opposite,
                                        final Attitude estimate, final AbsoluteDate oppositeDate,
                                        final boolean forward) {
            this.anchor       = anchor;
            this.opposite     = opposite;
            this.estimate     = estimate;
            this.oppositeDate = oppositeDate;
            this.forward      = forward;
        }

        /** {@inheritDoc} */
        @Override
        public Attitude getStartAttitude() {
            return forward ? anchor : estimate;
        }

        /** {@inheritDoc} */
        @Override
        public Attitude getEndAttitude() {
            return forward ? estimate : anchor;
        }

        /** {@inheritDoc} */
        @Override
        public AbsoluteDate getMinDate() {
            return forward ? anchor.getDate() : oppositeDate;
        }

        /** {@inheritDoc} */
        @Override
        public AbsoluteDate getMaxDate() {
            return forward ? oppositeDate : anchor.getDate();
        }

        /** {@inheritDoc} */
        @Override
        public Attitude getAttitude(final PVCoordinatesProvider pvProv, final AbsoluteDate date, final Frame frame) {
            final Attitude oppositeAttitude = pvProvider != null ? estimate :
                                              opposite.getAttitude(pvProv, oppositeDate, anchor.getReferenceFrame());
            return forward ?
                   interpolate(anchor, oppositeAttitude, pvProv, date, frame) :
                   interpolate(oppositeAttitude, anchor, pvProv, date, frame);
        }

        /** {@inheritDoc} */
        @Override
        public <T extends CalculusFieldElement<T>> FieldAttitude<T> getAttitude(final FieldPVCoordinatesProvider<T> pvProv,
                                                                                final FieldAbsoluteDate<T> date,
                                                                                final Frame frame) {
            final Field<T> field = date.getField();
            final FieldAttitude<T> fieldAnchor = new FieldAttitude<>(field, anchor);
            final FieldAttitude<T> oppositeAttitude = pvProvider != null ?
                                                      new FieldAttitude<>(field, estimate) :
                                                      opposite.getAttitude(pvProv, new FieldAbsoluteDate<>(field, oppositeDate),
                                                                           anchor.getReferenceFrame());
            return forward ?
                   interpolate(fieldAnchor, oppositeAttitude, pvProv, date, frame) :
                   interpolate(oppositeAttitude, fieldAnchor, pvProv, date, frame);
        }

    }

}
