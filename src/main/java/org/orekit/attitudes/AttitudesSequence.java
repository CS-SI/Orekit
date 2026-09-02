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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.hipparchus.ode.events.Action;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.Frame;
import org.orekit.propagation.SpacecraftState;
import org.orekit.propagation.events.EventDetector;
import org.orekit.propagation.events.FieldEventDetector;
import org.orekit.propagation.events.functions.EventFunction;
import org.orekit.propagation.events.functions.EventFunctionModifier;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.time.FieldTimeInterpolator;
import org.orekit.time.TimeInterpolator;
import org.orekit.utils.AngularDerivativesFilter;
import org.orekit.utils.TimeStampedAngularCoordinates;
import org.orekit.utils.TimeStampedAngularCoordinatesHermiteInterpolator;
import org.orekit.utils.TimeStampedFieldAngularCoordinates;
import org.orekit.utils.TimeStampedFieldAngularCoordinatesHermiteInterpolator;
import org.orekit.utils.FieldPVCoordinatesProvider;
import org.orekit.utils.PVCoordinatesProvider;

/** This classes manages a sequence of different attitude providers that are activated
 * in turn according to switching events. It includes non-zero transition durations between subsequent modes.
 * @author Luc Maisonobe
 * @since 5.1
 * @see AttitudesSwitcher
 */
public class AttitudesSequence extends AbstractSwitchingAttitudeProvider {

    /** Threshold (s) below which a transition window is treated as instantaneous and skipped. */
    private static final double THRESHOLD = 1.0e-12;

    /** Switching events list. */
    private final List<Switch> switches;

    /** Constructor for an initially empty sequence.
     */
    public AttitudesSequence() {
        switches = new ArrayList<>();
    }

