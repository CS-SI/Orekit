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
package org.orekit.control.relative.forced;

import org.hipparchus.geometry.euclidean.threed.Vector3D;
import org.hipparchus.util.FastMath;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.orekit.TestUtils;
import org.orekit.errors.OrekitException;
import org.orekit.errors.OrekitMessages;
import org.orekit.frames.LOFType;
import org.orekit.time.AbsoluteDate;
import org.orekit.utils.TimeStampedPVCoordinates;

import java.util.List;

class CircularMotionTest {

	/**
	 * Assess that a retrograde circle reverses the order of the prograde
	 * waypoints.
	 */
	@Test
	void testComputeWayPointsRetrograde() {
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		final List<TimeStampedPVCoordinates> prograde =
						new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 10, 1, 0, false).waypoints();
		final List<TimeStampedPVCoordinates> retrograde =
						new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 10, 1, 0, true).waypoints();
		for (int i = 0; i < prograde.size(); i++) {
			Assertions.assertEquals(prograde.get(i).getDate().toDouble(), retrograde.get(i).getDate().toDouble(), 0);
			TestUtils.validateVector3D(prograde.get(prograde.size() - (i + 1)).getPosition(),
			                           retrograde.get(i).getPosition(), 0);
		}
	}

	/**
	 * Assess the computation of the forced circular waypoints, simplest case.
	 */
	@Test
	void testComputeWayPoints() {
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		final CircularMotion motion = new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 10, 1, 0, false);
		final List<TimeStampedPVCoordinates> waypoints = motion.waypoints();
		Assertions.assertEquals(LOFType.QSW, motion.getLOF());
		for (int i = 0; i < waypoints.size(); i++) {
			Assertions.assertEquals(epoch.shiftedBy(1000. / 10 * i).toDouble(), waypoints.get(i).getDate().toDouble(),
			                        0);
			TestUtils.validateVector3D(new Vector3D(
							100 * FastMath.sin(i * 2 * FastMath.PI / 10),
							-100 * FastMath.cos(i * 2 * FastMath.PI / 10),
							0), waypoints.get(i).getPosition(), 2.45e-14);
			TestUtils.validateVector3D(Vector3D.ZERO, waypoints.get(i).getVelocity(), 0);
		}
	}

	/**
	 * Assess that waypoints repeat identically, one period apart, across multiple revolutions.
	 */
	@Test
	void testComputeWayPointsMultiRevolution() {
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		final List<TimeStampedPVCoordinates> waypoints =
						new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 10, 2, 0, false).waypoints();
		for (int i = 1; i < 11; i++) {
			Assertions.assertEquals(waypoints.get(i).getDate().toDouble() + 1000,
			                        waypoints.get(10 + i).getDate().toDouble(), 0);
			TestUtils.validateVector3D(waypoints.get(i).getPosition(), waypoints.get(10 + i).getPosition(), 0);
		}
	}

	/**
	 * Assess the center offset is simply added to every waypoint's position.
	 */
	@Test
	void testComputeWayPointsCenterOffset() {
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		final List<TimeStampedPVCoordinates> waypoints =
						new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 10, 1, 0, false).waypoints();
		final List<TimeStampedPVCoordinates> offsetWaypoints =
						new CircularMotion(epoch, new Vector3D(0, 10, 0), 100, 0, 0, 1000, 10, 1, 0, false).waypoints();
		for (int i = 0; i < waypoints.size(); i++) {
			TestUtils.validateVector3D(waypoints.get(i).getPosition().add(new Vector3D(0, 10, 0)),
			                           offsetWaypoints.get(i).getPosition(), 0);
		}
	}

	/**
	 * Assess a start angle shifts the sequence of waypoints along the circle.
	 */
	@Test
	void testComputeWayPointsStartAngle() {
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		final List<TimeStampedPVCoordinates> waypoints =
						new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 4, 1, 0, false).waypoints();
		final List<TimeStampedPVCoordinates> waypointsWithStartAngle =
						new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 4, 1, FastMath.PI / 2, false).waypoints();
		for (int i = 0; i < waypoints.size() - 1; i++) {
			Assertions.assertEquals(waypoints.get(i).getDate().toDouble(),
			                        waypointsWithStartAngle.get(i).getDate().toDouble(), 0);
			TestUtils.validateVector3D(waypoints.get(i + 1).getPosition(), waypointsWithStartAngle.get(i).getPosition(),
			                           2.45e-14);
		}
	}

	/** Radius, orbit duration, points per orbit and number of revolutions must be strictly positive. */
	@Test
	void testInvalidParameters() {
		final AbsoluteDate epoch = AbsoluteDate.J2000_EPOCH;
		Assertions.assertThrows(OrekitException.class, () -> new CircularMotion(epoch, Vector3D.ZERO, 0, 0, 0, 1000, 10, 1, 0, false));
		Assertions.assertThrows(OrekitException.class, () -> new CircularMotion(epoch, Vector3D.ZERO, -1, 0, 0, 1000, 10, 1, 0, false));
		Assertions.assertThrows(OrekitException.class, () -> new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 0, 10, 1, 0, false));
		Assertions.assertThrows(OrekitException.class, () -> new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, -1000, 10, 1, 0, false));
		Assertions.assertThrows(OrekitException.class, () -> new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 0, 1, 0, false));
		Assertions.assertThrows(OrekitException.class, () -> new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 10, 0, 0, false));
		final OrekitException exception = Assertions.assertThrows(OrekitException.class, () ->
						new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 10, -2, 0, false));
		Assertions.assertEquals(OrekitMessages.NOT_STRICTLY_POSITIVE, exception.getSpecifier());
		Assertions.assertDoesNotThrow(() -> new CircularMotion(epoch, Vector3D.ZERO, 100, 0, 0, 1000, 1, 1, 0, false));
	}
}
