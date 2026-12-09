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
package org.orekit.frames;

import org.hipparchus.CalculusFieldElement;
import org.hipparchus.Field;
import org.hipparchus.analysis.differentiation.UnivariateDerivative1;
import org.hipparchus.analysis.differentiation.UnivariateDerivative1Field;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.geometry.euclidean.threed.FieldRotation;
import org.hipparchus.geometry.euclidean.threed.FieldVector3D;
import org.hipparchus.geometry.euclidean.threed.Rotation;
import org.hipparchus.geometry.euclidean.threed.RotationConvention;
import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.BlockFieldMatrix;
import org.hipparchus.linear.BlockRealMatrix;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.util.Binary64;
import org.hipparchus.util.Binary64Field;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.files.ccsds.definitions.OrbitRelativeFrame;
import org.orekit.orbits.KeplerianExtendedPositionProvider;
import org.orekit.orbits.KeplerianOrbit;
import org.orekit.orbits.Orbit;
import org.orekit.orbits.PositionAngleType;
import org.orekit.time.AbsoluteDate;
import org.orekit.time.FieldAbsoluteDate;
import org.orekit.utils.ExtendedPositionProvider;
import org.orekit.utils.FieldPVCoordinates;
import org.orekit.utils.PVCoordinates;
import org.orekit.utils.TimeStampedPVCoordinates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class LocalOrbitalFrameTest {

    @Test
    void testIssue2021() {
        // GIVEN
        final AbsoluteDate date = AbsoluteDate.ARBITRARY_EPOCH;

        final KeplerianOrbit orbit = new KeplerianOrbit(
                new TimeStampedPVCoordinates(date, Vector3D.PLUS_J, Vector3D.PLUS_K), inertialFrame, 1.0);
        final ExtendedPositionProvider extendedPositionProvider = new KeplerianExtendedPositionProvider(orbit);

        final LocalOrbitalFrame lof = new LocalOrbitalFrame(inertialFrame, LOFType.QSW, orbit, "lof");
        final LocalOrbitalFrame extendedLof = new LocalOrbitalFrame(inertialFrame, LOFType.QSW, extendedPositionProvider, "extended");

        // WHEN
        final FieldAbsoluteDate<UnivariateDerivative1> ud1Date =
                new FieldAbsoluteDate<>(UnivariateDerivative1Field.getInstance(), date)
                        .shiftedBy(new UnivariateDerivative1(0.0, 1.0));

        final FieldTransform<UnivariateDerivative1> ud1Transform = lof
                .getTransformTo(inertialFrame, new FieldAbsoluteDate<>(UnivariateDerivative1Field.getInstance(), date));
        final FieldTransform<UnivariateDerivative1> ud1Transform2 = extendedLof
                .getTransformTo(inertialFrame, ud1Date);

        // THEN
        final RealMatrix expected = new Array2DRowRealMatrix(new double[][] {
                {0.0, 0.0, 1.0},
                {1.0, 0.0, 0.0},
                {0.0, 1.0, 0.0},
        });
        assertEquals(0.0, expected.subtract(new Array2DRowRealMatrix(ud1Transform.getRotation().toRotation().getMatrix())).getFrobeniusNorm(), 1e-15);
        assertEquals(0.0, expected.subtract(new Array2DRowRealMatrix(ud1Transform2.getRotation().toRotation().getMatrix())).getFrobeniusNorm(), 1e-15);
        assertThrows(OrekitException.class, () -> lof.getTransformTo(inertialFrame, ud1Date));
    }

    @Test
    public void testIssue1282() {
        // GIVEN
        final Vector3D position = new Vector3D(0, 0, 1);
        final Vector3D velocity = new Vector3D(0, 1, 0);
        final PVCoordinates pvCoordinates  = new PVCoordinates(position, velocity);

        // WHEN
        final Rotation actualRotation = LOFType.EQW.rotationFromInertial(pvCoordinates);

        // THEN
        final Rotation expectedRotation = new Rotation(Vector3D.MINUS_J,Vector3D.MINUS_I, Vector3D.PLUS_I, Vector3D.PLUS_K);
        Assertions.assertArrayEquals(expectedRotation.getMatrix(), actualRotation.getMatrix());
    }

    @Test
    public void testTNW() {
        AbsoluteDate  date = initDate.shiftedBy(400);
        PVCoordinates pv   = provider.getPVCoordinates(date, inertialFrame);
        checkFrame(LOFType.TNW, date,
                   pv.getVelocity(),
                   Vector3D.crossProduct(pv.getMomentum(), pv.getVelocity()),
                   pv.getMomentum(),
                   pv.getMomentum().negate());
        Assertions.assertEquals(OrbitRelativeFrame.TNW_ROTATING, LOFType.TNW.toOrbitRelativeFrame());
    }

    @Test
    public void testQSW() {
        AbsoluteDate  date = initDate.shiftedBy(400);
        PVCoordinates pv   = provider.getPVCoordinates(date, inertialFrame);
        checkFrame(LOFType.QSW, date,
                   pv.getPosition(),
                   Vector3D.crossProduct(pv.getMomentum(), pv.getPosition()),
                   pv.getMomentum(),
                   pv.getMomentum().negate());
        Assertions.assertEquals(OrbitRelativeFrame.RSW_ROTATING, LOFType.QSW.toOrbitRelativeFrame());
    }

    @Test
    public void testLVLH() {
        AbsoluteDate  date = initDate.shiftedBy(400);
        PVCoordinates pv   = provider.getPVCoordinates(date, inertialFrame);
        checkFrame(LOFType.LVLH, date,
                   pv.getPosition(),
                   Vector3D.crossProduct(pv.getMomentum(), pv.getPosition()),
                   pv.getMomentum(),
                   pv.getMomentum().negate());
        try {
            LOFType.LVLH.toOrbitRelativeFrame();
            Assertions.fail("an exception should have been thrown");
        } catch (OrekitException oe) {
            Assertions.assertEquals(OrekitMessages.CCSDS_DIFFERENT_LVLH_DEFINITION, oe.getSpecifier());
        }
    }

    @Test
    public void testLVLH_CCSDS() {
        AbsoluteDate  date = initDate.shiftedBy(400);
        PVCoordinates pv   = provider.getPVCoordinates(date, inertialFrame);
        checkFrame(LOFType.LVLH_CCSDS, date,
                   Vector3D.crossProduct(pv.getMomentum(), pv.getPosition()),
                   pv.getMomentum().negate(),
                   pv.getPosition().negate(),
                   pv.getMomentum().negate());
        Assertions.assertEquals(OrbitRelativeFrame.LVLH_ROTATING, LOFType.LVLH_CCSDS.toOrbitRelativeFrame());
    }

    @Test
    public void testVVLH() {
        AbsoluteDate  date = initDate.shiftedBy(400);
        PVCoordinates pv   = provider.getPVCoordinates(date, inertialFrame);
        checkFrame(LOFType.VVLH, date,
                   Vector3D.crossProduct(pv.getMomentum(), pv.getPosition()),
                   pv.getMomentum().negate(),
                   pv.getPosition().negate(),
                   pv.getMomentum().negate());
        Assertions.assertEquals(OrbitRelativeFrame.LVLH_ROTATING, LOFType.VVLH.toOrbitRelativeFrame());
    }

    @Test
    public void testVNC() {
        AbsoluteDate  date = initDate.shiftedBy(400);
        PVCoordinates pv   = provider.getPVCoordinates(date, inertialFrame);
        checkFrame(LOFType.VNC, date,
                   pv.getVelocity(),
                   pv.getMomentum(),
                   Vector3D.crossProduct(pv.getVelocity(), pv.getMomentum()),
                   pv.getMomentum().negate());
        Assertions.assertEquals(OrbitRelativeFrame.VNC_ROTATING, LOFType.VNC.toOrbitRelativeFrame());
    }

    @Test
    public void testENU() {
        AbsoluteDate      date = initDate.shiftedBy(400);
        PVCoordinates     pv   = provider.getPVCoordinates(date, inertialFrame);
        Transform         t    = LOFType.ENU.transformToInertial(date, pv);
        Assertions.assertEquals("ENU", LOFType.ENU.getName());
        Assertions.assertNull(LOFType.ENU.toOrbitRelativeFrame());

        // Z aligned with position
        Assertions.assertEquals(0.0,
                                Vector3D.angle(t.transformVector(Vector3D.PLUS_K), pv.getPosition()),
                                2.0e-16);

        // North Pole in the (+Y, ±Z) half-plane
        Vector3D northPole = t.getInverse().transformVector(Vector3D.PLUS_K);
        Assertions.assertEquals(0.0, northPole.getX(), 2.0e-16);
        Assertions.assertTrue(northPole.getY() > 0.0);

    }

    @Test
    public void testENUField() {
        final Field<Binary64>        field = Binary64Field.getInstance();
        FieldAbsoluteDate<Binary64>  date  = new FieldAbsoluteDate<>(field, initDate.shiftedBy(400));
        FieldPVCoordinates<Binary64> pv    = new FieldPVCoordinates<>(field,
                                                                      provider.getPVCoordinates(date.toAbsoluteDate(),
                                                                                                inertialFrame));
        FieldTransform<Binary64>     t     = LOFType.ENU.transformToInertial(date, pv);
        FieldVector3D<Binary64>      pK    = FieldVector3D.getPlusK(field);

        // Z aligned with position
        Assertions.assertEquals(0.0,
                                FieldVector3D.angle(t.transformVector(pK), pv.getPosition()).getReal(),
                                2.0e-16);

        // North Pole in the (+Y, ±Z) half-plane
        FieldVector3D<Binary64> northPole = t.getInverse().transformVector(pK);
        Assertions.assertEquals(0.0, northPole.getX().getReal(), 2.0e-16);
        Assertions.assertTrue(northPole.getY().getReal() > 0.0);

    }

    @Test
    public void testENUAtNorthPole() {
        AbsoluteDate  date    = initDate.shiftedBy(400);
        PVCoordinates atNorth = new PVCoordinates(new Vector3D(0.0, 0.0, 8.0e6),
                                                  new Vector3D(8.0e3, 0.0, 0.0));
        Transform     t       = LOFType.ENU.transformToInertial(date, atNorth);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.PLUS_J,  t.transformVector(Vector3D.PLUS_I)), 3.0e-16);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.MINUS_I, t.transformVector(Vector3D.PLUS_J)), 3.0e-16);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.PLUS_K,  t.transformVector(Vector3D.PLUS_K)), 3.0e-16);
    }

    @Test
    public void testENUAtNorthPoleField() {
        final Field<Binary64>        field   = Binary64Field.getInstance();
        FieldAbsoluteDate<Binary64>  date    = new FieldAbsoluteDate<>(field, initDate.shiftedBy(400));
        FieldPVCoordinates<Binary64> atNorth = new FieldPVCoordinates<>(new FieldVector3D<>(new Binary64(0.0),
                                                                                            new Binary64(0.0),
                                                                                            new Binary64(8.0e6)),
                                                                        new FieldVector3D<>(new Binary64(8.0e3),
                                                                                            new Binary64(0.0),
                                                                                            new Binary64(0.0)));
        FieldTransform<Binary64>    t        = LOFType.ENU.transformToInertial(date, atNorth);
        FieldVector3D<Binary64>     pI       = FieldVector3D.getPlusI(field);
        FieldVector3D<Binary64>     mI       = FieldVector3D.getMinusI(field);
        FieldVector3D<Binary64>     pJ       = FieldVector3D.getPlusJ(field);
        FieldVector3D<Binary64>     pK       = FieldVector3D.getPlusK(field);
        Assertions.assertEquals(0, FieldVector3D.angle(pJ, t.transformVector(pI)).getReal(), 3.0e-16);
        Assertions.assertEquals(0, FieldVector3D.angle(mI, t.transformVector(pJ)).getReal(), 3.0e-16);
        Assertions.assertEquals(0, FieldVector3D.angle(pK, t.transformVector(pK)).getReal(), 3.0e-16);
    }

    @Test
    public void testENUAtSouthPole() {
        AbsoluteDate date     = initDate.shiftedBy(400);
        PVCoordinates atSouth = new PVCoordinates(new Vector3D(0.0, 0.0, -8.0e6),
                                                  new Vector3D(-8.0e3, 0.0, 0.0));
        Transform     t       = LOFType.ENU.transformToInertial(date, atSouth);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.PLUS_J,  t.transformVector(Vector3D.PLUS_I)), 3.0e-16);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.PLUS_I,  t.transformVector(Vector3D.PLUS_J)), 3.0e-16);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.MINUS_K, t.transformVector(Vector3D.PLUS_K)), 3.0e-16);
    }

    @Test
    public void testENUAtSouthPoleField() {
        final Field<Binary64>        field   = Binary64Field.getInstance();
        FieldAbsoluteDate<Binary64>  date    = new FieldAbsoluteDate<>(field, initDate.shiftedBy(400));
        FieldPVCoordinates<Binary64> atSouth = new FieldPVCoordinates<>(new FieldVector3D<>(new Binary64(0.0),
                                                                                            new Binary64(0.0),
                                                                                            new Binary64(-8.0e6)),
                                                                        new FieldVector3D<>(new Binary64(-8.0e3),
                                                                                            new Binary64(0.0),
                                                                                            new Binary64(0.0)));
        FieldTransform<Binary64>    t        = LOFType.ENU.transformToInertial(date, atSouth);
        FieldVector3D<Binary64>     pI       = FieldVector3D.getPlusI(field);
        FieldVector3D<Binary64>     pJ       = FieldVector3D.getPlusJ(field);
        FieldVector3D<Binary64>     pK       = FieldVector3D.getPlusK(field);
        FieldVector3D<Binary64>     mK       = FieldVector3D.getMinusK(field);
        Assertions.assertEquals(0, FieldVector3D.angle(pJ, t.transformVector(pI)).getReal(), 3.0e-16);
        Assertions.assertEquals(0, FieldVector3D.angle(pI, t.transformVector(pJ)).getReal(), 3.0e-16);
        Assertions.assertEquals(0, FieldVector3D.angle(mK, t.transformVector(pK)).getReal(), 3.0e-16);
    }

    @Test
    public void testNED() {
        AbsoluteDate      date = initDate.shiftedBy(400);
        PVCoordinates     pv   = provider.getPVCoordinates(date, inertialFrame);
        Transform         t    = LOFType.NED.transformToInertial(date, pv);
        Assertions.assertNull(LOFType.NED.toOrbitRelativeFrame());

        // Z aligned with opposite of position
        Assertions.assertEquals(0.0,
                                Vector3D.angle(t.transformVector(Vector3D.PLUS_K), pv.getPosition().negate()),
                                2.0e-16);

        // North Pole in the (+X, ±Z) half-plane
        Vector3D northPole = t.getInverse().transformVector(Vector3D.PLUS_K);
        Assertions.assertEquals(0.0, northPole.getY(), 2.0e-16);
        Assertions.assertTrue(northPole.getX() > 0.0);

    }

    @Test
    public void testNEDField() {
        final Field<Binary64>        field = Binary64Field.getInstance();
        FieldAbsoluteDate<Binary64>  date  = new FieldAbsoluteDate<>(field, initDate.shiftedBy(400));
        FieldPVCoordinates<Binary64> pv    = new FieldPVCoordinates<>(field,
                                                                      provider.getPVCoordinates(date.toAbsoluteDate(),
                                                                                                inertialFrame));
        FieldTransform<Binary64>     t     = LOFType.NED.transformToInertial(date, pv);
        FieldVector3D<Binary64>      pK    = FieldVector3D.getPlusK(field);

        // Z aligned with opposite of position
        Assertions.assertEquals(0.0,
                                FieldVector3D.angle(t.transformVector(pK), pv.getPosition().negate()).getReal(),
                                2.0e-16);

        // North Pole in the (+X, ±Z) half-plane
        FieldVector3D<Binary64> northPole = t.getInverse().transformVector(pK);
        Assertions.assertEquals(0.0, northPole.getY().getReal(), 2.0e-16);
        Assertions.assertTrue(northPole.getX().getReal() > 0.0);

    }

    @Test
    public void testNEDAtNorthPole() {
        AbsoluteDate  date    = initDate.shiftedBy(400);
        PVCoordinates atNorth = new PVCoordinates(new Vector3D(0.0, 0.0, 8.0e6),
                                                  new Vector3D(8.0e3, 0.0, 0.0));
        Transform     t       = LOFType.NED.transformToInertial(date, atNorth);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.MINUS_I, t.transformVector(Vector3D.PLUS_I)), 3.0e-16);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.PLUS_J,  t.transformVector(Vector3D.PLUS_J)), 3.0e-16);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.MINUS_K, t.transformVector(Vector3D.PLUS_K)), 3.0e-16);
    }

    @Test
    public void testNEDAtNorthPoleField() {
        final Field<Binary64>        field   = Binary64Field.getInstance();
        FieldAbsoluteDate<Binary64>  date    = new FieldAbsoluteDate<>(field, initDate.shiftedBy(400));
        FieldPVCoordinates<Binary64> atNorth = new FieldPVCoordinates<>(new FieldVector3D<>(new Binary64(0.0),
                                                                                            new Binary64(0.0),
                                                                                            new Binary64(8.0e6)),
                                                                        new FieldVector3D<>(new Binary64(8.0e3),
                                                                                            new Binary64(0.0),
                                                                                            new Binary64(0.0)));
        FieldTransform<Binary64>    t        = LOFType.NED.transformToInertial(date, atNorth);
        FieldVector3D<Binary64>     pI       = FieldVector3D.getPlusI(field);
        FieldVector3D<Binary64>     mI       = FieldVector3D.getMinusI(field);
        FieldVector3D<Binary64>     pJ       = FieldVector3D.getPlusJ(field);
        FieldVector3D<Binary64>     pK       = FieldVector3D.getPlusK(field);
        FieldVector3D<Binary64>     mK       = FieldVector3D.getMinusK(field);
        Assertions.assertEquals(0, FieldVector3D.angle(mI, t.transformVector(pI)).getReal(), 3.0e-16);
        Assertions.assertEquals(0, FieldVector3D.angle(pJ, t.transformVector(pJ)).getReal(), 3.0e-16);
        Assertions.assertEquals(0, FieldVector3D.angle(mK, t.transformVector(pK)).getReal(), 3.0e-16);
    }

    @Test
    public void testNEDAtSouthPole() {
        AbsoluteDate  date    = initDate.shiftedBy(400);
        PVCoordinates atSouth = new PVCoordinates(new Vector3D(0.0, 0.0, -8.0e6),
                                                  new Vector3D(-8.0e3, 0.0, 0.0));
        Transform     t       = LOFType.NED.transformToInertial(date, atSouth);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.PLUS_I, t.transformVector(Vector3D.PLUS_I)), 3.0e-16);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.PLUS_J, t.transformVector(Vector3D.PLUS_J)), 3.0e-16);
        Assertions.assertEquals(0, Vector3D.angle(Vector3D.PLUS_K, t.transformVector(Vector3D.PLUS_K)), 3.0e-16);
    }

    @Test
    public void testNEDAtSouthPoleField() {
        final Field<Binary64>        field   = Binary64Field.getInstance();
        FieldAbsoluteDate<Binary64>  date    = new FieldAbsoluteDate<>(field, initDate.shiftedBy(400));
        FieldPVCoordinates<Binary64> atSouth = new FieldPVCoordinates<>(new FieldVector3D<>(new Binary64(0.0),
                                                                                            new Binary64(0.0),
                                                                                            new Binary64(-8.0e6)),
                                                                        new FieldVector3D<>(new Binary64(-8.0e3),
                                                                                            new Binary64(0.0),
                                                                                            new Binary64(0.0)));
        FieldTransform<Binary64>    t        = LOFType.NED.transformToInertial(date, atSouth);
        FieldVector3D<Binary64>     pI       = FieldVector3D.getPlusI(field);
        FieldVector3D<Binary64>     pJ       = FieldVector3D.getPlusJ(field);
        FieldVector3D<Binary64>     pK       = FieldVector3D.getPlusK(field);
        Assertions.assertEquals(0, FieldVector3D.angle(pI, t.transformVector(pI)).getReal(), 3.0e-16);
        Assertions.assertEquals(0, FieldVector3D.angle(pJ, t.transformVector(pJ)).getReal(), 3.0e-16);
        Assertions.assertEquals(0, FieldVector3D.angle(pK, t.transformVector(pK)).getReal(), 3.0e-16);
    }

    @Test
    @DisplayName("Test transformFromLOFInToLOFOut method")
    void should_return_expected_transform_from_LOFIn_To_LOFOut() {
        // Given
        final AbsoluteDate date = new AbsoluteDate();
        final PVCoordinates pv = new PVCoordinates(new Vector3D(6378000 + 400000, 0, 0),
                                                   new Vector3D(0, 7669, 0));

        // When
        final Transform transformFromTNWToQSW = LOF.transformFromLOFInToLOFOut(LOFType.TNW, LOFType.QSW, date, pv);
        final Transform transformFromQSWToNTW = LOF.transformFromLOFInToLOFOut(LOFType.QSW, LOFType.NTW, date, pv);
        final Transform transformFromNTWToTNW = LOF.transformFromLOFInToLOFOut(LOFType.NTW, LOFType.TNW, date, pv);
        final Transform composedTransform = composeTransform(date,
                                                             transformFromTNWToQSW,
                                                             transformFromQSWToNTW,
                                                             transformFromNTWToTNW);

        final Vector3D        computedTranslation = composedTransform.getTranslation();
        final BlockRealMatrix computedRotation    = new BlockRealMatrix(composedTransform.getRotation().getMatrix());

        // Then
        final Vector3D expectedTranslation = new Vector3D(0, 0, 0);
        final RealMatrix expectedRotation = MatrixUtils.createRealIdentityMatrix(3);

        TestUtils.validateVector3D(expectedTranslation, computedTranslation, 1e-15);
        TestUtils.validateRealMatrix(expectedRotation, computedRotation, 1e-15);

    }

    @Test
    @DisplayName("Test transformFromLOFInToLOFOut (field version) method")
    void should_return_expected_field_transform_from_LOFIn_To_LOFOut() {
        // Given
        final Field<Binary64> field = Binary64Field.getInstance();
        final FieldAbsoluteDate<Binary64> date = new FieldAbsoluteDate<>(field);
        final FieldPVCoordinates<Binary64> pv =
                new FieldPVCoordinates<>(new FieldVector3D<>(new Binary64(6378000 + 400000),
                                                             new Binary64(0),
                                                             new Binary64(0)),
                                         new FieldVector3D<>(new Binary64(0),
                                                             new Binary64(7669),
                                                             new Binary64(0)));

        // When
        final FieldTransform<Binary64> transformFromTNWToQSW =
                LOF.transformFromLOFInToLOFOut(LOFType.TNW, LOFType.QSW, date, pv);
        final FieldTransform<Binary64> transformFromQSWToNTW =
                LOF.transformFromLOFInToLOFOut(LOFType.QSW, LOFType.NTW, date, pv);
        final FieldTransform<Binary64> transformFromNTWToTNW =
                LOF.transformFromLOFInToLOFOut(LOFType.NTW, LOFType.TNW, date, pv);
        final FieldTransform<Binary64> composedTransform = composeFieldTransform(date,
                                                                                  transformFromTNWToQSW,
                                                                                  transformFromQSWToNTW,
                                                                                  transformFromNTWToTNW);

        final FieldVector3D<Binary64>    computedTranslation = composedTransform.getTranslation();
        final BlockFieldMatrix<Binary64> computedRotation    =
                new BlockFieldMatrix<>(composedTransform.getRotation().getMatrix());

        // Then
        final Vector3D expectedTranslation = new Vector3D(0, 0, 0);
        final RealMatrix expectedRotation = MatrixUtils.createRealIdentityMatrix(3);

        TestUtils.validateFieldVector3D(expectedTranslation, computedTranslation, 1e-15);
        TestUtils.validateFieldMatrix(expectedRotation, computedRotation, 1e-15);

    }

    @Test
    @DisplayName("Test LOF to same LOF fast path")
    void should_return_exact_identity_from_LOF_to_same_LOF() {
        // Given
        // degenerate PV: the frame cannot be built from it, so only the fast path can succeed
        final AbsoluteDate date = new AbsoluteDate();
        final PVCoordinates pv = PVCoordinates.ZERO;
        Assertions.assertThrows(MathRuntimeException.class,
                                () -> LOF.rotationFromLOFInToLOFOut(LOFType.QSW, LOFType.TNW, date, pv));

        // When
        final Rotation rotation = LOF.rotationFromLOFInToLOFOut(LOFType.QSW, LOFType.QSW, date, pv);
        final Rotation rotationNoDate = LOFType.rotationFromLOFInToLOFOut(LOFType.QSW, LOFType.QSW, pv);
        final Transform transform = LOF.transformFromLOFInToLOFOut(LOFType.QSW, LOFType.QSW, date, pv);

        // Then
        Assertions.assertEquals(0, Rotation.distance(Rotation.IDENTITY, rotation));
        Assertions.assertEquals(0, Rotation.distance(Rotation.IDENTITY, rotationNoDate));
        Assertions.assertEquals(Transform.IDENTITY.getDate(), transform.getDate());
        Assertions.assertEquals(0, Rotation.distance(Rotation.IDENTITY, transform.getRotation()));
        Assertions.assertEquals(Vector3D.ZERO, transform.getRotationRate());
        Assertions.assertEquals(Vector3D.ZERO, transform.getRotationAcceleration());
        Assertions.assertEquals(Vector3D.ZERO, transform.getTranslation());
        Assertions.assertEquals(Vector3D.ZERO, transform.getVelocity());
        Assertions.assertEquals(Vector3D.ZERO, transform.getAcceleration());
    }

    @Test
    @DisplayName("Test LOF to same LOF fast path (field version)")
    void should_return_exact_field_identity_from_LOF_to_same_LOF() {
        // Given
        // degenerate PV: the frame cannot be built from it, so only the fast path can succeed
        final Field<Binary64> field = Binary64Field.getInstance();
        final FieldAbsoluteDate<Binary64> date = new FieldAbsoluteDate<>(field);
        final FieldPVCoordinates<Binary64> pv = FieldPVCoordinates.getZero(field);
        Assertions.assertThrows(MathRuntimeException.class,
                                () -> LOF.rotationFromLOFInToLOFOut(field, LOFType.QSW, LOFType.TNW, date, pv));

        // When
        final FieldRotation<Binary64> rotation = LOF.rotationFromLOFInToLOFOut(field, LOFType.QSW, LOFType.QSW, date, pv);
        final FieldRotation<Binary64> rotationNoDate =
                LOFType.rotationFromLOFInToLOFOut(field, LOFType.QSW, LOFType.QSW, pv);
        final FieldTransform<Binary64> transform = LOF.transformFromLOFInToLOFOut(LOFType.QSW, LOFType.QSW, date, pv);

        // Then
        Assertions.assertEquals(0, Rotation.distance(Rotation.IDENTITY, rotation.toRotation()));
        Assertions.assertEquals(0, Rotation.distance(Rotation.IDENTITY, rotationNoDate.toRotation()));
        Assertions.assertEquals(FieldTransform.getIdentity(date.getField()).getFieldDate(), transform.getFieldDate());
        Assertions.assertEquals(0, Rotation.distance(Rotation.IDENTITY, transform.getRotation().toRotation()));
        Assertions.assertEquals(Vector3D.ZERO, transform.getRotationRate().toVector3D());
        Assertions.assertEquals(Vector3D.ZERO, transform.getRotationAcceleration().toVector3D());
        Assertions.assertEquals(Vector3D.ZERO, transform.getTranslation().toVector3D());
        Assertions.assertEquals(Vector3D.ZERO, transform.getVelocity().toVector3D());
        Assertions.assertEquals(Vector3D.ZERO, transform.getAcceleration().toVector3D());
    }

    @Test
    @DisplayName("Test transformFromInertial method")
    void should_return_expected_transform_from_inertial() {
        // Given
        final AbsoluteDate date = new AbsoluteDate();
        final PVCoordinates pv = new PVCoordinates(new Vector3D(6378000 + 400000, 0, 0),
                                                   new Vector3D(0, 7669, 0));

        // When
        final Transform  transformFromInertialToLOF = LOFType.TNW.transformFromInertial(date, pv);
        final Vector3D   computedTranslation        = transformFromInertialToLOF.getTranslation();
        final RealMatrix computedRotation           =
                new BlockRealMatrix(transformFromInertialToLOF.getRotation().getMatrix());

        // Then
        final Vector3D expectedTranslation = new Vector3D(-(6378000 + 400000), 0, 0);
        final RealMatrix expectedRotation = new BlockRealMatrix(new double[][] {
                {  0, 1, 0 },
                { -1, 0, 0 },
                {  0, 0, 1 }
        });

        TestUtils.validateVector3D(expectedTranslation, computedTranslation, 1e-15);
        TestUtils.validateRealMatrix(expectedRotation, computedRotation, 1e-15);

    }

    @Test
    @DisplayName("Test transformFromInertial (field version) method")
    void should_return_expected_field_transform_from_inertial() {
        // Given
        final Field<Binary64>             field = Binary64Field.getInstance();
        final FieldAbsoluteDate<Binary64> date  = new FieldAbsoluteDate<>(field);
        final FieldPVCoordinates<Binary64> pv =
                new FieldPVCoordinates<>(new FieldVector3D<>(new Binary64(6378000 + 400000),
                                                             new Binary64(0),
                                                             new Binary64(0)),
                                         new FieldVector3D<>(new Binary64(0),
                                                             new Binary64(7669),
                                                             new Binary64(0)));

        // When
        final FieldTransform<Binary64> transformFromInertialToLOF = LOFType.TNW.transformFromInertial(date, pv);
        final FieldVector3D<Binary64>  computedTranslation        = transformFromInertialToLOF.getTranslation();
        final BlockFieldMatrix<Binary64> computedRotation =
                new BlockFieldMatrix<>(transformFromInertialToLOF.getRotation().getMatrix());

        // Then
        final Vector3D expectedTranslation = new Vector3D(-(6378000 + 400000), 0, 0);
        final RealMatrix expectedRotation = new BlockRealMatrix(new double[][] {
                {  0, 1, 0 },
                { -1, 0, 0 },
                {  0, 0, 1 }
        });

        TestUtils.validateFieldVector3D(expectedTranslation, computedTranslation, 1e-15);
        TestUtils.validateFieldMatrix(expectedRotation, computedRotation, 1e-15);

    }

    @Test
    @DisplayName("Test all rotation methods using default method of the interface")
    void should_return_initial_value_after_multiple_rotations_default_method() {
        // Given
        final AbsoluteDate arbitraryEpoch = AbsoluteDate.ARBITRARY_EPOCH;
        final PVCoordinates pv = new PVCoordinates(new Vector3D(6378000 + 400000, 0, 0),
                                                   new Vector3D(0, 5422.8, 5422.8));

        // When
        final Rotation rotationFromTNWToTNWInertial =
                LOFType.TNW_INERTIAL.rotationFromLOF(LOFType.TNW, arbitraryEpoch, pv);

        final Rotation rotationFromTNWInertialToQSW =
                LOFType.QSW.rotationFromLOF(LOFType.TNW_INERTIAL, arbitraryEpoch, pv);

        final Rotation rotationFromQSWToQSWInertial =
                LOFType.QSW_INERTIAL.rotationFromLOF(LOFType.QSW, arbitraryEpoch, pv);

        final Rotation rotationFromQSWInertialToLVLH =
                LOFType.LVLH.rotationFromLOF(LOFType.QSW_INERTIAL, arbitraryEpoch, pv);

        final Rotation rotationFromLVLHToLVLHInertial =
                LOFType.LVLH_INERTIAL.rotationFromLOF(LOFType.LVLH, arbitraryEpoch, pv);

        final Rotation rotationFromLVLHInertialToLVLH_CCSDS =
                LOFType.LVLH_CCSDS.rotationFromLOF(LOFType.LVLH_INERTIAL, arbitraryEpoch, pv);

        final Rotation rotationFromLVLH_CCSDSToLVLH_CCSDSInertial =
                LOFType.LVLH_CCSDS_INERTIAL.rotationFromLOF(LOFType.LVLH_CCSDS, arbitraryEpoch, pv);

        final Rotation rotationFromLVLH_CCSDSInertialToVVLH =
                LOFType.VVLH.rotationFromLOF(LOFType.LVLH_CCSDS_INERTIAL, arbitraryEpoch, pv);

        final Rotation rotationFromVVLHToVVLHInertial =
                LOFType.VVLH_INERTIAL.rotationFromLOF(LOFType.VVLH, arbitraryEpoch, pv);

        final Rotation rotationFromVVLHInertialToVNC =
                LOFType.VNC.rotationFromLOF(LOFType.VVLH_INERTIAL, arbitraryEpoch, pv);

        final Rotation rotationFromVNCToVNCInertial =
                LOFType.VNC_INERTIAL.rotationFromLOF(LOFType.VNC, arbitraryEpoch, pv);

        final Rotation rotationFromVNCInertialToNTW =
                LOFType.NTW.rotationFromLOF(LOFType.VNC_INERTIAL, arbitraryEpoch, pv);

        final Rotation rotationFromNTWToNTWInertial =
                LOFType.NTW_INERTIAL.rotationFromLOF(LOFType.NTW, arbitraryEpoch, pv);

        final Rotation rotationFromNTWInertialToEQW =
                LOFType.EQW.rotationFromLOF(LOFType.NTW_INERTIAL, arbitraryEpoch, pv);

        final Rotation rotationFromEQWToENU =
                LOFType.ENU.rotationFromLOF(LOFType.EQW, arbitraryEpoch, pv);

        final Rotation rotationFromENUToNED =
                LOFType.NED.rotationFromLOF(LOFType.ENU, arbitraryEpoch, pv);

        final Rotation rotationFromNEDToTNW =
                LOF.rotationFromLOFInToLOFOut(LOFType.NED, LOFType.TNW, arbitraryEpoch, pv);

        final Rotation rotationFromTNWToTNW =
                composeRotations(rotationFromTNWToTNWInertial,
                                 rotationFromTNWInertialToQSW,
                                 rotationFromQSWToQSWInertial,
                                 rotationFromQSWInertialToLVLH,
                                 rotationFromLVLHToLVLHInertial,
                                 rotationFromLVLHInertialToLVLH_CCSDS,
                                 rotationFromLVLH_CCSDSToLVLH_CCSDSInertial,
                                 rotationFromLVLH_CCSDSInertialToVVLH,
                                 rotationFromVVLHToVVLHInertial,
                                 rotationFromVVLHInertialToVNC,
                                 rotationFromVNCToVNCInertial,
                                 rotationFromVNCInertialToNTW,
                                 rotationFromNTWToNTWInertial,
                                 rotationFromNTWInertialToEQW,
                                 rotationFromEQWToENU,
                                 rotationFromENUToNED,
                                 rotationFromNEDToTNW);

        final RealMatrix rotationMatrixFromTNWToTNW =
                new BlockRealMatrix(rotationFromTNWToTNW.getMatrix());

        // Then
        final RealMatrix identityMatrix = MatrixUtils.createRealIdentityMatrix(3);

        TestUtils.validateRealMatrix(identityMatrix, rotationMatrixFromTNWToTNW, 1e-15);

    }

    @Test
    @DisplayName("Test all rotation methods (field version) using default method of the interface")
    void should_return_initial_value_after_multiple_field_rotations_default_method() {
        // Given
        final Binary64Field               field          = Binary64Field.getInstance();
        final FieldAbsoluteDate<Binary64> arbitraryEpoch = new FieldAbsoluteDate<>(field, AbsoluteDate.ARBITRARY_EPOCH);
        final FieldPVCoordinates<Binary64> pv =
                new FieldPVCoordinates<>(new FieldVector3D<>(new Binary64(6378000 + 400000),
                                                             new Binary64(0),
                                                             new Binary64(0)),
                                         new FieldVector3D<>(new Binary64(0),
                                                             new Binary64(5422.8),
                                                             new Binary64(5422.8)));

        // When
        final FieldRotation<Binary64> rotationFromTNWToTNWInertial =
                LOFType.TNW_INERTIAL.rotationFromLOF(field, LOFType.TNW, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromTNWInertialToQSW =
                LOFType.QSW.rotationFromLOF(field, LOFType.TNW_INERTIAL, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromQSWToQSWInertial =
                LOFType.QSW_INERTIAL.rotationFromLOF(field, LOFType.QSW, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromQSWInertialToLVLH =
                LOFType.LVLH.rotationFromLOF(field, LOFType.QSW_INERTIAL, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromLVLHToLVLHInertial =
                LOFType.LVLH_INERTIAL.rotationFromLOF(field, LOFType.LVLH, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromLVLHInertialToLVLH_CCSDS =
                LOFType.LVLH_CCSDS.rotationFromLOF(field, LOFType.LVLH_INERTIAL, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromLVLH_CCSDSToLVLH_CCSDSInertial =
                LOFType.LVLH_CCSDS_INERTIAL.rotationFromLOF(field, LOFType.LVLH_CCSDS, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromLVLH_CCSDSInertialToVVLH =
                LOFType.VVLH.rotationFromLOF(field, LOFType.LVLH_CCSDS_INERTIAL, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromVVLHToVVLHInertial =
                LOFType.VVLH_INERTIAL.rotationFromLOF(field, LOFType.VVLH, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromVVLHInertialToVNC =
                LOFType.VNC.rotationFromLOF(field, LOFType.VVLH_INERTIAL, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromVNCToVNCInertial =
                LOFType.VNC_INERTIAL.rotationFromLOF(field, LOFType.VNC, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromVNCInertialToNTW =
                LOFType.NTW.rotationFromLOF(field, LOFType.VNC_INERTIAL, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromNTWToNTWInertial =
                LOFType.NTW_INERTIAL.rotationFromLOF(field, LOFType.NTW, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromNTWInertialToEQW =
                LOFType.EQW.rotationFromLOF(field, LOFType.NTW_INERTIAL, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromEQWToENU =
                LOFType.ENU.rotationFromLOF(field, LOFType.EQW, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromENUToNED =
                LOFType.NED.rotationFromLOF(field, LOFType.ENU, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromNEDToTNW =
                LOF.rotationFromLOFInToLOFOut(field, LOFType.NED, LOFType.TNW, arbitraryEpoch, pv);

        final FieldRotation<Binary64> rotationFromTNWToTNW =
                composeFieldRotations(rotationFromTNWToTNWInertial,
                                      rotationFromTNWInertialToQSW,
                                      rotationFromQSWToQSWInertial,
                                      rotationFromQSWInertialToLVLH,
                                      rotationFromLVLHToLVLHInertial,
                                      rotationFromLVLHInertialToLVLH_CCSDS,
                                      rotationFromLVLH_CCSDSToLVLH_CCSDSInertial,
                                      rotationFromLVLH_CCSDSInertialToVVLH,
                                      rotationFromVVLHToVVLHInertial,
                                      rotationFromVVLHInertialToVNC,
                                      rotationFromVNCToVNCInertial,
                                      rotationFromVNCInertialToNTW,
                                      rotationFromNTWToNTWInertial,
                                      rotationFromNTWInertialToEQW,
                                      rotationFromEQWToENU,
                                      rotationFromENUToNED,
                                      rotationFromNEDToTNW);

        final FieldMatrix<Binary64> rotationMatrixFromTNWToTNW =
                new BlockFieldMatrix<>(rotationFromTNWToTNW.getMatrix());

        // Then
        final RealMatrix identityMatrix = MatrixUtils.createRealIdentityMatrix(3);

        TestUtils.validateFieldMatrix(identityMatrix, rotationMatrixFromTNWToTNW, 1e-15);

    }

    @Test
    @DisplayName("Test all rotation methods")
    void should_return_initial_value_after_multiple_rotations() {
        // Given
        final PVCoordinates pv = new PVCoordinates(new Vector3D(6378000 + 400000, 0, 0),
                                                   new Vector3D(0, 5422.8, 5422.8));

        // When
        final Rotation rotationFromTNWToTNWInertial =
                LOFType.TNW_INERTIAL.rotationFromLOF(LOFType.TNW, pv);

        final Rotation rotationFromTNWInertialToQSW =
                LOFType.QSW.rotationFromLOF(LOFType.TNW_INERTIAL, pv);

        final Rotation rotationFromQSWToQSWInertial =
                LOFType.QSW_INERTIAL.rotationFromLOF(LOFType.QSW, pv);

        final Rotation rotationFromQSWInertialToLVLH =
                LOFType.LVLH.rotationFromLOF(LOFType.QSW_INERTIAL, pv);

        final Rotation rotationFromLVLHToLVLHInertial =
                LOFType.LVLH_INERTIAL.rotationFromLOF(LOFType.LVLH, pv);

        final Rotation rotationFromLVLHInertialToLVLH_CCSDS =
                LOFType.LVLH_CCSDS.rotationFromLOF(LOFType.LVLH_INERTIAL, pv);

        final Rotation rotationFromLVLH_CCSDSToLVLH_CCSDSInertial =
                LOFType.LVLH_CCSDS_INERTIAL.rotationFromLOF(LOFType.LVLH_CCSDS, pv);

        final Rotation rotationFromLVLH_CCSDSInertialToVVLH =
                LOFType.VVLH.rotationFromLOF(LOFType.LVLH_CCSDS_INERTIAL, pv);

        final Rotation rotationFromVVLHToVVLHInertial =
                LOFType.VVLH_INERTIAL.rotationFromLOF(LOFType.VVLH, pv);

        final Rotation rotationFromVVLHInertialToVNC =
                LOFType.VNC.rotationFromLOF(LOFType.VVLH_INERTIAL, pv);

        final Rotation rotationFromVNCToVNCInertial =
                LOFType.VNC_INERTIAL.rotationFromLOF(LOFType.VNC, pv);

        final Rotation rotationFromVNCInertialToNTW =
                LOFType.NTW.rotationFromLOF(LOFType.VNC_INERTIAL, pv);

        final Rotation rotationFromNTWToNTWInertial =
                LOFType.NTW_INERTIAL.rotationFromLOF(LOFType.NTW, pv);

        final Rotation rotationFromNTWInertialToEQW =
                LOFType.EQW.rotationFromLOF(LOFType.NTW_INERTIAL, pv);

        final Rotation rotationFromEQWToENU =
                LOFType.ENU.rotationFromLOF(LOFType.EQW, pv);

        final Rotation rotationFromENUToNED =
                LOFType.NED.rotationFromLOF(LOFType.ENU, pv);

        final Rotation rotationFromNEDToTNW =
                LOFType.rotationFromLOFInToLOFOut(LOFType.NED, LOFType.TNW, pv);

        final Rotation rotationFromTNWToTNW =
                composeRotations(rotationFromTNWToTNWInertial,
                        rotationFromTNWInertialToQSW,
                        rotationFromQSWToQSWInertial,
                        rotationFromQSWInertialToLVLH,
                        rotationFromLVLHToLVLHInertial,
                        rotationFromLVLHInertialToLVLH_CCSDS,
                        rotationFromLVLH_CCSDSToLVLH_CCSDSInertial,
                        rotationFromLVLH_CCSDSInertialToVVLH,
                        rotationFromVVLHToVVLHInertial,
                        rotationFromVVLHInertialToVNC,
                        rotationFromVNCToVNCInertial,
                        rotationFromVNCInertialToNTW,
                        rotationFromNTWToNTWInertial,
                        rotationFromNTWInertialToEQW,
                        rotationFromEQWToENU,
                        rotationFromENUToNED,
                        rotationFromNEDToTNW);

        final RealMatrix rotationMatrixFromTNWToTNW =
                new BlockRealMatrix(rotationFromTNWToTNW.getMatrix());

        // Then
        final RealMatrix identityMatrix = MatrixUtils.createRealIdentityMatrix(3);

        TestUtils.validateRealMatrix(identityMatrix, rotationMatrixFromTNWToTNW, 1e-15);

    }

    @Test
    @DisplayName("Test all rotation methods (field version)")
    void should_return_initial_value_after_multiple_field_rotations() {
        // Given
        final Binary64Field               field = Binary64Field.getInstance();
        final FieldPVCoordinates<Binary64> pv =
                new FieldPVCoordinates<>(new FieldVector3D<>(new Binary64(6378000 + 400000),
                                                             new Binary64(0),
                                                             new Binary64(0)),
                                         new FieldVector3D<>(new Binary64(0),
                                                             new Binary64(5422.8),
                                                             new Binary64(5422.8)));

        // When
        final FieldRotation<Binary64> rotationFromTNWToTNWInertial =
                LOFType.TNW_INERTIAL.rotationFromLOF(field, LOFType.TNW, pv);

        final FieldRotation<Binary64> rotationFromTNWInertialToQSW =
                LOFType.QSW.rotationFromLOF(field, LOFType.TNW_INERTIAL, pv);

        final FieldRotation<Binary64> rotationFromQSWToQSWInertial =
                LOFType.QSW_INERTIAL.rotationFromLOF(field, LOFType.QSW, pv);

        final FieldRotation<Binary64> rotationFromQSWInertialToLVLH =
                LOFType.LVLH.rotationFromLOF(field, LOFType.QSW_INERTIAL, pv);

        final FieldRotation<Binary64> rotationFromLVLHToLVLHInertial =
                LOFType.LVLH_INERTIAL.rotationFromLOF(field, LOFType.LVLH, pv);

        final FieldRotation<Binary64> rotationFromLVLHInertialToLVLH_CCSDS =
                LOFType.LVLH_CCSDS.rotationFromLOF(field, LOFType.LVLH_INERTIAL, pv);

        final FieldRotation<Binary64> rotationFromLVLH_CCSDSToLVLH_CCSDSInertial =
                LOFType.LVLH_CCSDS_INERTIAL.rotationFromLOF(field, LOFType.LVLH_CCSDS, pv);

        final FieldRotation<Binary64> rotationFromLVLH_CCSDSInertialToVVLH =
                LOFType.VVLH.rotationFromLOF(field, LOFType.LVLH_CCSDS_INERTIAL, pv);

        final FieldRotation<Binary64> rotationFromVVLHToVVLHInertial =
                LOFType.VVLH_INERTIAL.rotationFromLOF(field, LOFType.VVLH, pv);

        final FieldRotation<Binary64> rotationFromVVLHInertialToVNC =
                LOFType.VNC.rotationFromLOF(field, LOFType.VVLH_INERTIAL, pv);

        final FieldRotation<Binary64> rotationFromVNCToVNCInertial =
                LOFType.VNC_INERTIAL.rotationFromLOF(field, LOFType.VNC, pv);

        final FieldRotation<Binary64> rotationFromVNCInertialToNTW =
                LOFType.NTW.rotationFromLOF(field, LOFType.VNC_INERTIAL, pv);

        final FieldRotation<Binary64> rotationFromNTWToNTWInertial =
                LOFType.NTW_INERTIAL.rotationFromLOF(field, LOFType.NTW, pv);

        final FieldRotation<Binary64> rotationFromNTWInertialToEQW =
                LOFType.EQW.rotationFromLOF(field, LOFType.NTW_INERTIAL, pv);

        final FieldRotation<Binary64> rotationFromEQWToENU =
                LOFType.ENU.rotationFromLOF(field, LOFType.EQW, pv);

        final FieldRotation<Binary64> rotationFromENUToNED =
                LOFType.NED.rotationFromLOF(field, LOFType.ENU, pv);

        final FieldRotation<Binary64> rotationFromNEDToTNW =
                LOFType.rotationFromLOFInToLOFOut(field, LOFType.NED, LOFType.TNW, pv);

        final FieldRotation<Binary64> rotationFromTNWToTNW =
                composeFieldRotations(rotationFromTNWToTNWInertial,
                                      rotationFromTNWInertialToQSW,
                                      rotationFromQSWToQSWInertial,
                                      rotationFromQSWInertialToLVLH,
                                      rotationFromLVLHToLVLHInertial,
                                      rotationFromLVLHInertialToLVLH_CCSDS,
                                      rotationFromLVLH_CCSDSToLVLH_CCSDSInertial,
                                      rotationFromLVLH_CCSDSInertialToVVLH,
                                      rotationFromVVLHToVVLHInertial,
                                      rotationFromVVLHInertialToVNC,
                                      rotationFromVNCToVNCInertial,
                                      rotationFromVNCInertialToNTW,
                                      rotationFromNTWToNTWInertial,
                                      rotationFromNTWInertialToEQW,
                                      rotationFromEQWToENU,
                                      rotationFromENUToNED,
                                      rotationFromNEDToTNW);

        final FieldMatrix<Binary64> rotationMatrixFromTNWToTNW =
                new BlockFieldMatrix<>(rotationFromTNWToTNW.getMatrix());

        // Then
        final RealMatrix identityMatrix = MatrixUtils.createRealIdentityMatrix(3);

        TestUtils.validateFieldMatrix(identityMatrix, rotationMatrixFromTNWToTNW, 1e-15);

    }

    @Test
    @DisplayName("Test isQuasiInertialMethod")
    void should_return_expected_boolean() {

        // Local orbital frame considered as pseudo-inertial
        Assertions.assertTrue(LOFType.TNW_INERTIAL.isQuasiInertial());
        Assertions.assertTrue(LOFType.NTW_INERTIAL.isQuasiInertial());
        Assertions.assertTrue(LOFType.QSW_INERTIAL.isQuasiInertial());
        Assertions.assertTrue(LOFType.VNC_INERTIAL.isQuasiInertial());
        Assertions.assertTrue(LOFType.LVLH_INERTIAL.isQuasiInertial());
        Assertions.assertTrue(LOFType.LVLH_CCSDS_INERTIAL.isQuasiInertial());
        Assertions.assertTrue(LOFType.EQW.isQuasiInertial());
        Assertions.assertTrue(LOFType.VVLH_INERTIAL.isQuasiInertial());

        // Local orbital frame considered as non pseudo-inertial
        Assertions.assertFalse(LOFType.TNW.isQuasiInertial());
        Assertions.assertFalse(LOFType.NTW.isQuasiInertial());
        Assertions.assertFalse(LOFType.QSW.isQuasiInertial());
        Assertions.assertFalse(LOFType.VNC.isQuasiInertial());
        Assertions.assertFalse(LOFType.LVLH.isQuasiInertial());
        Assertions.assertFalse(LOFType.LVLH_CCSDS.isQuasiInertial());
        Assertions.assertFalse(LOFType.VVLH.isQuasiInertial());
        Assertions.assertFalse(LOFType.ENU.isQuasiInertial());
        Assertions.assertFalse(LOFType.NED.isQuasiInertial());

    }

    @Test
    public void testTransformToInertial() {
        final AbsoluteDate      date    = initDate.shiftedBy(400);
        final PVCoordinates     pv      = provider.getPVCoordinates(date, inertialFrame);
        final Transform         tInv    = LOFType.QSW.transformToInertial(date, pv);
        final Transform         tInvRef = LOFType.QSW.transformFromInertial(date, pv).getInverse();
        final double absTol = 2e-16;

        // Check that transformFromInertial() and transformToInertial() are perfect inverses within some tight tolerance
        Assertions.assertTrue(tInv.getDate().isCloseTo(tInvRef.getDate(), absTol));

        Assertions.assertEquals(0, tInv.getCartesian().getPosition().distance(tInvRef.getCartesian().getPosition()), absTol);
        Assertions.assertEquals(0, tInv.getCartesian().getVelocity().distance(tInvRef.getCartesian().getVelocity()), absTol);
        Assertions.assertEquals(0, tInv.getCartesian().getAcceleration().distance(tInvRef.getCartesian().getAcceleration()), absTol);

        Assertions.assertEquals(0, Rotation.distance(tInv.getRotation(), tInvRef.getRotation()), absTol);
        Assertions.assertEquals(0, tInv.getRotationRate().distance(tInvRef.getRotationRate()), absTol);
    }

    @Test
    public void testTransformToInertialField() {
        // Given
        final Field<Binary64>        field = Binary64Field.getInstance();
        FieldAbsoluteDate<Binary64>  date  = new FieldAbsoluteDate<>(field, initDate.shiftedBy(400));
        FieldPVCoordinates<Binary64> pv    = new FieldPVCoordinates<>(field,
                provider.getPVCoordinates(date.toAbsoluteDate(),
                        inertialFrame));

        // When
        final FieldTransform<Binary64> tInv = LOFType.QSW.transformToInertial(date, pv);

        // Then
        // Check that transformFromInertial() and transformToInertial() are perfect inverses within some tight tolerance
        final double absTol = 2e-16;
        final FieldTransform<Binary64> tInvRef = LOFType.QSW.transformFromInertial(date, pv).getInverse();
        Assertions.assertTrue(tInv.getDate().isCloseTo(tInvRef.getDate(), absTol));

        Assertions.assertEquals(Binary64.ZERO, tInv.getCartesian().getPosition().distance(tInvRef.getCartesian().getPosition()));
        Assertions.assertEquals(Binary64.ZERO, tInv.getCartesian().getVelocity().distance(tInvRef.getCartesian().getVelocity()));
        Assertions.assertEquals(Binary64.ZERO, tInv.getCartesian().getAcceleration().distance(tInvRef.getCartesian().getAcceleration()));

        Assertions.assertEquals(Binary64.ZERO, FieldRotation.distance(tInv.getRotation(), tInvRef.getRotation()));
        Assertions.assertEquals(Binary64.ZERO, tInv.getRotationRate().distance(tInvRef.getRotationRate()));
    }

    @Test
    public void testRotationToInertial() {
        // Given
        final AbsoluteDate      date    = initDate.shiftedBy(400);
        final PVCoordinates     pv      = provider.getPVCoordinates(date, inertialFrame);

        // When
        final Rotation          rInv    = LOFType.QSW.rotationToInertial(date, pv);

        // Then
        // Check that rotationFromInertial() and rotationToInertial() are perfect inverses within some tight tolerance
        final double absTol = 2e-16;
        final Rotation          rInvRef = LOFType.QSW.rotationFromInertial(date, pv).revert();
        Assertions.assertEquals(0, Rotation.distance(rInv, rInvRef), absTol);
    }

    @Test
    public void testRotationToInertialField() {
        // Given
        final Field<Binary64>        field = Binary64Field.getInstance();
        FieldAbsoluteDate<Binary64>  date  = new FieldAbsoluteDate<>(field, initDate.shiftedBy(400));
        FieldPVCoordinates<Binary64> pv    = new FieldPVCoordinates<>(field,
                provider.getPVCoordinates(date.toAbsoluteDate(),
                        inertialFrame));

        // When
        final FieldRotation<Binary64> rInv = LOFType.QSW.rotationToInertial(field, date, pv);

        // Then
        // Check that rotationFromInertial() and rotationToInertial() are perfect inverses within some tight tolerance
        final FieldRotation<Binary64> rInvRef = LOFType.QSW.rotationFromInertial(field, date, pv).revert();
        Assertions.assertEquals(Binary64.ZERO, FieldRotation.distance(rInv, rInvRef));
    }

    private Rotation composeRotations(final Rotation... rotations) {

        Rotation composedRotations = null;

        for (Rotation rotation : rotations) {
            if (composedRotations == null) {
                composedRotations = rotation;
            }
            else {
                composedRotations = composedRotations.compose(rotation, RotationConvention.FRAME_TRANSFORM);
            }
        }

        return composedRotations;
    }

    @SafeVarargs private <T extends CalculusFieldElement<T>> FieldRotation<T> composeFieldRotations(
            final FieldRotation<T>... rotations) {

        FieldRotation<T> composedRotations = null;

        for (FieldRotation<T> rotation : rotations) {
            if (composedRotations == null) {
                composedRotations = rotation;
            }
            else {
                composedRotations = composedRotations.compose(rotation, RotationConvention.FRAME_TRANSFORM);
            }
        }

        return composedRotations;
    }

    private Transform composeTransform(final AbsoluteDate date, final Transform... transforms){
        Transform composedTransform = null;

        for (Transform transform : transforms) {
            if (composedTransform == null) {
                composedTransform = transform;
            }
            else {
                composedTransform = new Transform(date, composedTransform, transform);
            }
        }

        return composedTransform;
    }

    @SafeVarargs
    private <T extends CalculusFieldElement<T>> FieldTransform<T> composeFieldTransform(
            final FieldAbsoluteDate<T> date,
            final FieldTransform<T>... transforms) {
        FieldTransform<T> composedTransform = null;

        for (FieldTransform<T> transform : transforms) {
            if (composedTransform == null) {
                composedTransform = transform;
            }
            else {
                composedTransform = new FieldTransform<>(date, composedTransform, transform);
            }
        }

        return composedTransform;
    }

    private void checkFrame(LOFType type, AbsoluteDate date,
                            Vector3D expectedXDirection, Vector3D expectedYDirection,
                            Vector3D expectedZDirection, Vector3D expectedRotationDirection) {
        LocalOrbitalFrame lof = new LocalOrbitalFrame(FramesFactory.getGCRF(), type, provider, type.name());

        Transform     t   = lof.getTransformTo(FramesFactory.getGCRF(), date);
        PVCoordinates pv1 = t.transformPVCoordinates(PVCoordinates.ZERO);
        Vector3D      p1  = pv1.getPosition();
        Vector3D      v1  = pv1.getVelocity();
        PVCoordinates pv2 = provider.getPVCoordinates(date, FramesFactory.getGCRF());
        Vector3D      p2  = pv2.getPosition();
        Vector3D      v2  = pv2.getVelocity();
        Assertions.assertEquals(0, p1.subtract(p2).getNorm(), 1.0e-14 * p1.getNorm());
        Assertions.assertEquals(0, v1.subtract(v2).getNorm(), 1.0e-14 * v1.getNorm());

        Vector3D xDirection = t.transformVector(Vector3D.PLUS_I);
        Vector3D yDirection = t.transformVector(Vector3D.PLUS_J);
        Vector3D zDirection = t.transformVector(Vector3D.PLUS_K);
        Assertions.assertEquals(0, Vector3D.angle(expectedXDirection, xDirection), 2.0e-15);
        Assertions.assertEquals(0, Vector3D.angle(expectedYDirection, yDirection), 1.0e-15);
        Assertions.assertEquals(0, Vector3D.angle(expectedZDirection, zDirection), 1.0e-15);
        Assertions.assertEquals(0, Vector3D.angle(expectedRotationDirection, t.getRotationRate()), 1.0e-15);

        Assertions.assertEquals(initialOrbit.getKeplerianMeanMotion(), t.getRotationRate().getNorm(), 1.0e-7);

        UnivariateDerivative1Field                field     = UnivariateDerivative1Field.getInstance();
        UnivariateDerivative1                     delta     = new UnivariateDerivative1(0.0, 1.0);
        FieldAbsoluteDate<UnivariateDerivative1>  fieldDate = new FieldAbsoluteDate<>(field, date).shiftedBy(delta);
        Assertions.assertFalse(fieldDate.hasZeroField());

        FieldTransform<UnivariateDerivative1>     fieldT    = lof.getTransformTo(FramesFactory.getGCRF(), fieldDate);
        FieldPVCoordinates<UnivariateDerivative1> fieldPV1  = fieldT.transformPVCoordinates(PVCoordinates.ZERO);
        FieldVector3D<UnivariateDerivative1>      fieldP1   = fieldPV1.getPosition();
        FieldVector3D<UnivariateDerivative1>      fieldV1   = fieldPV1.getVelocity();
        FieldPVCoordinates<UnivariateDerivative1> fieldPV2  = provider.getPVCoordinates(fieldDate, FramesFactory.getGCRF());
        FieldVector3D<UnivariateDerivative1>      fieldP2   = fieldPV2.getPosition();
        FieldVector3D<UnivariateDerivative1>      fieldV2   = fieldPV2.getVelocity();

        Assertions.assertEquals(0, fieldP1.subtract(fieldP2).getNorm().getReal(), 1.0e-14 * p1.getNorm());
        Assertions.assertEquals(0, fieldV1.subtract(fieldV2).getNorm().getReal(), 1.0e-14 * v1.getNorm());

        FieldVector3D<UnivariateDerivative1> fieldXDirection = t.transformVector(FieldVector3D.getPlusI(field));
        FieldVector3D<UnivariateDerivative1> fieldYDirection = t.transformVector(FieldVector3D.getPlusJ(field));
        FieldVector3D<UnivariateDerivative1> fieldZDirection = t.transformVector(FieldVector3D.getPlusK(field));
        Assertions.assertEquals(0, Vector3D.angle(expectedXDirection, fieldXDirection.toVector3D()), 2.0e-15);
        Assertions.assertEquals(0, Vector3D.angle(expectedYDirection, fieldYDirection.toVector3D()), 1.0e-15);
        Assertions.assertEquals(0, Vector3D.angle(expectedZDirection, fieldZDirection.toVector3D()), 1.0e-15);
        Assertions.assertEquals(0, Vector3D.angle(expectedRotationDirection, fieldT.getRotationRate().toVector3D()), 1.0e-15);

        Assertions.assertEquals(initialOrbit.getKeplerianMeanMotion(), fieldT.getRotationRate().getNorm().getReal(), 1.0e-7);
    }

    @BeforeEach
    public void setUp() {
        inertialFrame = FramesFactory.getGCRF();
        initDate = AbsoluteDate.J2000_EPOCH.shiftedBy(584.);
        initialOrbit =
                new KeplerianOrbit(7209668.0, 0.5e-4, 1.7, 2.1, 2.9, 6.2, PositionAngleType.TRUE,
                                   inertialFrame, initDate, 3.986004415e14);
        provider = new KeplerianExtendedPositionProvider(initialOrbit);

    }

    private Frame                    inertialFrame;
    private AbsoluteDate             initDate;
    private Orbit                    initialOrbit;
    private ExtendedPositionProvider provider;

}