    /** Add a switching condition between two attitude providers.
     * <p>
     * The {@code past} and {@code future} attitude providers are defined with regard
     * to the natural flow of time. This means that if the propagation is forward, the
     * propagator will switch from {@code past} provider to {@code future} provider at
     * event occurrence, but if the propagation is backward, the propagator will switch
     * from {@code future} provider to {@code past} provider at event occurrence. The
     * transition between the two attitude laws is not instantaneous, the switch event
     * defines the start of the transition (i.e. when leaving the {@code past} attitude
     * law and entering the interpolated transition law). The end of the transition
     * (i.e. when leaving the interpolating transition law and entering the {@code future}
     * attitude law) occurs at switch time plus {@code transitionTime}.
     * </p>
     * <p>
     * An attitude provider may have several different switch events associated to
     * it. Depending on which event is triggered, the appropriate provider is
     * switched to.
     * </p>
     * <p>
     * If the underlying detector has an event handler associated to it, this handler
     * will be triggered (i.e. its {@link org.orekit.propagation.events.handlers.EventHandler#eventOccurred(SpacecraftState,
     * EventDetector, boolean) eventOccurred} method will be called), <em>regardless</em>
     * of the event really triggering an attitude switch or not. As an example, if an
     * eclipse detector is used to switch from day to night attitude mode when entering
     * eclipse, with {@code switchOnIncrease} set to {@code false} and {@code switchOnDecrease}
     * set to {@code true}. Then a handler set directly at eclipse detector level would
     * be triggered at both eclipse entry and eclipse exit, but attitude switch would
     * occur <em>only</em> at eclipse entry. Note that for the sake of symmetry, the
     * transition start and end dates should match for both forward and backward propagation.
     * This implies that for backward propagation, we have to compensate for the {@code
     * transitionTime} when looking for the event. An unfortunate consequence is that the
     * {@link org.orekit.propagation.events.handlers.EventHandler#eventOccurred(SpacecraftState, EventDetector, boolean)
     * eventOccurred} method may appear to be called out of sync with respect to the
     * propagation (it will be called when propagator reaches transition end, despite it
     * refers to transition start, as per {@code transitionTime} compensation), and if the
     * method returns {@link Action#STOP}, it will stop at the end of the
     * transition instead of at the start. For these reasons, it is not recommended to
     * set up an event handler for events that are used to switch attitude. If an event
     * handler is needed for other purposes, a second handler should be registered to
     * the propagator rather than relying on the side effects of attitude switches.
     * </p>
     * <p>
     * The smoothness of the transition between past and future attitude laws can be tuned
     * using the {@code transitionTime} and {@code transitionFilter} parameters. The {@code
     * transitionTime} parameter specifies how much time is spent to switch from one law to
     * the other law. It should be larger than the event {@link EventDetector#getThreshold()
     * convergence threshold} in order to ensure attitude continuity. The {@code
     * transitionFilter} parameter specifies the attitude time derivatives that should match
     * at the boundaries between past attitude law and transition law on one side, and
     * between transition law and future law on the other side.
     * {@link AngularDerivativesFilter#USE_R} means only the rotation should be identical,
     * {@link AngularDerivativesFilter#USE_RR} means both rotation and rotation rate
     * should be identical, {@link AngularDerivativesFilter#USE_RRA} means both rotation,
     * rotation rate and rotation acceleration should be identical. During the transition,
     * the attitude law is computed by interpolating between past attitude law at switch time
     * and future attitude law at current intermediate time.
     * </p>
     * @param past attitude provider applicable for times in the switch event occurrence past
     * @param future attitude provider applicable for times in the switch event occurrence future
     * @param switchEvent event triggering the attitude providers switch
     * @param switchOnIncrease if true, switch is triggered on increasing event
     * @param switchOnDecrease if true, switch is triggered on decreasing event
     * @param transitionTime duration of the transition between the past and future attitude laws
     * @param transitionFilter specification of transition law time derivatives that
     * should match past and future attitude laws
     * @param switchHandler handler to call for notifying when switch occurs (may be null)
     * @param <T> class type for the switch event
     * @since 13.0
     * @deprecated as of 14.0, replaced by {@link #addSwitchingCondition(AttitudeProvider, AttitudeProvider,
     *             EventDetector, boolean, boolean, AttitudeTransitionModel, AttitudeSwitchHandler)}, which takes
     *             an explicit {@link AttitudeTransitionModel} instead of a {@code (transitionTime, transitionFilter)}
     *             pair. Kept for backward compatibility; internally it bridges to the new overload.
     */
    @Deprecated
    public <T extends EventDetector> void addSwitchingCondition(final AttitudeProvider past,
                                                                final AttitudeProvider future,
                                                                final T switchEvent,
                                                                final boolean switchOnIncrease,
                                                                final boolean switchOnDecrease,
                                                                final double transitionTime,
                                                                final AngularDerivativesFilter transitionFilter,
                                                                final AttitudeSwitchHandler switchHandler) {

        // safety check, for ensuring attitude continuity
        if (transitionTime < switchEvent.getThreshold()) {
            throw new OrekitException(OrekitMessages.TOO_SHORT_TRANSITION_TIME_FOR_ATTITUDES_SWITCH,
                                      transitionTime, switchEvent.getThreshold());
        }

        // if it is the first switching condition, assume first active law is the past one
        if (getActivated() == null) {
            resetActiveProvider(past);
        }

        // bridge to new API:
        // - USE_R / USE_RR / USE_RRA / USE_RRAJ use LegacyHermiteTransitionModel to preserve the original Orekit behaviour
        final AttitudeTransitionModel bridgeModel = new LegacyHermiteTransitionModel(transitionTime, transitionFilter);
                                                    addSwitchingCondition(past, future, switchEvent, switchOnIncrease, switchOnDecrease,
                                                                        bridgeModel, switchHandler);
    }

