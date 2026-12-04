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
package org.orekit.files.rinex.navigation.parsers.ephemeris;

import org.orekit.files.rinex.navigation.parsers.ParseInfo;
import org.orekit.propagation.analytical.gnss.data.LegacyNavigationMessage;
import org.orekit.propagation.analytical.gnss.data.LegacyNavigationMessageFactory;
import org.orekit.time.GNSSDate;
import org.orekit.utils.units.Unit;

/** Parser for legacy navigation messages.
 * @param <T> type of the navigation message
 * @param <F> type of the navigation message factory
 * @author Bryan Cazabonne
 * @author Luc Maisonobe
 * @since 14.0
 */
public abstract class LegacyNavigationParser<T extends LegacyNavigationMessage<T>,
                                             F extends LegacyNavigationMessageFactory<T>>
    extends AbstractNavigationParser<T, F> {

    /** Simple constructor.
     * @param parseInfo container for parsing data
     * @param factory factory for navigation message
     */
    protected LegacyNavigationParser(final ParseInfo parseInfo, final F factory) {
        super(parseInfo, factory);
    }

    /** {@inheritDoc} */
    @Override
    public void parseLine01() {
        super.parseLine01();
        getFactory().setIode(getParseInfo().parseInt1());
    }

     /** {@inheritDoc} */
    @Override
    public void parseLine05() {
        super.parseLine05();
        final ParseInfo parseInfo = getParseInfo();
        final F factory = getFactory();
        factory.setL2Codes(parseInfo.parseInt2());
        factory.setL2PFlags(parseInfo.parseInt4());
    }

    /** {@inheritDoc} */
    @Override
    public void parseLine06() {
        final ParseInfo parseInfo = getParseInfo();
        final F factory = getFactory();
        factory.setSvAccuracy(parseInfo.parseDouble1(Unit.METRE));
        factory.setSvHealth(parseInfo.parseInt2());
        factory.setTgd(parseInfo.parseDouble3(Unit.SECOND));
        factory.setIodc(parseInfo.parseInt4());
    }

    /** {@inheritDoc} */
    @Override
    public void parseLine07() {
        final ParseInfo parseInfo = getParseInfo();
        final F factory = getFactory();
        factory.setTransmissionTime(new GNSSDate(factory.getTimeOfEphemeris().getWeekNumber(),
                                                 parseInfo.parseDouble1(Unit.SECOND),
                                                 factory.getSystem(), parseInfo.getTimeScales()));
        factory.setFitInterval(parseInfo.parseInt2());
        parseInfo.closePendingRecord();
    }

}
