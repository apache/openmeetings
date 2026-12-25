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

import org.apache.openmeetings.util.OpenmeetingsVariables;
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
		assertEquals(ProcessResult.ZERO, res.getExitCode(), res.buildLogMessage(new StringBuilder()).toString());
		assertFalse(res.getOut().isEmpty());
		assertFalse(res.isWarn());
		assertEquals("list", res.getProcess());
	}

	@Test
	void testExecFailedCommand() {
		ProcessResult res = ProcessHelper.exec("missing", List.of("openmeetings-such-command-does-not-exist"));
		assertEquals(-1, res.getExitCode());
		assertNotNull(res.getException());
		assertTrue(res.isWarn());
	}

	@Test
	void testTrunc() {
		assertEquals("short", ProcessHelper.trunc("short").toString());
		assertEquals(ProcessHelper.MAX_LOG_SIZE, ProcessHelper.trunc("x".repeat(ProcessHelper.MAX_LOG_SIZE)).toString().length());
		CharSequence big = ProcessHelper.trunc("x".repeat(ProcessHelper.MAX_LOG_SIZE + 100));
		assertEquals(ProcessHelper.MAX_LOG_SIZE, big.length());
		assertTrue(big.toString().endsWith("\n...[truncated]"));
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void testExecLargeOutput() {
		ProcessResult res = ProcessHelper.exec("seq", List.of("seq", "1", "300000"));
		assertEquals(ProcessResult.ZERO, res.getExitCode());
		assertEquals(ProcessHelper.MAX_LOG_SIZE, res.getOut().length());
		assertTrue(res.getOut().endsWith("\n...[truncated]"));
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void testExecGrandchildKeepsPipe() {
		// double-fork: the inner sh dies right away, orphaning sleep 12 to init,
		// so it survives the descendants() cleanup and holds the pipes open
		ProcessResult res = ProcessHelper.exec("bg",
				List.of("sh", "-c", "(sleep 12 1>&1 2>&2 &) && sleep 0.1 && echo done"));
		assertEquals(ProcessResult.ZERO, res.getExitCode(), res.buildLogMessage(new StringBuilder()).toString());
		assertFalse(res.isWarn());
		assertTrue(res.getError().contains("Error while reading process [out]"), res.getError());
		assertTrue(res.getError().contains("Error while reading process [err]"), res.getError());
	}

	@Test
	@DisabledOnOs(OS.WINDOWS)
	void testExecTimeout() {
		int ttl = OpenmeetingsVariables.getExtProcessTtl();
		try {
			OpenmeetingsVariables.setExtProcessTtl(0);
			ProcessResult res = ProcessHelper.exec("sleep", List.of("sleep", "5"));
			assertEquals(-1, res.getExitCode());
			assertTrue(res.getError().contains("Process timed out after"));
			assertTrue(res.isWarn());
		} finally {
			OpenmeetingsVariables.setExtProcessTtl(ttl);
		}
	}
}