    /** Add a switching condition between two attitude providers using a slew model.
     * <p>
     * Accepts any {@link AttitudeTransitionModel}. At event time the model is bound to the
     * surrounding laws and the spacecraft state via
     * {@link AttitudeTransitionModel#withBoundaries(AttitudeProvider, AttitudeProvider, SpacecraftState, boolean)
     * withBoundaries}, which returns a live {@link AttitudeTransitionProvider} exposing the
     * resolved transition window through {@link AttitudeTransitionProvider#getMinDate()} /
     * {@link AttitudeTransitionProvider#getMaxDate()}. For fixed-time models the window is
     * constant; for Hermite-time and optimal-time models the model resolves both boundaries
     * and the duration itself (e.g. {@code theta / omega_max}).
     * </p>
     * @param past attitude provider applicable for times in the switch event occurrence past
     * @param future attitude provider applicable for times in the switch event occurrence future
     * @param switchEvent event triggering the attitude providers switch
     * @param switchOnIncrease if true, switch is triggered on increasing event
     * @param switchOnDecrease if true, switch is triggered on decreasing event
     * @param slewModel transition model (fixed-time, Hermite-time or optimal-time)
     * @param switchHandler handler to call for notifying when switch occurs (may be null)
     * @param <T> class type for the switch event
     * @since 14.0
     */
    public <T extends EventDetector> void addSwitchingCondition(final AttitudeProvider past,
                                                                final AttitudeProvider future,
                                                                final T switchEvent,
                                                                final boolean switchOnIncrease,
                                                                final boolean switchOnDecrease,
                                                                final AttitudeTransitionModel slewModel,
                                                                final AttitudeSwitchHandler switchHandler) {

        // if it is the first switching condition, assume first active law is the past one
        if (getActivated() == null) {
            resetActiveProvider(past);
        }

        switches.add(new Switch(switchEvent, switchOnIncrease, switchOnDecrease,
                                past, future, slewModel, switchHandler));
    }

    @Override
    public Stream<EventDetector> getEventDetectors() {
        return Stream.concat(switches.stream().map(AbstractAttitudeSwitch.class::cast), getEventDetectors(getParametersDrivers()));
    }

    @Override
    public <T extends CalculusFieldElement<T>> Stream<FieldEventDetector<T>> getFieldEventDetectors(final Field<T> field) {
        final Stream<FieldEventDetector<T>> switchesStream = switches.stream().map(sw -> getFieldEventDetector(field, sw));
        return Stream.concat(switchesStream, getFieldEventDetectors(field, getParametersDrivers()));
    }

    /**
     * Gets a shallow copy of the switches stored in this instance: a new list backed by the
     * same {@link Switch} instances, so callers cannot modify the internal
     * list but the switch objects themselves are shared.
     *
     * @return shallow copy of the switches list
     */
    public List<Switch> getSwitches() {
        return new ArrayList<>(switches);
    }

    /** Switch specification.
     * <p>
     * Handles fixed-time, Hermite-time, and optimal-time transitions through a single
     * {@link AttitudeTransitionModel} reference. No {@code instanceof} checks are
     * needed — the {@link BoundedAttitudeProvider} contract is uniform across all
     * concrete types.
     * </p>
     * <p>
     * The transition window is resolved uniformly at event time by binding the template to
     * the surrounding laws and the spacecraft state:
     * {@code slewModel.withBoundaries(getPast(), getFuture(), s, forward)} returns a live
     * {@link AttitudeTransitionProvider} whose {@link BoundedAttitudeProvider#getMaxDate()}
     * and {@link BoundedAttitudeProvider#getMinDate()} expose the window. The installed
     * transition window is stored as an internal {@link BoundedAttitudeProvider} entry
     * in the activated {@link org.orekit.utils.TimeSpanMap}; {@link #init} on
     * subsequent propagation restarts reads the cutoff back via
     * {@link BoundedAttitudeProvider#getMinDate()} /
     * {@link BoundedAttitudeProvider#getMaxDate()}.
     * </p>
     */
    public class Switch extends AbstractAttitudeSwitch {

        /** Event function. */
        private final SwitchEventFunction switchEventFunction;

        /** Transition model — fixed-time, Hermite-time, or optimal-time. */
        private final AttitudeTransitionModel slewModel;

        /** Propagation direction. */
        private boolean forward;

