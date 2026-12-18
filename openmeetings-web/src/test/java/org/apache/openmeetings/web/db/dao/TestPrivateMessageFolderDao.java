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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.inject.Inject;

import org.apache.openmeetings.db.dao.user.PrivateMessageFolderDao;
import org.apache.openmeetings.db.entity.user.PrivateMessageFolder;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.junit.jupiter.api.Test;

class TestPrivateMessageFolderDao extends AbstractOmServerTest {
	@Inject
	private PrivateMessageFolderDao folderDao;

	@Test
	void addAndGetTest() {
		final long userId = createUser().getId();
		Long id = folderDao.addPrivateMessageFolder("tfolder-" + RND.nextInt(), userId);
		assertNotNull(id);
		PrivateMessageFolder f = folderDao.get(id);
		assertNotNull(f);
		assertEquals(userId, f.getUserId().longValue());
		assertTrue(folderDao.getByUser(userId).stream().anyMatch(x -> x.getId().equals(id)));
		assertTrue(folderDao.get(0L, 100L).stream().anyMatch(x -> x.getId().equals(id)));
	}

	@Test
	void updateTest() {
		// persist path
		PrivateMessageFolder f = new PrivateMessageFolder();
		f.setUserId(1L);
		f.setFolderName("tfolder-obj-" + RND.nextInt());
		f = folderDao.update(f, 1L);
		assertNotNull(f.getId());
		// merge path
		f.setFolderName("renamed-" + RND.nextInt());
		assertEquals(f.getFolderName(), folderDao.update(f, 1L).getFolderName());
		assertEquals(f.getId(), folderDao.addPrivateMessageFolderObj(f));
	}

	@Test
	void deleteTest() {
		Long id = folderDao.addPrivateMessageFolder("tfolder-del-" + RND.nextInt(), 1L);
		folderDao.delete(folderDao.get(id), 1L);
		assertNull(folderDao.get(id));
	}

	@Test
	void unsupportedTest() {
		assertThrows(UnsupportedOperationException.class, () -> folderDao.get("s", 0L, 10L, null));
		assertThrows(UnsupportedOperationException.class, folderDao::count);
		assertThrows(UnsupportedOperationException.class, () -> folderDao.count("s"));
	}
}
