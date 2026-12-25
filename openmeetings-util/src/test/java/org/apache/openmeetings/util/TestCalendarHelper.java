/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.openmeetings.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class TestCalendarHelper {
	@Test
	void testFormat() {
		assertEquals("00:00:00.000", CalendarHelper.format(Duration.ZERO));
		assertEquals("00:00:00.500", CalendarHelper.format(Duration.ofMillis(500)));
		assertEquals("00:01:02.003", CalendarHelper.format(Duration.ofMillis(62_003)));
		assertEquals("01:02:03.004", CalendarHelper.format(Duration.ofHours(1).plusMinutes(2).plusSeconds(3).plusMillis(4)));
	}

	@Test
	void testFormatNegativeAndMillis() {
		assertEquals("-00:01:02.003", CalendarHelper.format(Duration.ofMillis(-62_003)));
		assertEquals("-01:02:03.004", CalendarHelper.format(Duration.ofHours(-1).minusMinutes(2).minusSeconds(3).minusMillis(4)));
		assertEquals("-00:01:02.003", CalendarHelper.formatMillis(-62_003));
		assertEquals("01:02:03.004", CalendarHelper.formatMillis(3_723_004));
	}
}