        /** Simple constructor.
         * @param event underlying event detector
         * @param switchOnIncrease if true, switch is triggered on increasing event
         * @param switchOnDecrease if true, switch is triggered on decreasing event
         * @param past attitude provider for times before the switch
         * @param future attitude provider for times after the switch
         * @param slewModel transition model (fixed-time, Hermite-time, or optimal-time)
         * @param switchHandler switch notification handler (may be null)
         */
        private Switch(final EventDetector event, final boolean switchOnIncrease, final boolean switchOnDecrease,
                       final AttitudeProvider past, final AttitudeProvider future,
                       final AttitudeTransitionModel slewModel, final AttitudeSwitchHandler switchHandler) {
            super(event, switchOnIncrease, switchOnDecrease, past, future, switchHandler);
            this.switchEventFunction = new SwitchEventFunction(event.getEventFunction());
            this.slewModel = slewModel;
        }

        /** {@inheritDoc} */
        @Override
        public void init(final SpacecraftState s0, final AbsoluteDate t) {
            super.init(s0, t);
            forward = t.durationFrom(s0.getDate()) >= 0.0;

            // Trim transitions that will be overridden during the upcoming propagation.
            // If we are restarting inside a transition window installed by a previous
            // propagation, the cutoff is the boundary of that window (read back from
            // the installed TransitionProvider via BoundedAttitudeProvider); otherwise
            // it is the current date.
            if (getActivated().getSpansNumber() > 1) {
                final AttitudeProvider currentProv = getActivated().get(s0.getDate());
                final AbsoluteDate cutoff;
                // Use the BoundedAttitudeProvider contract rather than the private
                // TransitionProvider type — this keeps init() decoupled from the
                // internal implementation class and works for any future provider type.
                if (currentProv instanceof BoundedAttitudeProvider) {
                    final BoundedAttitudeProvider bp = (BoundedAttitudeProvider) currentProv;
                    cutoff = forward ? bp.getMaxDate() : bp.getMinDate();
                } else {
                    cutoff = s0.getDate();
                }
                if (forward) {
                    setActivated(getActivated().extractRange(AbsoluteDate.PAST_INFINITY, cutoff));
                } else {
                    setActivated(getActivated().extractRange(cutoff, AbsoluteDate.FUTURE_INFINITY));
                }
            }
        }

        @Override
        public EventFunction getEventFunction() {
            return switchEventFunction;
        }

        /** {@inheritDoc}
         * <p>
         * In backward propagation, pre-shifts the detection date by the transition duration
         * so the event fires at the start of the transition window. The duration is read
         * uniformly from the bounded-attitude window of the model bound to the surrounding
         * laws and the current state:
         * {@code slewModel.withBoundaries(getPast(), getFuture(), s, false)}, then
         * {@code slew.getMaxDate().durationFrom(slew.getMinDate())}.
         * For fixed-time models this returns the constant duration supplied at construction;
         * for Hermite-time and optimal-time models it returns the duration the model derives
         * from the boundary attitudes ({@code theta / omega_max}), which varies smoothly
         * during root finding.
         * Note that {@code withBoundaries()} is cheap in terms of computation for fixed-time models
         * (constant window) but expensive for Hermite-time and optimal-time models (resolves both
         * attitude boundaries and the duration itself).
         * </p>
         * @throws Exception if backward propagation is requested for a non-fixed-time slew model
         */
        @Override
        public double g(final SpacecraftState s) {
            if (forward) {
                return getEventFunction().value(s);
            }
            // Backward: pre-shift the detection date by the transition duration so the event fires at
            // the start of the transition window. Bind the model to the surrounding laws and the
            // current state, then read the window length from the live provider it returns.
            if (! slewModel.isFixedTime()){
                throw new OrekitException(OrekitMessages.INTERNAL_ERROR, "Backward propagation is only supported for fixed-time slew models; use a forward propagation instead");
            }
            final AttitudeTransitionProvider slew = slewModel.withBoundaries(getPast(), getFuture(), s, false);
            final double duration = slew.getMaxDate().durationFrom(slew.getMinDate());
            return getEventFunction().value(s.shiftedBy(-duration));
        }

