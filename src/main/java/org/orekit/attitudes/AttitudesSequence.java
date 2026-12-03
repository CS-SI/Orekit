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
import org.hipparchus.ode.events.Action;
import org.orekit.attitudes.transitions.models.AttitudeTransitionModel;
import org.orekit.attitudes.transitions.models.FixedDurationTransitionModel;
import org.orekit.attitudes.transitions.models.TanyginTransitionModel;
import org.orekit.attitudes.transitions.providers.AttitudeTransitionProvider;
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
import org.orekit.utils.AngularDerivativesFilter;
import org.orekit.utils.FieldPVCoordinatesProvider;
import org.orekit.utils.PVCoordinatesProvider;
import org.orekit.utils.TimeSpanMap;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** This classes manages a sequence of different attitude providers that are activated
 * in turn according to switching events. It includes non-zero transition durations between subsequent modes.
 * <p>
 * Every transition must have a strictly positive duration, not shorter than the switch event detector
 * threshold; otherwise an {@link OrekitException} is thrown when the switch event occurs. Instantaneous
 * switches are the purpose of {@link AttitudesSwitcher}.
 * </p>
 * @author Luc Maisonobe
 * @author Thomas Mounigan
 * @author Jérôme Tabeaud
 * @since 5.1
 * @see AttitudesSwitcher
 */
public class AttitudesSequence extends AbstractSwitchingAttitudeProvider {

    /** Switching events list. */
    private final List<Switch> switches;

    /** Constructor for an initially empty sequence.
     */
    public AttitudesSequence() {
        switches = new ArrayList<>();
    }

    /** Add a switching condition between two attitude providers.
     * <p>Prefer using the new {@code addSwitchingCondition()} function with {@code TanyginTransitionModel(transitionDuration, transitionFilter)}.<br/>
     * The {@code TanyginTransitionModel} implements the legacy attitude interpolation based on the paper from Tanygin.</p>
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
     * attitude law) occurs at switch time plus {@code transitionDuration}.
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
     * transitionDuration} when looking for the event. An unfortunate consequence is that the
     * {@link org.orekit.propagation.events.handlers.EventHandler#eventOccurred(SpacecraftState, EventDetector, boolean)
     * eventOccurred} method may appear to be called out of sync with respect to the
     * propagation (it will be called when propagator reaches transition end, despite it
     * refers to transition start, as per {@code transitionDuration} compensation), and if the
     * method returns {@link Action#STOP}, it will stop at the end of the
     * transition instead of at the start. For these reasons, it is not recommended to
     * set up an event handler for events that are used to switch attitude. If an event
     * handler is needed for other purposes, a second handler should be registered to
     * the propagator rather than relying on the side effects of attitude switches.
     * </p>
     * <p>
     * The smoothness of the transition between past and future attitude laws can be tuned
     * using the {@code transitionDuration} and {@code transitionFilter} parameters. The {@code
     * transitionDuration} parameter specifies how much time is spent to switch from one law to
     * the other law. It should be larger than the event {@link EventDetector#getThreshold()
     * convergence threshold} in order to ensure attitude continuity. The {@code
     * transitionFilter} parameter specifies the attitude time derivatives that should match
     * at the boundaries between past attitude law and transition law on one side, and
     * between transition law and future law on the other side.
     * {@link AngularDerivativesFilter#USE_R} means only the rotation should be identical,
     * {@link AngularDerivativesFilter#USE_RR} means both rotation and rotation rate
     * should be identical, {@link AngularDerivativesFilter#USE_RRA} means both rotation,
     * rotation rate and rotation acceleration should be identical. During the transition,
     * the attitude law is computed by interpolating between the spacecraft attitude at the switch
     * and the opposite law at the other end of the transition, i.e. the future law at the transition
     * end for forward propagation and the past law at the transition start for backward propagation.
     * </p>
     * @param past attitude provider applicable for times in the switch event occurrence past
     * @param future attitude provider applicable for times in the switch event occurrence future
     * @param switchEvent event triggering the attitude providers switch
     * @param switchOnIncrease if true, switch is triggered on increasing event
     * @param switchOnDecrease if true, switch is triggered on decreasing event
     * @param transitionDuration duration of the transition between the past and future attitude laws
     * @param transitionFilter specification of transition law time derivatives that
     * should match past and future attitude laws
     * @param switchHandler handler to call for notifying when switch occurs (may be null)
     * @param <T> class type for the switch event
     * @since 13.0
     * @deprecated as of 14.0, replaced by {@link #addSwitchingCondition(AttitudeProvider, AttitudeProvider,
     *             EventDetector, boolean, boolean, AttitudeTransitionModel, AttitudeSwitchHandler)} with a
     *             {@link TanyginTransitionModel}
     */
    @Deprecated
    public <T extends EventDetector> void addSwitchingCondition(final AttitudeProvider past,
                                                                final AttitudeProvider future,
                                                                final T switchEvent,
                                                                final boolean switchOnIncrease,
                                                                final boolean switchOnDecrease,
                                                                final double transitionDuration,
                                                                final AngularDerivativesFilter transitionFilter,
                                                                final AttitudeSwitchHandler switchHandler) {

        // safety check, for ensuring attitude continuity
        if (transitionDuration < switchEvent.getThreshold()) {
            throw new OrekitException(OrekitMessages.TOO_SHORT_TRANSITION_TIME_FOR_ATTITUDES_SWITCH,
                    transitionDuration, switchEvent.getThreshold());
        }

        addSwitchingCondition(past,
            future,
            switchEvent,
            switchOnIncrease,
            switchOnDecrease,
            new TanyginTransitionModel(transitionDuration, transitionFilter),
            switchHandler);
    }

