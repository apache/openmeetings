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
package org.apache.openmeetings.util.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

class TestProcessHelper {
	private static String listCommand() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "dir" : "ls";
	}

	@Test
	void testExecSuccess() {
		ProcessResult res = ProcessHelper.exec("list", List.of(listCommand()));
		assertEquals(ProcessResult.ZERO, res.getExitCode(), res.buildLogMessage());
		assertFalse(res.getOut().isEmpty());
		assertFalse(res.isWarn());
		assertEquals("list", res.getProcess());
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void testExecReturnsCompleteOutput() {
		final String expected = IntStream.rangeClosed(1, 100_000)
				.mapToObj(i -> i + "\n")
				.collect(Collectors.joining());
		for (int i = 0; i < 10; i++) {
			ProcessResult res = ProcessHelper.exec("seq", List.of("seq", "100000"));
			assertEquals(ProcessResult.ZERO, res.getExitCode(), res.getError());
			assertEquals(expected.length(), res.getOut().length());
			assertEquals(expected, res.getOut());
		}
	}

	@Test
	void testExecFailedCommand() {
		ProcessResult res = ProcessHelper.exec("missing", List.of("openmeetings-such-command-does-not-exist"));
		assertEquals(-1, res.getExitCode());
		assertNotNull(res.getException());
		assertTrue(res.isWarn());
	}
}