        /** {@inheritDoc}
         * <p>
         * Forward and backward propagation are handled by mirrored branches below. Both branches
         * distinguish the same three cases, in the same order, differing only in which side
         * ({@link #getPast()} / {@link #getFuture()}) is installed as the transition boundary and
         * in which {@link org.orekit.utils.TimeSpanMap} direction ({@code addValidAfter} /
         * {@code addValidBefore}) is used:
         * </p>
         * <ol>
         *   <li><b>Identical laws</b> ({@code getPast() == getFuture()}): no attitude
         *       discontinuity to smooth over, so the switch is instantaneous and no
         *       {@link TransitionProvider} is installed. This is a cheap reference-equality
         *       check, evaluated first so it short-circuits before the potentially expensive
         *       {@link AttitudeTransitionModel#withBoundaries withBoundaries()} call.</li>
         *   <li><b>Degenerate (zero-width) window</b>: {@code withBoundaries()} resolves a
         *       transition no longer than {@link #THRESHOLD} (e.g. a zero-angle minimum-time
         *       slew). Treated as instantaneous as well, again with no transition law
         *       installed.</li>
         *   <li><b>Genuine transition window</b>: a {@link TransitionProvider} spanning the
         *       resolved window is installed, followed by the post-transition (forward) or
         *       pre-transition (backward) law, so the *next* switch can recognise the active
         *       law by reference.</li>
         * </ol>
         */
        public Action eventOccurred(final SpacecraftState s, final EventDetector detector, final boolean increasing) {

            final AbsoluteDate date = s.getDate();

            if (getActivated().get(date) == (forward ? getPast() : getFuture()) &&
                (increasing && isSwitchOnIncrease() || !increasing && isSwitchOnDecrease())) {

                if (forward) {

                    // Case 1: identical laws. No attitude discontinuity to smooth over, so the
                    // switch is instantaneous and no transition law is installed. Cheap
                    // reference-equality check, evaluated before the potentially expensive
                    // withBoundaries() call below.
                    if (getPast() == getFuture()) {
                        getActivated().addValidAfter(getFuture(), date, false);
                        if (getSwitchHandler() != null) {
                            getSwitchHandler().switchOccurred(getPast(), getFuture(), s);
                        }
                        return getDetector().getHandler().eventOccurred(s, getDetector(), increasing);
                    }

                    // Bind the transition model to the surrounding laws and the current state:
                    // this resolves the transition window boundaries (and, for Hermite-time /
                    // optimal-time models, the duration itself, e.g. theta / omega_max).
                    final AttitudeTransitionProvider provider = slewModel.withBoundaries(getPast(), getFuture(), s, true);

                    // Case 2: degenerate (zero-width) window, such as a zero-angle minimum-time
                    // slew. Treated as instantaneous as well: no transition law is installed.
                    if (provider.getMaxDate().durationFrom(provider.getMinDate()) <= THRESHOLD) {
                        getActivated().addValidAfter(getFuture(), date, false);
                        if (getSwitchHandler() != null) {
                            getSwitchHandler().switchOccurred(getPast(), getFuture(), s);
                        }
                        return getDetector().getHandler().eventOccurred(s, getDetector(), increasing);
                    }

                    // Case 3: genuine transition window. Install the transition law, then register
                    // the post-transition law: the second registration is essential so that, on the
                    // *next* switch event, getActivated().get(date) returns getFuture() (not this
                    // TransitionProvider), which is how AbstractAttitudeSwitch recognises the
                    // active law by reference.
                    final AbsoluteDate transitionEnd = provider.getMaxDate();
                    getActivated().addValidAfter(new TransitionProvider(provider, provider.getMinDate(), transitionEnd), date, false);
                    getActivated().addValidAfter(getFuture(), transitionEnd, false);

                    if (getSwitchHandler() != null) {
                        getSwitchHandler().switchOccurred(getPast(), getFuture(), s);
                    }
                    return getDetector().getHandler().eventOccurred(s, getDetector(), increasing);

                } else {

                    // Case 1: identical laws. No attitude discontinuity to smooth over, so the
                    // switch is instantaneous and no transition law is installed. Cheap
                    // reference-equality check, evaluated before the potentially expensive
                    // withBoundaries() call below.
                    if (getPast() == getFuture()) {
                        getActivated().addValidBefore(getPast(), date, false);
                        if (getSwitchHandler() != null) {
                            getSwitchHandler().switchOccurred(getFuture(), getPast(), s);
                        }
                        return getDetector().getHandler().eventOccurred(s, getDetector(), increasing);
                    }

                    // Backward propagation. The model binds to the surrounding laws and the current
                    // state and resolves both boundaries itself (sampling the past law at the true
                    // transition start date t0 - duration).
                    final AttitudeTransitionProvider provider = slewModel.withBoundaries(getPast(), getFuture(), s, false);

                    // Case 2: degenerate (zero-width) window, such as a zero-angle minimum-time
                    // slew. Treated as instantaneous as well: no transition law is installed. A
                    // genuine fixed-duration window is kept even if the boundary attitudes
                    // coincide, so the switch is reported at the detector date, not the
                    // pre-shifted event date.
                    if (provider.getMaxDate().durationFrom(provider.getMinDate()) <= THRESHOLD) {
                        getActivated().addValidBefore(getPast(), date, false);
                        if (getSwitchHandler() != null) {
                            getSwitchHandler().switchOccurred(getFuture(), getPast(), s);
                        }
                        return getDetector().getHandler().eventOccurred(s, getDetector(), increasing);
                    }

                    // Case 3: genuine transition window.
                    final AbsoluteDate transitionStart = provider.getMinDate();
                    final double       duration        = date.durationFrom(transitionStart);

                    // The corrected start attitude is stamped by the model at transitionStart, so its
                    // date matches s.shiftedBy(-duration).getOrbit().getDate() — a hard invariant of
                    // SpacecraftState.withAttitude().
                    final SpacecraftState sState = s.shiftedBy(-duration).withAttitude(provider.getStartAtt()).withMass(s.getMass());

                    // Install the transition law, then register the pre-transition law: the second
                    // registration is essential so that, on the *next* switch event,
                    // getActivated().get(date) returns getPast() (not this TransitionProvider),
                    // which is how AbstractAttitudeSwitch recognises the active law by reference.
                    getActivated().addValidBefore(new TransitionProvider(provider, transitionStart, date), date, false);
                    getActivated().addValidBefore(getPast(), transitionStart, false);

                    if (getSwitchHandler() != null) {
                        getSwitchHandler().switchOccurred(getFuture(), getPast(), sState);
                    }
                    return getDetector().getHandler().eventOccurred(sState, getDetector(), increasing);
                }

            } else {
                // trigger the underlying event despite no attitude switch occurred
                return getDetector().getHandler().eventOccurred(s, getDetector(), increasing);
            }
        }