    /** Add a switching condition between two attitude providers using a slew model.
     * <p>
     * The {@code past} and {@code future} attitude providers are defined with regard to the natural
     * flow of time: in forward propagation the switch goes from {@code past} to {@code future}, in
     * backward propagation from {@code future} to {@code past}. In both cases the switch event defines
     * the start of the transition, which ends after the transition duration. An attitude provider may
     * have several switch events associated to it.
     * </p>
     * <p>
     * The handler of the underlying detector is triggered whether the event triggers an attitude switch
     * or not. In backward propagation the event is detected with a compensation of the transition
     * duration, so this handler is called when the propagation reaches the end of the transition (and an
     * {@link Action#STOP} stops there). It is therefore not recommended to set up an event handler on
     * events used to switch attitude; register a second detector with the propagator instead.
     * </p>
     * <p>
     * Accepts any {@link AttitudeTransitionModel}. At event time the model is bound to the
     * surrounding laws and the spacecraft state via
     * {@link AttitudeTransitionModel#withBoundaries(AttitudeProvider, AttitudeProvider, SpacecraftState, boolean)
     * withBoundaries}, which returns a live {@link AttitudeTransitionProvider} exposing the
     * resolved transition window through {@link AttitudeTransitionProvider#getMinDate()} /
     * {@link AttitudeTransitionProvider#getMaxDate()}. The window length is constant for a
     * {@link FixedDurationTransitionModel}; other models (variable-duration models) resolve
     * both boundaries and the duration themselves from the boundary attitudes.
     * </p>
     * <p>
     * The resolved transition duration must be strictly positive and not shorter than the
     * {@link EventDetector#getThreshold() convergence threshold} of the switch event, otherwise an
     * {@link OrekitException} with message
     * {@link OrekitMessages#TOO_SHORT_TRANSITION_TIME_FOR_ATTITUDES_SWITCH} is thrown when the switch
     * event occurs. In particular a zero-duration transition is rejected rather than treated as an
     * instantaneous switch: use {@link AttitudesSwitcher} for that purpose.
     * </p>
     * <p>
     * Backward propagation is only supported for a {@link FixedDurationTransitionModel}.
     * </p>
     * @param past attitude provider applicable for times in the switch event occurrence past
     * @param future attitude provider applicable for times in the switch event occurrence future
     * @param switchEvent event triggering the attitude providers switch
     * @param switchOnIncrease if true, switch is triggered on increasing event
     * @param switchOnDecrease if true, switch is triggered on decreasing event
     * @param attitudeTransitionModel transition model
     * @param switchHandler handler to call for notifying when switch occurs (may be null)
     * @param <T> class type for the switch event
     * @since 14.0
     */
    public <T extends EventDetector> void addSwitchingCondition(final AttitudeProvider past,
                                                                final AttitudeProvider future,
                                                                final T switchEvent,
                                                                final boolean switchOnIncrease,
                                                                final boolean switchOnDecrease,
                                                                final AttitudeTransitionModel attitudeTransitionModel,
                                                                final AttitudeSwitchHandler switchHandler) {

        // if it is the first switching condition, assume first active law is the past one
        if (getActivated() == null) {
            resetActiveProvider(past);
        }

        switches.add(new Switch(switchEvent, switchOnIncrease, switchOnDecrease,
                                past, future, attitudeTransitionModel, switchHandler));
    }

