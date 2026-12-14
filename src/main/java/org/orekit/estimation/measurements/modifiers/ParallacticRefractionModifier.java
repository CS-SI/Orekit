/* Copyright 2022-2026 Romain Serra
 * Licensed to CS GROUP (CS) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * Mark Rutten licenses this file to You under the Apache License, Version 2.0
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
package org.orekit.estimation.measurements.modifiers;

import java.util.Collections;
import java.util.List;

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.MathUtils;
import org.orekit.bodies.GeodeticPoint;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.estimation.measurements.AngularRaDec;
import org.orekit.estimation.measurements.EstimatedMeasurementBase;
import org.orekit.estimation.measurements.EstimationModifier;
import org.orekit.estimation.measurements.GroundObserver;
import org.orekit.estimation.measurements.Observer;
import org.orekit.frames.Frame;
import org.orekit.frames.StaticTransform;
import org.orekit.frames.TopocentricFrame;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.TimeStampedPVCoordinates;
import org.orekit.utils.TrackingCoordinates;
import org.orekit.utils.drivers.ParameterDriver;


/**
 * Class modifying theoretical angular measurement with so-called parallactic refraction. This only applies to astrometric
 * data obtained from ground-based observations. It becomes non-negligible for close range and/or high zenithal distance,
 * and only the apparent elevation is changed. The implemented correction uses a few approximations and might be
 * inaccurate near the horizon or at very low range.
 *
 * @author Romain Serra
 * @see ParallacticRefractionCorrector
 * @since 14.0
 */
public class ParallacticRefractionModifier implements EstimationModifier<AngularRaDec> {

    /** Altitude of the troposphere in meters (m). */
    private final double troposphereAltitude;

    /** Refraction index. */
    private final double refractionIndex;

    /** Simple constructor. */
    public ParallacticRefractionModifier() {
        this(ParallacticRefractionCorrector.DEFAULT_ATMOSPHERIC_SCALE_HEIGHT,
                ParallacticRefractionCorrector.DEFAULT_REFRACTION_INDEX);
    }

    /** Constructor.
     * @param troposphereAltitude altitude of the troposphere in meters
     * @param refractionIndex refraction index
     */
    public ParallacticRefractionModifier(final double troposphereAltitude, final double refractionIndex) {
        this.troposphereAltitude = troposphereAltitude;
        this.refractionIndex = refractionIndex;
    }

    /**
     * Getter for the troposphere altitude.
     * @return troposphere altitude
     */
    public double getTroposphereAltitude() {
        return troposphereAltitude;
    }

    /**
     * Getter for the refraction index.
     * @return index
     */
    public double getRefractionIndex() {
        return refractionIndex;
    }

    /** {@inheritDoc} */
    @Override
    public String getEffectName() {
        return "parallactic refraction";
    }

    /** {@inheritDoc} */
    @Override
    public List<ParameterDriver> getParametersDrivers() {
        return Collections.emptyList();
    }

    @Override
    public boolean dependsOnParticipantsStates() {
        return true;
    }

    /** {@inheritDoc} */
    @Override
    public void modifyWithoutDerivatives(final EstimatedMeasurementBase<AngularRaDec> estimated) {

        // Observation object
        final Observer observer = estimated.getObservedMeasurement().getObserver();
        if (observer instanceof GroundObserver groundObserver) {
            // Retrieve relative position
            final TimeStampedPVCoordinates observedPV = estimated.getParticipants()[0];
            final TimeStampedPVCoordinates stationPV = estimated.getParticipants()[1];
            final Vector3D relativePosition = observedPV.getPosition().subtract(stationPV.getPosition());

            // Build topocentric frame
            final AbsoluteDate date = estimated.getDate();
            final GeodeticPoint gp = groundObserver.getOffsetGeodeticPoint(date);
            final TopocentricFrame topocentricFrame = new TopocentricFrame(groundObserver.getParentShape(), gp, "station");

            // Compute original line of sight and elevation
            final Frame raDecFrame = estimated.getObservedMeasurement().getReferenceFrame();
            final AbsoluteDate receptionDate = estimated.getParticipants()[1].getDate();
            final Frame stateFrame = estimated.getStates()[0].getFrame();
            final StaticTransform stateFrameToRadecFrame = stateFrame.getStaticTransformTo(raDecFrame, date);
            final Vector3D raDecLos = stateFrameToRadecFrame.transformVector(relativePosition);
            final StaticTransform raDecFrameToAzElFrame = raDecFrame.getStaticTransformTo(topocentricFrame, receptionDate);
            final Vector3D los = raDecFrameToAzElFrame.transformVector(raDecLos);
            final double elevation = los.getDelta();

            // Compute elevation correction
            final ParallacticRefractionCorrector corrector = new ParallacticRefractionCorrector(topocentricFrame,
                    getTroposphereAltitude(), getRefractionIndex());
            final double distance = relativePosition.getNorm();
            final double parallacticCorrection = corrector.computeCorrection(new TrackingCoordinates(0., elevation, distance));

            if (parallacticCorrection > 0.) {
                // Convert back to RA/Dec corrections
                final double modifiedElevation = elevation + parallacticCorrection;
                final Vector3D convertedBack = raDecFrameToAzElFrame.getInverse().transformVector(new Vector3D(los.getAlpha(), modifiedElevation));
                final double declinationCorrection = convertedBack.getDelta() - raDecLos.getDelta();
                final double[] estimatedValue = estimated.getEstimatedValue();
                final double baseRightAscension = estimatedValue[0] + (convertedBack.getAlpha() - raDecLos.getAlpha());
                final double observedRightAscension = estimated.getObservedMeasurement().getObservedValue()[0];
                final double twoPiWrap = MathUtils.normalizeAngle(baseRightAscension, observedRightAscension) - baseRightAscension;
                final double rightAscension = baseRightAscension + twoPiWrap;

                // Update estimated values
                estimated.modifyEstimatedValue(this, rightAscension, estimatedValue[1] + declinationCorrection);
            }
        } else {
            throw new OrekitException(OrekitMessages.WRONG_OBSERVER_TYPE);
        }

    }

}