        /** Self-routing transition provider.
         * <p>
         * Active over {@code [transitionStart, transitionEnd]}. For dates outside this
         * window, delegates to {@code getPast()} (date &lt; transitionStart) or
         * {@code getFuture()} (date &gt; transitionEnd), so the provider always returns a
         * consistent attitude even when queried outside its own window.
         * </p>
         * <p>
         * The surrounding {@code past} / {@code future} laws are still installed as their own
         * spans in the activated {@link org.orekit.utils.TimeSpanMap} when the switch fires:
         * that separate registration is what lets the next switch recognise the active law by
         * reference, whereas this delegation only guarantees attitude continuity at the window
         * edges.
         * </p>
         */
        private class TransitionProvider implements BoundedAttitudeProvider {

            /** Live slew for this transition window. */
            private final AttitudeTransitionProvider slew;

            /** Start of the transition window. */
            private final AbsoluteDate transitionStart;

            /** End of the transition window. */
            private final AbsoluteDate transitionEnd;

            /** Simple constructor.
             * @param slew  live slew (fully bound with boundary attitudes)
             * @param transitionStart start of the transition window
             * @param transitionEnd   end of the transition window
             */
            TransitionProvider(final AttitudeTransitionProvider slew,
                               final AbsoluteDate transitionStart, final AbsoluteDate transitionEnd) {
                this.slew  = slew;
                this.transitionStart  = transitionStart;
                this.transitionEnd    = transitionEnd;
            }

            /** {@inheritDoc} */
            public Attitude getAttitude(final PVCoordinatesProvider pvProv,
                                        final AbsoluteDate date, final Frame frame) {
                // Outside the transition window: delegate to the surrounding law.
                if (date.compareTo(transitionStart) < 0) {
                    return getPast().getAttitude(pvProv, date, frame);
                }
                if (date.compareTo(transitionEnd) > 0) {
                    return getFuture().getAttitude(pvProv, date, frame);
                }
                // Inside the window: delegate to the live slew model.
                return slew.getAttitude(pvProv, date, frame);
            }