    @Override
    public Stream<EventDetector> getEventDetectors() {
        return Stream.concat(switches.stream(), getEventDetectors(getParametersDrivers()));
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
     * Handles all transition kinds through a single {@link AttitudeTransitionModel} reference,
     * relying only on the {@link BoundedAttitudeProvider} contract of the transition providers.
     * </p>
     * <p>
     * The transition window is resolved uniformly at event time by binding the model to
     * the surrounding laws and the spacecraft state:
     * {@code attitudeTransitionModel.withBoundaries(getPast(), getFuture(), s, forward)} returns a live
     * {@link AttitudeTransitionProvider} whose {@link BoundedAttitudeProvider#getMaxDate()}
     * and {@link BoundedAttitudeProvider#getMinDate()} expose the window. The installed
     * transition window is stored as an internal {@link BoundedAttitudeProvider} entry
     * in the activated {@link org.orekit.utils.TimeSpanMap}; {@link #init} on
     * subsequent propagation restarts reads the cutoff back from that internal entry only
     * (other bounded laws in the map are not considered).
     * </p>
     */
    public class Switch extends AbstractAttitudeSwitch {

        /** Event function. */
        private final SwitchEventFunction switchEventFunction;

        /** Transition model. */
        private final AttitudeTransitionModel attitudeTransitionModel;

        /** Propagation direction. */
        private boolean forward;

        /** Simple constructor.
         * @param event underlying event detector
         * @param switchOnIncrease if true, switch is triggered on increasing event
         * @param switchOnDecrease if true, switch is triggered on decreasing event
         * @param past attitude provider for times before the switch
         * @param future attitude provider for times after the switch
         * @param attitudeTransitionModel transition model
         * @param switchHandler switch notification handler (may be null)
         */
        private Switch(final EventDetector event, final boolean switchOnIncrease, final boolean switchOnDecrease,
                       final AttitudeProvider past, final AttitudeProvider future,
                       final AttitudeTransitionModel attitudeTransitionModel, final AttitudeSwitchHandler switchHandler) {
            super(event, switchOnIncrease, switchOnDecrease, past, future, switchHandler);
            this.switchEventFunction = new SwitchEventFunction(event.getEventFunction());
            this.attitudeTransitionModel = attitudeTransitionModel;
        }

        /** {@inheritDoc} */
        @Override
        public void init(final SpacecraftState s0, final AbsoluteDate t) {
            super.init(s0, t);
            forward = t.durationFrom(s0.getDate()) >= 0.0;

            // Trim transitions that will be overridden during the upcoming propagation.
            // If we are restarting inside a transition window installed by a previous
            // propagation, this window and the law that follows it in the direction of
            // propagation are kept; otherwise the cutoff is the current date.
            if (getActivated().getSpansNumber() > 1) {
                if (forward) {
                    setActivated(getActivated().extractRange(AbsoluteDate.PAST_INFINITY, getForwardCutoff(s0.getDate())));
                } else {
                    setActivated(getActivated().extractRange(getBackwardCutoff(s0.getDate()), AbsoluteDate.FUTURE_INFINITY));
                }
            }
        }

        /** Get the date after which the activated laws are removed when a forward propagation starts.
         * @param date start date of the propagation
         * @return end of the transition window containing the date, or the date itself if there is none
         */
        private AbsoluteDate getForwardCutoff(final AbsoluteDate date) {
            // Only the TransitionProvider installed by a previous propagation defines a
            // cutoff: user laws may be bounded too, but their validity bounds are unrelated
            // to the transition window.
            return getActivated().get(date) instanceof TransitionProvider tp ? tp.getMaxDate() : date;
        }

        /** Get the date before which the activated laws are removed when a backward propagation starts.
         * <p>
         * The law preceding a transition window is kept with it, as the next switch recognises
         * the active law by reference.
         * </p>
         * @param date start date of the propagation
         * @return start of the law preceding the transition window containing the date, or the date
         * itself if there is none
         */
        private AbsoluteDate getBackwardCutoff(final AbsoluteDate date) {

            // a span does not contain its end: at the end of a window, the window is the previous span
            TimeSpanMap.Span<AttitudeProvider> span = getActivated().getSpan(date);
            if (!(span.getData() instanceof TransitionProvider) && span.previous() != null && span.getStart().equals(date)) {
                span = span.previous();
            }

            return span.getData() instanceof TransitionProvider && span.previous() != null ? span.previous().getStart() : date;

        }

        @Override
        public EventFunction getEventFunction() {
            return switchEventFunction;
        }

        /** {@inheritDoc}
         * <p>
         * In backward propagation, pre-shifts the detection date by the transition duration
         * so that the event fires at the end of the transition window, which is reached first.
         * There is no shift if the past and future laws are identical, as there is no transition.
         * </p>
         * @throws OrekitException if backward propagation is requested for a model that is not a
         * {@link FixedDurationTransitionModel}
         */
        @Override
        public double g(final SpacecraftState s) {
            // identical laws: the switch is instantaneous in both directions
            if (forward || getPast() == getFuture()) {
                return getEventFunction().value(s);
            }
            // Backward: the end of the transition window is reached first, whereas the underlying event
            // defines its start, so the event function is evaluated one transition duration earlier.
            if (!(attitudeTransitionModel instanceof FixedDurationTransitionModel fixedDurationModel)) {
                throw new OrekitException(OrekitMessages.BACKWARD_PROPAGATION_NOT_SUPPORTED_BY_TRANSITION_MODEL,
                                          attitudeTransitionModel.getClass().getSimpleName());
            }
            return getEventFunction().value(s.shiftedBy(-fixedDurationModel.getTransitionDuration()));
        }

        /** {@inheritDoc}
         * <p>
         * Forward and backward propagation are handled by mirrored branches below. Both branches
         * distinguish the same two cases, in the same order, differing only in which side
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
         *   <li><b>Transition window</b>: the resolved window is checked to be
         *       not shorter than the (strictly positive) detector threshold (an {@link OrekitException} is thrown
         *       otherwise, instantaneous switches being reserved for {@link AttitudesSwitcher}), then a
         *       {@link TransitionProvider} spanning it is installed, followed by the post-transition
         *       (forward) or pre-transition (backward) law, so the next switch can recognise the active
         *       law by reference.</li>
         * </ol>
         */
        @Override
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
                    // this resolves the transition window boundaries (and, for variable-duration
                    // models such as the optimal-time model, the duration itself).
                    final AttitudeTransitionProvider provider = attitudeTransitionModel.withBoundaries(getPast(), getFuture(), s, true);
                    checkTransitionDuration(provider);

                    // Case 2: transition window. Install the transition law, then register
                    // the post-transition law: the second registration is essential so that, on the
                    // *next* switch event, getActivated().get(date) returns getFuture() (not this
                    // TransitionProvider), which is how AbstractAttitudeSwitch recognises the
                    // active law by reference.
                    final AbsoluteDate transitionEnd = provider.getMaxDate();
                    getActivated().addValidAfter(new TransitionProvider(provider), date, false);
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
                    final AttitudeTransitionProvider provider = attitudeTransitionModel.withBoundaries(getPast(), getFuture(), s, false);
                    checkTransitionDuration(provider);

                    // Case 2: transition window.
                    final AbsoluteDate transitionStart = provider.getMinDate();
                    final double       duration        = date.durationFrom(transitionStart);

                    // The corrected start attitude is stamped by the model at transitionStart, so its
                    // date matches s.shiftedBy(-duration).getOrbit().getDate() — a hard invariant of
                    // SpacecraftState.withAttitude().
                    final SpacecraftState sState = s.shiftedBy(-duration).withAttitude(provider.getStartAttitude()).withMass(s.getMass());

                    // Install the transition law, then register the pre-transition law: the second
                    // registration is essential so that, on the *next* switch event,
                    // getActivated().get(date) returns getPast() (not this TransitionProvider),
                    // which is how AbstractAttitudeSwitch recognises the active law by reference.
                    getActivated().addValidBefore(new TransitionProvider(provider), date, false);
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

        /** Check that a resolved transition window is not shorter than the detector threshold (strictly positive).
         * <p>
         * Same safety check as the legacy overload, ensuring attitude continuity, applied to the
         * duration resolved by fixed-duration and variable-duration models alike.
         * </p>
         * @param provider resolved transition provider
         * @throws OrekitException if the window is shorter than the detector threshold, in particular if it is zero
         */
        private void checkTransitionDuration(final AttitudeTransitionProvider provider) {
            final double window = provider.getMaxDate().durationFrom(provider.getMinDate());
            if (window < getDetector().getThreshold()) {
                throw new OrekitException(OrekitMessages.TOO_SHORT_TRANSITION_TIME_FOR_ATTITUDES_SWITCH,
                                          window, getDetector().getThreshold());
            }
        }

        /** Self-routing transition provider.
         * <p>
         * Active over the window of the wrapped slew. For dates outside this window, delegates
         * to {@code getPast()} (before its start) or {@code getFuture()} (after its end),
         * so the provider always returns a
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

            /** Simple constructor.
             * @param slew live slew (fully bound with boundary attitudes), which defines the window
             */
            TransitionProvider(final AttitudeTransitionProvider slew) {
                this.slew = slew;
            }

            /** {@inheritDoc} */
            @Override
            public Attitude getAttitude(final PVCoordinatesProvider pvProv,
                                        final AbsoluteDate date, final Frame frame) {
                // Outside the transition window: delegate to the surrounding law.
                if (date.isBefore(slew.getMinDate())) {
                    return getPast().getAttitude(pvProv, date, frame);
                }
                if (date.isAfter(slew.getMaxDate())) {
                    return getFuture().getAttitude(pvProv, date, frame);
                }
                // Inside the window: delegate to the live slew model.
                return slew.getAttitude(pvProv, date, frame);
            }

            /** {@inheritDoc} */
            @Override
            public <S extends CalculusFieldElement<S>> FieldAttitude<S> getAttitude(final FieldPVCoordinatesProvider<S> pvProv,
                                                                                    final FieldAbsoluteDate<S> date,
                                                                                    final Frame frame) {
                // Outside the transition window: delegate to the surrounding law.
                final AbsoluteDate dateAbs = date.toAbsoluteDate();
                if (dateAbs.isBefore(slew.getMinDate())) {
                    return getPast().getAttitude(pvProv, date, frame);
                }
                if (dateAbs.isAfter(slew.getMaxDate())) {
                    return getFuture().getAttitude(pvProv, date, frame);
                }
                // Inside the window: delegate to the live slew model.
                return slew.getAttitude(pvProv, date, frame);
            }

            /** {@inheritDoc} */
            @Override
            public AbsoluteDate getMinDate() {
                return slew.getMinDate();
            }

            /** {@inheritDoc} */
            @Override
            public AbsoluteDate getMaxDate() {
                return slew.getMaxDate();
            }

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
