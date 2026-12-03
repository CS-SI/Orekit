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
import org.orekit.attitudes.Attitude;
import org.orekit.attitudes.FieldAttitude;
import org.orekit.errors.OrekitException;
import org.orekit.frames.Frame;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.time.FieldTimeInterpolator;
import org.orekit.time.TimeInterpolator;
import org.orekit.utils.AngularDerivativesFilter;
import org.orekit.utils.FieldPVCoordinatesProvider;
import org.orekit.utils.PVCoordinatesProvider;
import org.orekit.utils.TimeStampedAngularCoordinates;
import org.orekit.utils.TimeStampedAngularCoordinatesHermiteInterpolator;
import org.orekit.utils.TimeStampedFieldAngularCoordinates;
import org.orekit.utils.TimeStampedFieldAngularCoordinatesHermiteInterpolator;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * <p>3D rotation-vector-based Hermite-interpolation slew from Tanygin's paper.</p>
 * <p>
 * This is the legacy fixed-duration transition of {@link org.orekit.attitudes.AttitudesSequence}, kept for
 * backward compatibility with the deprecated {@code addSwitchingCondition} overload.
 * </p>
 * <p>
 * The interpolation between the two boundary attitudes is delegated to
 * {@link TimeStampedAngularCoordinatesHermiteInterpolator}, which interpolates rotation vectors as in Sergei
 * Tanygin's paper <a
 * href="https://www.agi.com/getmedia/0541f0f2-8c9c-4623-b8b3-8e26c35246c8/Attitude-Interpolation.pdf">Attitude Interpolation</a>
 * (with the modified Rodrigues vector norm of Malcolm D. Shuster's paper <a
 * href="https://malcolmdshuster.com/Pub_1993h_J_Repsurv_scan.pdf">A Survey of Attitude Representations</a>).
 * The filter selects the boundary derivatives matched: rotation ({@code USE_R}), rotation and full rotation
 * rate ({@code USE_RR}), or rotation, full rotation rate and full rotation acceleration ({@code USE_RRA}).
 * </p>
 * @author Luc Maisonobe
 * @author Jérôme Tabeaud
 * @since 14.0
 */
public class TanyginTransitionModel extends AbstractFixedDurationTransitionModel<TanyginTransitionModel> {

    /** Hermite filter (controls which derivatives are matched at boundaries). */
    private final AngularDerivativesFilter transitionFilter;

    /** Template constructor.
     * <p>
     * Built with the default PVCoordinates provider (the position-velocity provider of each query). Use
     * {@link #withPVCoordinatesProvider(PVCoordinatesProvider)} to override it.
     * </p>
     * @param transitionDuration duration of the transition (s)
     * @param transitionFilter Hermite filter
     * @throws NullPointerException if {@code transitionFilter} is {@code null}
     * @throws OrekitException if the transition duration is not strictly positive and finite (zero, negative, NaN or infinite)
     */
    public TanyginTransitionModel(final double transitionDuration, final AngularDerivativesFilter transitionFilter) {
        this(transitionDuration, transitionFilter, null);
    }

    /** Private constructor, used by {@link #create(double, PVCoordinatesProvider)}.
     * @param transitionDuration duration of the transition (s)
     * @param transitionFilter Hermite filter
     * @param pvProvider PVCoordinates provider used to sample the opposite law
     * (may be {@code null} to use the position-velocity provider of each query)
     * @throws NullPointerException if {@code transitionFilter} is {@code null}
     * @throws OrekitException if the transition duration is not strictly positive and finite (zero, negative, NaN or infinite)
     */
    private TanyginTransitionModel(final double transitionDuration, final AngularDerivativesFilter transitionFilter,
                                   final PVCoordinatesProvider pvProvider) {
        super(transitionDuration, pvProvider);
        this.transitionFilter = Objects.requireNonNull(transitionFilter, "transitionFilter");
    }

    /** {@inheritDoc} */
    @Override
    protected TanyginTransitionModel create(final double newTransitionDuration, final PVCoordinatesProvider newPvProvider) {
        return new TanyginTransitionModel(newTransitionDuration, transitionFilter, newPvProvider);
    }

    /** Get the Hermite filter.
     * @return Hermite filter (controls which derivatives are matched at boundaries)
     */
    public AngularDerivativesFilter getAngularDerivativesFilter() {
        return transitionFilter;
    }

    /** {@inheritDoc}
     * <p>
     * The two boundary orientations are interpolated with a {@link TimeStampedAngularCoordinatesHermiteInterpolator},
     * preserving the original Orekit behaviour.
     * </p>
     */
    @Override
    protected Attitude interpolate(final Attitude start, final Attitude end, final PVCoordinatesProvider pvProv,
                                   final AbsoluteDate date, final Frame frame) {
        final List<TimeStampedAngularCoordinates> sample =
                Arrays.asList(start.withReferenceFrame(frame).getOrientation(), end.withReferenceFrame(frame).getOrientation());
        final TimeInterpolator<TimeStampedAngularCoordinates> interpolator =
                new TimeStampedAngularCoordinatesHermiteInterpolator(sample.size(), transitionFilter);
        return new Attitude(frame, interpolator.interpolate(date, sample));
    }

    /** {@inheritDoc}
     * <p>
     * The two boundary orientations are interpolated with a
     * {@link TimeStampedFieldAngularCoordinatesHermiteInterpolator}, preserving the original Orekit behaviour.
     * </p>
     */
    @Override
    protected <T extends CalculusFieldElement<T>> FieldAttitude<T> interpolate(final FieldAttitude<T> start,
                                                                               final FieldAttitude<T> end,
                                                                               final FieldPVCoordinatesProvider<T> pvProv,
                                                                               final FieldAbsoluteDate<T> date,
                                                                               final Frame frame) {
        final List<TimeStampedFieldAngularCoordinates<T>> sample =
                Arrays.asList(start.withReferenceFrame(frame).getOrientation(), end.withReferenceFrame(frame).getOrientation());
        final FieldTimeInterpolator<TimeStampedFieldAngularCoordinates<T>, T> interpolator =
                new TimeStampedFieldAngularCoordinatesHermiteInterpolator<>(sample.size(), transitionFilter);
        return new FieldAttitude<>(frame, interpolator.interpolate(date, sample));
    }

}