            /** {@inheritDoc} */
            public <S extends CalculusFieldElement<S>> FieldAttitude<S> getAttitude(final FieldPVCoordinatesProvider<S> pvProv,
                                                                                    final FieldAbsoluteDate<S> date,
                                                                                    final Frame frame) {
                // Outside the transition window: delegate to the surrounding law.
                final AbsoluteDate dateAbs = date.toAbsoluteDate();
                if (dateAbs.compareTo(transitionStart) < 0) {
                    return getPast().getAttitude(pvProv, date, frame);
                }
                if (dateAbs.compareTo(transitionEnd) > 0) {
                    return getFuture().getAttitude(pvProv, date, frame);
                }
                // Inside the window: delegate to the live slew model.
                return slew.getAttitude(pvProv, date, frame);
            }

            /** {@inheritDoc} */
            @Override
            public AbsoluteDate getMinDate() {
                return transitionStart;
            }

            /** {@inheritDoc} */
            @Override
            public AbsoluteDate getMaxDate() {
                return transitionEnd;
            }

        }

    }

    /** Backward-compatibility wrapper: preserves original Orekit Hermite-interpolation behaviour
     * for the deprecated {@code addSwitchingCondition(..., double, AngularDerivativesFilter, ...)} overload.
     * <p>
     * This model is used internally by the deprecated bridge only. New code should use
     * {@link AttitudeHermiteFixedTimeSlew} or another {@link AttitudeTransitionModel} directly.
     * </p>
     */
    private static final class LegacyHermiteTransitionModel implements AttitudeTransitionModel {

        /** Duration of the transition (s). */
        private final double transitionTime;

        /** Hermite filter (controls which derivatives are matched at boundaries). */
        private final AngularDerivativesFilter transitionFilter;

        /** Template constructor.
         * @param transitionTime  duration of the transition (s)
         * @param transitionFilter Hermite filter
         */
        LegacyHermiteTransitionModel(final double transitionTime, final AngularDerivativesFilter transitionFilter) {
            this.transitionTime   = transitionTime;
            this.transitionFilter = transitionFilter;
        }

        /** {@inheritDoc} */
        @Override
        public AttitudeTransitionProvider withBoundaries(final AttitudeProvider past, final AttitudeProvider future,
                                                         final SpacecraftState state, final boolean forward) {
            return new BoundLegacyHermite(transitionTime, transitionFilter, past, future, state, forward);
        }

        /** Live product: a fixed-duration Hermite transition bound to its two boundary attitudes.
         * <p>
         * The duration is the constant {@code transitionTime}, so the boundaries are resolved eagerly:
         * the anchor side comes from the spacecraft state and the opposite law is evaluated at
         * {@code anchorDate ± transitionTime}. Per-date queries interpolate the two boundary
         * orientations with a {@link TimeStampedAngularCoordinatesHermiteInterpolator}, preserving the
         * original Orekit behaviour.
         * </p>
         */
        private static final class BoundLegacyHermite implements AttitudeTransitionProvider {

            /** Hermite filter (controls which derivatives are matched at boundaries). */
            private final AngularDerivativesFilter transitionFilter;

            /** Attitude at the start of the transition window (chronologically earliest). */
            private final Attitude startAtt;

            /** Attitude at the end of the transition window (chronologically latest). */
            private final Attitude endAtt;

