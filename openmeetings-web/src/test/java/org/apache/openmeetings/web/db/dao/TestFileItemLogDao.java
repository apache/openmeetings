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
package org.apache.openmeetings.web.db.dao;

import static org.apache.openmeetings.util.process.ProcessHelper.MAX_LOG_SIZE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.apache.openmeetings.web.AbstractOmServerTest;
import org.apache.openmeetings.db.dao.file.FileItemDao;
import org.apache.openmeetings.db.dao.file.FileItemLogDao;
import org.apache.openmeetings.db.entity.file.BaseFileItem;
import org.apache.openmeetings.db.entity.file.FileItem;
import org.apache.openmeetings.db.entity.file.FileItemLog;
import org.apache.openmeetings.util.process.ProcessResult;
import org.junit.jupiter.api.Test;

import jakarta.inject.Inject;

class TestFileItemLogDao extends AbstractOmServerTest {
	@Inject
	private FileItemDao fileDao;
	@Inject
	private FileItemLogDao logDao;

	private FileItem newFile() {
		FileItem f = new FileItem();
		f.setName("tflog-file-" + RND.nextInt());
		f.setType(BaseFileItem.Type.IMAGE);
		return fileDao.update(f);
	}

	@Test
	void addAndGetTest() {
		FileItem f = newFile();
		FileItemLog ok = logDao.add("converter", f, new ProcessResult().setProcess("converter").setExitCode(0));
		assertNotNull(ok.getId());
		assertTrue(ok.isOk());
		assertFalse(ok.isWarn());
		assertEquals(0, ok.getExitCode().intValue());

		FileItemLog error = logDao.add("thumbnail", f, new ProcessResult("conversion failed").setExitCode(-1));
		assertTrue(error.isWarn());
		assertFalse(error.isOk());
		assertEquals(1, logDao.countErrors(f));

		// optional failures are not counted as errors
		FileItemLog optional = logDao.add("extra", f, new ProcessResult().setExitCode(1).setOptional(true));
		assertTrue(optional.isOptional());
		assertTrue(optional.isWarn());
		assertTrue(optional.isOk());
		assertEquals(1, logDao.countErrors(f));

		List<FileItemLog> logs = logDao.get(f);
		assertEquals(3, logs.size());
	}

	@Test
	void deleteTest() {
		FileItem f = newFile();
		logDao.add("a", f, new ProcessResult());
		logDao.add("b", f, new ProcessResult("err").setExitCode(2));
		assertEquals(2, logDao.get(f).size());

		logDao.delete(f);
		assertTrue(logDao.get(f).isEmpty());
	}

	@Test
	void setMessageTruncationTest() {
		FileItemLog l = new FileItemLog();
		assertEquals("", l.setMessage(null).getMessage());
		assertEquals("short", l.setMessage("short").getMessage());
		String big = "x".repeat(MAX_LOG_SIZE + 100);
		assertEquals(MAX_LOG_SIZE, l.setMessage(big).getMessage().length());
	}
}
