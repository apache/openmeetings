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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TestProcessResultList {
	@Test
	void testAdd() {
		ProcessResultList list = new ProcessResultList();
		assertNull(list.getLast());
		assertFalse(list.hasError());

		ProcessResult ok = new ProcessResult().setProcess("ok").setExitCode(ProcessResult.ZERO);
		list.add(ok);
		assertEquals(1, list.size());
		assertSame(ok, list.getLast());
		assertFalse(list.hasError());

		list.add(new ProcessResult("fail", "boom", null));
		assertEquals(2, list.size());
		assertTrue(list.hasError());
	}

	@Test
	void testOptionalIsNotError() {
		ProcessResultList list = new ProcessResultList();
		list.add(new ProcessResult().setProcess("opt").setExitCode(1).setOptional(true));
		assertFalse(list.hasError());
	}

	@Test
	void testCharSequenceSetters() {
		ProcessResult res = new ProcessResult()
			.setOut(new StringBuilder("out"))
			.setError(new StringBuilder("err"));
		assertEquals("out", res.getOut());
		assertEquals("err", res.getError());
	}

	@Test
	void testLogMessage() {
		ProcessResultList list = new ProcessResultList();
		list.add(new ProcessResult()
			.setProcess("test")
			.setCommand("ls -l")
			.setExitCode(ProcessResult.ZERO)
			.setOut("file.txt")
			.setError(""));
		String log = list.getLogMessage();
		assertTrue(log.contains("key: test"));
		assertTrue(log.contains("process: test"));
		assertTrue(log.contains("command: ls -l"));
		assertTrue(log.contains("exitValue: 0"));
		assertTrue(log.contains("out: file.txt"));
	}
}