            /** Bind the boundary attitudes from the surrounding laws and the spacecraft state.
             * @param transitionTime   transition duration (s)
             * @param transitionFilter Hermite filter
             * @param past             attitude law applicable before the switch
             * @param future           attitude law applicable after the switch
             * @param state            spacecraft state at the switch event
             * @param forward          {@code true} forward (anchor is the start), {@code false} backward
             */
            BoundLegacyHermite(final double transitionTime, final AngularDerivativesFilter transitionFilter,
                               final AttitudeProvider past, final AttitudeProvider future,
                               final SpacecraftState state, final boolean forward) {
                this.transitionFilter = transitionFilter;
                final Frame frame = state.getFrame();
                if (forward) {
                    this.startAtt = state.getAttitude();
                    final PVCoordinatesProvider pv = state.isOrbitDefined() ? state.getOrbit() : state.getAbsPVA();
                    this.endAtt   = future.getAttitude(pv, state.getDate().shiftedBy(transitionTime), frame);
                } else {
                    this.endAtt = state.getAttitude();
                    final SpacecraftState shifted = state.shiftedBy(-transitionTime);
                    final PVCoordinatesProvider pv = shifted.isOrbitDefined() ? shifted.getOrbit() : shifted.getAbsPVA();
                    this.startAtt = past.getAttitude(pv, shifted.getDate(), frame);
                }
            }

            /** {@inheritDoc} */
            @Override
            public Attitude getStartAtt() {
                return startAtt;
            }

            /** {@inheritDoc} */
            @Override
            public Attitude getEndAtt() {
                return endAtt;
            }

            /** {@inheritDoc} */
            @Override
            public AbsoluteDate getMinDate() {
                return startAtt.getDate();
            }

            /** {@inheritDoc} */
            @Override
            public AbsoluteDate getMaxDate() {
                return endAtt.getDate();
            }

            /** {@inheritDoc} */
            @Override
            public Attitude getAttitude(final PVCoordinatesProvider pvProv,
                                        final AbsoluteDate date, final Frame frame) {
                final TimeStampedAngularCoordinates start = startAtt.withReferenceFrame(frame).getOrientation();
                final TimeStampedAngularCoordinates end   = endAtt.withReferenceFrame(frame).getOrientation();
                final List<TimeStampedAngularCoordinates> sample = Arrays.asList(start, end);
                final TimeInterpolator<TimeStampedAngularCoordinates> interpolator =
                        new TimeStampedAngularCoordinatesHermiteInterpolator(sample.size(), transitionFilter);
                final TimeStampedAngularCoordinates interpolated = interpolator.interpolate(date, sample);
                return new Attitude(frame, interpolated);
            }

            /** {@inheritDoc} */
            @Override
            public <S extends CalculusFieldElement<S>> FieldAttitude<S> getAttitude(
                    final FieldPVCoordinatesProvider<S> pvProv,
                    final FieldAbsoluteDate<S> date, final Frame frame) {
                final TimeStampedFieldAngularCoordinates<S> start =
                        new TimeStampedFieldAngularCoordinates<>(date.getField(),
                                startAtt.withReferenceFrame(frame).getOrientation());
                final TimeStampedFieldAngularCoordinates<S> end =
                        new TimeStampedFieldAngularCoordinates<>(date.getField(),
                                endAtt.withReferenceFrame(frame).getOrientation());
                final List<TimeStampedFieldAngularCoordinates<S>> sample = Arrays.asList(start, end);
                final FieldTimeInterpolator<TimeStampedFieldAngularCoordinates<S>, S> interpolator =
                        new TimeStampedFieldAngularCoordinatesHermiteInterpolator<>(sample.size(), transitionFilter);
                final TimeStampedFieldAngularCoordinates<S> interpolated = interpolator.interpolate(date, sample);
                return new FieldAttitude<>(frame, interpolated);
            }
        }

        @Override
        public boolean isFixedTime() {
            return true;
        }

    }

    /** Event-function modifier used by {@link Switch}.
     * <p>
     * Wraps the underlying detector's {@link EventFunction} and declares that it depends on
     * secondary state variables, preventing the integrator from pre-empting event detection.
     * </p>
     * @since 14.0
     */
    private static class SwitchEventFunction implements EventFunctionModifier {

        /** Wrapped event function. */
        private final EventFunction function;

        /** Constructor.
         * @param function the event function to wrap
         */
        SwitchEventFunction(final EventFunction function) {
            this.function = function;
        }

        @Override
        public EventFunction getBaseFunction() {
            return function;
        }

        @Override
        public boolean dependsOnMainVariablesOnly() {
            return false;
        }
    }

}
