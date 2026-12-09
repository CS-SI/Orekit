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
package org.orekit.gnss.metric.parser;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class DataTypeTest {

    @Test
    public void testBit1() {
        check(DataType.BIT_1,  0L,            0L);
        check(DataType.BIT_1,  1L,            0L);
        check(DataType.BIT_1, -1L,            1L);
        check(DataType.BIT_1,  0x1L << 63,     1L);
        check(DataType.BIT_1, Long.MAX_VALUE, 0L);
    }

    @Test
    public void testBit2() {
        check(DataType.BIT_2,  0L,            0L);
        check(DataType.BIT_2,  1L,            0L);
        check(DataType.BIT_2, -1L,            3L);
        check(DataType.BIT_2,  0x1L << 63,     2L);
        check(DataType.BIT_2, Long.MAX_VALUE, 1L);
    }

    @Test
    public void testBit3() {
        check(DataType.BIT_3,  0L,            0L);
        check(DataType.BIT_3,  1L,            0L);
        check(DataType.BIT_3, -1L,            7L);
        check(DataType.BIT_3,  0x1L << 63,     4L);
        check(DataType.BIT_3, Long.MAX_VALUE, 3L);
    }

    @Test
    public void testBit4() {
        check(DataType.BIT_4,  0L,             0L);
        check(DataType.BIT_4,  1L,             0L);
        check(DataType.BIT_4, -1L,            15L);
        check(DataType.BIT_4,  0x1L << 63,      8L);
        check(DataType.BIT_4, Long.MAX_VALUE,  7L);
    }

    @Test
    public void testBit6() {
        check(DataType.BIT_6,  0L,             0L);
        check(DataType.BIT_6,  1L,             0L);
        check(DataType.BIT_6, -1L,            63L);
        check(DataType.BIT_6,  0x1L << 63,     32L);
        check(DataType.BIT_6, Long.MAX_VALUE, 31L);
    }

    @Test
    public void testBit7() {
        check(DataType.BIT_7,  0L,              0L);
        check(DataType.BIT_7,  1L,              0L);
        check(DataType.BIT_7, -1L,            127L);
        check(DataType.BIT_7,  0x1L << 63,      64L);
        check(DataType.BIT_7, Long.MAX_VALUE,  63L);
    }

    @Test
    public void testBit8() {
        check(DataType.BIT_8,  0L,              0L);
        check(DataType.BIT_8,  1L,              0L);
        check(DataType.BIT_8, -1L,            255L);
        check(DataType.BIT_8,  0x1L << 63,     128L);
        check(DataType.BIT_8, Long.MAX_VALUE, 127L);
    }

    @Test
    public void testBit10() {
        check(DataType.BIT_10,  0L,               0L);
        check(DataType.BIT_10,  1L,               0L);
        check(DataType.BIT_10, -1L,            1023L);
        check(DataType.BIT_10,  0x1L << 63,     512L);
        check(DataType.BIT_10, Long.MAX_VALUE, 511L);
    }

    @Test
    public void testBit12() {
        check(DataType.BIT_12,  0L,               0L);
        check(DataType.BIT_12,  1L,               0L);
        check(DataType.BIT_12, -1L,            4095L);
        check(DataType.BIT_12,  0x1L << 63,     2048L);
        check(DataType.BIT_12, Long.MAX_VALUE, 2047L);
    }

    @Test
    public void testBit24() {
        check(DataType.BIT_24,  0L,                   0L);
        check(DataType.BIT_24,  1L,                   0L);
        check(DataType.BIT_24, -1L,            16777215L);
        check(DataType.BIT_24,  0x1L << 63,      8388608L);
        check(DataType.BIT_24, Long.MAX_VALUE,  8388607L);
    }

    @Test
    public void testBit32() {
        check(DataType.BIT_32,  0L,                     0L);
        check(DataType.BIT_32,  1L,                     0L);
        check(DataType.BIT_32, -1L,            4294967295L);
        check(DataType.BIT_32,  0x1L << 63,     2147483648L);
        check(DataType.BIT_32, Long.MAX_VALUE, 2147483647L);
    }

    @Test
    public void testInt6() {
        check(DataType.INT_6,  0L,               0L);
        check(DataType.INT_6,  1L,               0L);
        check(DataType.INT_6, -1L,              -1L);
        check(DataType.INT_6,  0x1L << 63,      null);
        check(DataType.INT_6, Long.MAX_VALUE,  31L);
    }

    @Test
    public void testInt8() {
        check(DataType.INT_8,  0L,               0L);
        check(DataType.INT_8,  1L,               0L);
        check(DataType.INT_8, -1L,              -1L);
        check(DataType.INT_8,  0x1L << 63,      null);
        check(DataType.INT_8, Long.MAX_VALUE,  127L);
    }

    @Test
    public void testInt9() {
        check(DataType.INT_9,  0L,               0L);
        check(DataType.INT_9,  1L,               0L);
        check(DataType.INT_9, -1L,              -1L);
        check(DataType.INT_9,  0x1L << 63,      null);
        check(DataType.INT_9, Long.MAX_VALUE,  255L);
    }

    @Test
    public void testInt10() {
        check(DataType.INT_10,  0L,               0L);
        check(DataType.INT_10,  1L,               0L);
        check(DataType.INT_10, -1L,              -1L);
        check(DataType.INT_10,  0x1L << 63,      null);
        check(DataType.INT_10, Long.MAX_VALUE,  511L);
    }

    @Test
    public void testInt11() {
        check(DataType.INT_11,  0L,                0L);
        check(DataType.INT_11,  1L,                0L);
        check(DataType.INT_11, -1L,               -1L);
        check(DataType.INT_11,  0x1L << 63,       null);
        check(DataType.INT_11, Long.MAX_VALUE,  1023L);
    }

    @Test
    public void testInt14() {
        check(DataType.INT_14,  0L,               0L);
        check(DataType.INT_14,  1L,               0L);
        check(DataType.INT_14, -1L,              -1L);
        check(DataType.INT_14,  0x1L << 63,      null);
        check(DataType.INT_14, Long.MAX_VALUE, 8191L);
    }

    @Test
    public void testInt15() {
        check(DataType.INT_15,  0L,               0L);
        check(DataType.INT_15,  1L,               0L);
        check(DataType.INT_15, -1L,              -1L);
        check(DataType.INT_15,  0x1L << 63,      null);
        check(DataType.INT_15, Long.MAX_VALUE, 16383L);
    }

    @Test
    public void testInt16() {
        check(DataType.INT_16,  0L,                0L);
        check(DataType.INT_16,  1L,                0L);
        check(DataType.INT_16, -1L,               -1L);
        check(DataType.INT_16,  0x1L << 63,       null);
        check(DataType.INT_16, Long.MAX_VALUE, 32767L);
    }

    @Test
    public void testInt17() {
        check(DataType.INT_17,  0L,                0L);
        check(DataType.INT_17,  1L,                0L);
        check(DataType.INT_17, -1L,               -1L);
        check(DataType.INT_17,  0x1L << 63,       null);
        check(DataType.INT_17, Long.MAX_VALUE, 65535L);
    }

    @Test
    public void testInt18() {
        check(DataType.INT_18,  0L,                 0L);
        check(DataType.INT_18,  1L,                 0L);
        check(DataType.INT_18, -1L,                -1L);
        check(DataType.INT_18,  0x1L << 63,        null);
        check(DataType.INT_18, Long.MAX_VALUE, 131071L);
    }

    @Test
    public void testInt19() {
        check(DataType.INT_19,  0L,                 0L);
        check(DataType.INT_19,  1L,                 0L);
        check(DataType.INT_19, -1L,                -1L);
        check(DataType.INT_19,  0x1L << 63,        null);
        check(DataType.INT_19, Long.MAX_VALUE, 262143L);
    }

    @Test
    public void testInt20() {
        check(DataType.INT_20,  0L,                  0L);
        check(DataType.INT_20,  1L,                  0L);
        check(DataType.INT_20, -1L,                 -1L);
        check(DataType.INT_20,  0x1L << 63,         null);
        check(DataType.INT_20, Long.MAX_VALUE,  524287L);
    }

    @Test
    public void testInt21() {
        check(DataType.INT_21,  0L,                  0L);
        check(DataType.INT_21,  1L,                  0L);
        check(DataType.INT_21, -1L,                 -1L);
        check(DataType.INT_21,  0x1L << 63,         null);
        check(DataType.INT_21, Long.MAX_VALUE, 1048575L);
    }

    @Test
    public void testInt22() {
        check(DataType.INT_22,  0L,                  0L);
        check(DataType.INT_22,  1L,                  0L);
        check(DataType.INT_22, -1L,                 -1L);
        check(DataType.INT_22,  0x1L << 63,         null);
        check(DataType.INT_22, Long.MAX_VALUE, 2097151L);
    }

    @Test
    public void testInt23() {
        check(DataType.INT_23,  0L,                  0L);
        check(DataType.INT_23,  1L,                  0L);
        check(DataType.INT_23, -1L,                 -1L);
        check(DataType.INT_23,  0x1L << 63,         null);
        check(DataType.INT_23, Long.MAX_VALUE, 4194303L);
    }

    @Test
    public void testInt24() {
        check(DataType.INT_24,  0L,                  0L);
        check(DataType.INT_24,  1L,                  0L);
        check(DataType.INT_24, -1L,                 -1L);
        check(DataType.INT_24,  0x1L << 63,         null);
        check(DataType.INT_24, Long.MAX_VALUE, 8388607L);
    }

    @Test
    public void testInt25() {
        check(DataType.INT_25,  0L,                   0L);
        check(DataType.INT_25,  1L,                   0L);
        check(DataType.INT_25, -1L,                  -1L);
        check(DataType.INT_25,  0x1L << 63,          null);
        check(DataType.INT_25, Long.MAX_VALUE, 16777215L);
    }

    @Test
    public void testInt26() {
        check(DataType.INT_26,  0L,                   0L);
        check(DataType.INT_26,  1L,                   0L);
        check(DataType.INT_26, -1L,                  -1L);
        check(DataType.INT_26,  0x1L << 63,          null);
        check(DataType.INT_26, Long.MAX_VALUE, 33554431L);
    }

    @Test
    public void testInt27() {
        check(DataType.INT_27,  0L,                   0L);
        check(DataType.INT_27,  1L,                   0L);
        check(DataType.INT_27, -1L,                  -1L);
        check(DataType.INT_27,  0x1L << 63,          null);
        check(DataType.INT_27, Long.MAX_VALUE, 67108863L);
    }

    @Test
    public void testInt30() {
        check(DataType.INT_30,  0L,                    0L);
        check(DataType.INT_30,  1L,                    0L);
        check(DataType.INT_30, -1L,                   -1L);
        check(DataType.INT_30,  0x1L << 63,           null);
        check(DataType.INT_30, Long.MAX_VALUE, 536870911L);
    }

    @Test
    public void testInt31() {
        check(DataType.INT_31,  0L,                    0L);
        check(DataType.INT_31,  1L,                    0L);
        check(DataType.INT_31, -1L,                   -1L);
        check(DataType.INT_31,  0x1L << 63,           null);
        check(DataType.INT_31, Long.MAX_VALUE, 1073741823L);
    }

    @Test
    public void testInt32() {
        check(DataType.INT_32,  0L,                     0L);
        check(DataType.INT_32,  1L,                     0L);
        check(DataType.INT_32, -1L,                    -1L);
        check(DataType.INT_32,  0x1L << 63,            null);
        check(DataType.INT_32, Long.MAX_VALUE, 2147483647L);
    }

    @Test
    public void testInt34() {
        check(DataType.INT_34,  0L,                     0L);
        check(DataType.INT_34,  1L,                     0L);
        check(DataType.INT_34, -1L,                    -1L);
        check(DataType.INT_34,  0x1L << 63,            null);
        check(DataType.INT_34, Long.MAX_VALUE, 8589934591L);
    }

    @Test
    public void testInt35() {
        check(DataType.INT_35,  0L,                     0L);
        check(DataType.INT_35,  1L,                     0L);
        check(DataType.INT_35, -1L,                    -1L);
        check(DataType.INT_35,  0x1L << 63,            null);
        check(DataType.INT_35, Long.MAX_VALUE, 17179869183L);
    }

    @Test
    public void testInt38() {
        check(DataType.INT_38,  0L,                        0L);
        check(DataType.INT_38,  1L,                        0L);
        check(DataType.INT_38, -1L,                       -1L);
        check(DataType.INT_38,  0x1L << 63,               null);
        check(DataType.INT_38, Long.MAX_VALUE,  137438953471L);
    }

    @Test
    public void testUint2() {
        check(DataType.U_INT_2,  0L,            0L);
        check(DataType.U_INT_2,  1L,            0L);
        check(DataType.U_INT_2, -1L,            3L);
        check(DataType.U_INT_2,  0x1L << 63,     2L);
        check(DataType.U_INT_2, Long.MAX_VALUE, 1L);
    }

    @Test
    public void testUint3() {
        check(DataType.U_INT_3,  0L,            0L);
        check(DataType.U_INT_3,  1L,            0L);
        check(DataType.U_INT_3, -1L,            7L);
        check(DataType.U_INT_3,  0x1L << 63,     4L);
        check(DataType.U_INT_3, Long.MAX_VALUE, 3L);
    }

    @Test
    public void testUint4() {
        check(DataType.U_INT_4,  0L,             0L);
        check(DataType.U_INT_4,  1L,             0L);
        check(DataType.U_INT_4, -1L,            15L);
        check(DataType.U_INT_4,  0x1L << 63,      8L);
        check(DataType.U_INT_4, Long.MAX_VALUE,  7L);
    }

    @Test
    public void testUint5() {
        check(DataType.U_INT_5,  0L,             0L);
        check(DataType.U_INT_5,  1L,             0L);
        check(DataType.U_INT_5, -1L,            31L);
        check(DataType.U_INT_5,  0x1L << 63,     16L);
        check(DataType.U_INT_5, Long.MAX_VALUE, 15L);
    }

    @Test
    public void testUint6() {
        check(DataType.U_INT_6,  0L,             0L);
        check(DataType.U_INT_6,  1L,             0L);
        check(DataType.U_INT_6, -1L,            63L);
        check(DataType.U_INT_6,  0x1L << 63,     32L);
        check(DataType.U_INT_6, Long.MAX_VALUE, 31L);
    }

    @Test
    public void testUint7() {
        check(DataType.U_INT_7,  0L,              0L);
        check(DataType.U_INT_7,  1L,              0L);
        check(DataType.U_INT_7, -1L,            127L);
        check(DataType.U_INT_7,  0x1L << 63,      64L);
        check(DataType.U_INT_7, Long.MAX_VALUE,  63L);
    }

    @Test
    public void testUint8() {
        check(DataType.U_INT_8,  0L,              0L);
        check(DataType.U_INT_8,  1L,              0L);
        check(DataType.U_INT_8, -1L,            255L);
        check(DataType.U_INT_8,  0x1L << 63,     128L);
        check(DataType.U_INT_8, Long.MAX_VALUE, 127L);
    }

    @Test
    public void testUint9() {
        check(DataType.U_INT_9,  0L,              0L);
        check(DataType.U_INT_9,  1L,              0L);
        check(DataType.U_INT_9, -1L,            511L);
        check(DataType.U_INT_9,  0x1L << 63,     256L);
        check(DataType.U_INT_9, Long.MAX_VALUE, 255L);
    }

    @Test
    public void testUint10() {
        check(DataType.U_INT_10,  0L,               0L);
        check(DataType.U_INT_10,  1L,               0L);
        check(DataType.U_INT_10, -1L,            1023L);
        check(DataType.U_INT_10,  0x1L << 63,      512L);
        check(DataType.U_INT_10, Long.MAX_VALUE,  511L);
    }

    @Test
    public void testUint11() {
        check(DataType.U_INT_11,  0L,               0L);
        check(DataType.U_INT_11,  1L,               0L);
        check(DataType.U_INT_11, -1L,            2047L);
        check(DataType.U_INT_11,  0x1L << 63,     1024L);
        check(DataType.U_INT_11, Long.MAX_VALUE, 1023L);
    }

    @Test
    public void testUint12() {
        check(DataType.U_INT_12,  0L,               0L);
        check(DataType.U_INT_12,  1L,               0L);
        check(DataType.U_INT_12, -1L,            4095L);
        check(DataType.U_INT_12,  0x1L << 63,     2048L);
        check(DataType.U_INT_12, Long.MAX_VALUE, 2047L);
    }

    @Test
    public void testUint13() {
        check(DataType.U_INT_13,  0L,               0L);
        check(DataType.U_INT_13,  1L,               0L);
        check(DataType.U_INT_13, -1L,            8191L);
        check(DataType.U_INT_13,  0x1L << 63,     4096L);
        check(DataType.U_INT_13, Long.MAX_VALUE, 4095L);
    }

    @Test
    public void testUint14() {
        check(DataType.U_INT_14,  0L,                0L);
        check(DataType.U_INT_14,  1L,                0L);
        check(DataType.U_INT_14, -1L,            16383L);
        check(DataType.U_INT_14,  0x1L << 63,      8192L);
        check(DataType.U_INT_14, Long.MAX_VALUE,  8191L);
    }

    @Test
    public void testUint16() {
        check(DataType.U_INT_16,  0L,                0L);
        check(DataType.U_INT_16,  1L,                0L);
        check(DataType.U_INT_16, -1L,            65535L);
        check(DataType.U_INT_16,  0x1L << 63,     32768L);
        check(DataType.U_INT_16, Long.MAX_VALUE, 32767L);
    }

    @Test
    public void testUint17() {
        check(DataType.U_INT_17,  0L,                 0L);
        check(DataType.U_INT_17,  1L,                 0L);
        check(DataType.U_INT_17, -1L,            131071L);
        check(DataType.U_INT_17,  0x1L << 63,      65536L);
        check(DataType.U_INT_17, Long.MAX_VALUE,  65535L);
    }

    @Test
    public void testUint18() {
        check(DataType.U_INT_18,  0L,                 0L);
        check(DataType.U_INT_18,  1L,                 0L);
        check(DataType.U_INT_18, -1L,            262143L);
        check(DataType.U_INT_18,  0x1L << 63,     131072L);
        check(DataType.U_INT_18, Long.MAX_VALUE, 131071L);
    }

    @Test
    public void testUint20() {
        check(DataType.U_INT_20,  0L,                  0L);
        check(DataType.U_INT_20,  1L,                  0L);
        check(DataType.U_INT_20, -1L,            1048575L);
        check(DataType.U_INT_20,  0x1L << 63,      524288L);
        check(DataType.U_INT_20, Long.MAX_VALUE,  524287L);
    }

    @Test
    public void testUint23() {
        check(DataType.U_INT_23,  0L,                  0L);
        check(DataType.U_INT_23,  1L,                  0L);
        check(DataType.U_INT_23, -1L,            8388607L);
        check(DataType.U_INT_23,  0x1L << 63,     4194304L);
        check(DataType.U_INT_23, Long.MAX_VALUE, 4194303L);
    }

    @Test
    public void testUint24() {
        check(DataType.U_INT_24,  0L,                   0L);
        check(DataType.U_INT_24,  1L,                   0L);
        check(DataType.U_INT_24, -1L,            16777215L);
        check(DataType.U_INT_24,  0x1L << 63,      8388608L);
        check(DataType.U_INT_24, Long.MAX_VALUE,  8388607L);
    }

    @Test
    public void testUint25() {
        check(DataType.U_INT_25,  0L,                   0L);
        check(DataType.U_INT_25,  1L,                   0L);
        check(DataType.U_INT_25, -1L,            33554431L);
        check(DataType.U_INT_25,  0x1L << 63,     16777216L);
        check(DataType.U_INT_25, Long.MAX_VALUE, 16777215L);
    }

    @Test
    public void testUint26() {
        check(DataType.U_INT_26,  0L,                   0L);
        check(DataType.U_INT_26,  1L,                   0L);
        check(DataType.U_INT_26, -1L,            67108863L);
        check(DataType.U_INT_26,  0x1L << 63,     33554432L);
        check(DataType.U_INT_26, Long.MAX_VALUE, 33554431L);
    }

    @Test
    public void testUint27() {
        check(DataType.U_INT_27,  0L,                    0L);
        check(DataType.U_INT_27,  1L,                    0L);
        check(DataType.U_INT_27, -1L,            134217727L);
        check(DataType.U_INT_27,  0x1L << 63,      67108864L);
        check(DataType.U_INT_27, Long.MAX_VALUE,  67108863L);
    }

    @Test
    public void testUint30() {
        check(DataType.U_INT_30,  0L,                     0L);
        check(DataType.U_INT_30,  1L,                     0L);
        check(DataType.U_INT_30, -1L,            1073741823L);
        check(DataType.U_INT_30,  0x1L << 63,      536870912L);
        check(DataType.U_INT_30, Long.MAX_VALUE,  536870911L);
    }

    @Test
    public void testUint32() {
        check(DataType.U_INT_32,  0L,                     0L);
        check(DataType.U_INT_32,  1L,                     0L);
        check(DataType.U_INT_32, -1L,            4294967295L);
        check(DataType.U_INT_32,  0x1L << 63,     2147483648L);
        check(DataType.U_INT_32, Long.MAX_VALUE, 2147483647L);
    }

    @Test
    public void testUint35() {
        check(DataType.U_INT_35,  0L,                      0L);
        check(DataType.U_INT_35,  1L,                      0L);
        check(DataType.U_INT_35, -1L,            34359738367L);
        check(DataType.U_INT_35,  0x1L << 63,     17179869184L);
        check(DataType.U_INT_35, Long.MAX_VALUE, 17179869183L);
    }

    @Test
    public void testUint36() {
        check(DataType.U_INT_36,  0L,                      0L);
        check(DataType.U_INT_36,  1L,                      0L);
        check(DataType.U_INT_36, -1L,            68719476735L);
        check(DataType.U_INT_36,  0x1L << 63,     34359738368L);
        check(DataType.U_INT_36, Long.MAX_VALUE, 34359738367L);
    }

    @Test
    public void testIntS5() {
        check(DataType.INT_S_5,  0L,              0L);
        check(DataType.INT_S_5,  1L,              0L);
        check(DataType.INT_S_5, -1L,            -15L);
        check(DataType.INT_S_5,  0x1L << 63,       0L); // negative 0, not really used in IGS SSR
        check(DataType.INT_S_5, Long.MAX_VALUE,  15L);
    }

    @Test
    public void testIntS11() {
        check(DataType.INT_S_11,  0L,                0L);
        check(DataType.INT_S_11,  1L,                0L);
        check(DataType.INT_S_11, -1L,            -1023L);
        check(DataType.INT_S_11,  0x1L << 63,         0L); // negative 0, not really used in IGS SSR
        check(DataType.INT_S_11, Long.MAX_VALUE,  1023L);
    }

    @Test
    public void testIntS22() {
        check(DataType.INT_S_22,  0L,                   0L);
        check(DataType.INT_S_22,  1L,                   0L);
        check(DataType.INT_S_22, -1L,            -2097151L);
        check(DataType.INT_S_22,  0x1L << 63,             0L); // negative 0, not really used in IGS SSR
        check(DataType.INT_S_22, Long.MAX_VALUE,  2097151L);
    }

    @Test
    public void testIntS24() {
        check(DataType.INT_S_24,  0L,                   0L);
        check(DataType.INT_S_24,  1L,                   0L);
        check(DataType.INT_S_24, -1L,            -8388607L);
        check(DataType.INT_S_24,  0x1L << 63,            0L); // negative 0, not really used in IGS SSR
        check(DataType.INT_S_24, Long.MAX_VALUE,  8388607L);
    }

    @Test
    public void testIntS27() {
        check(DataType.INT_S_27,  0L,                    0L);
        check(DataType.INT_S_27,  1L,                    0L);
        check(DataType.INT_S_27, -1L,            -67108863L);
        check(DataType.INT_S_27,  0x1L << 63,             0L); // negative 0, not really used in IGS SSR
        check(DataType.INT_S_27, Long.MAX_VALUE,  67108863L);
    }

    @Test
    public void testIntS32() {
        check(DataType.INT_S_32,  0L,                      0L);
        check(DataType.INT_S_32,  1L,                      0L);
        check(DataType.INT_S_32, -1L,            -2147483647L);
        check(DataType.INT_S_32,  0x1L << 63,               0L); // negative 0, not really used in IGS SSR
        check(DataType.INT_S_32, Long.MAX_VALUE,  2147483647L);
    }

    @Test
    public void testNumber() {
        Assertions.assertEquals(69, DataType.values().length);
    }

    private void check(DataType dataType, long rawMessage, Long expected) {
        final EncodedMessage rm = (n) -> rawMessage >>> (64 - n);
        final Long result = dataType.decode(rm);
        Assertions.assertEquals(expected, result);
    }
}
