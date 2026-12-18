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

import static org.apache.openmeetings.db.entity.user.PrivateMessage.INBOX_FOLDER_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.apache.openmeetings.web.AbstractOmServerTest;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.dao.user.PrivateMessageDao;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.PrivateMessage;
import org.apache.openmeetings.db.entity.user.User;
import org.junit.jupiter.api.Test;

import jakarta.inject.Inject;

class TestPrivateMessageDao extends AbstractOmServerTest {
	@Inject
	private PrivateMessageDao pmDao;
	@Inject
	private RoomDao roomDao;

	@Test
	void addAndGetTest() {
		User owner = createUser();
		User from = createUser();
		User to = createUser();
		String subject = "tsubj-" + RND.nextInt();

		Long folder = pmDao.addPrivateMessage(subject, "tbody", from, to, owner, false, null);
		assertEquals(INBOX_FOLDER_ID, folder);

		List<PrivateMessage> inbox = pmDao.get(owner.getId(), INBOX_FOLDER_ID, subject, "m.inserted", true, 0, 10);
		assertEquals(1, inbox.size());
		PrivateMessage pm = inbox.get(0);
		assertEquals(from.getId(), pm.getFrom().getId());
		assertEquals(to.getId(), pm.getTo().getId());
		assertEquals(owner.getId(), pm.getOwner().getId());
		assertFalse(pm.getIsRead());
		assertNotNull(pmDao.get(pm.getId()));

		assertEquals(1, pmDao.count(owner.getId(), INBOX_FOLDER_ID, subject).longValue());
		assertEquals(0, pmDao.count(owner.getId(), INBOX_FOLDER_ID, "no-such-subject-zz").longValue());
	}

	@Test
	void readMoveDeleteTest() {
		User owner = createUser();
		User from = createUser();
		String subject = "tsubj-" + RND.nextInt();
		pmDao.addPrivateMessage(subject, "tbody", from, from, owner, true, null);
		PrivateMessage pm = pmDao.get(owner.getId(), INBOX_FOLDER_ID, subject, null, true, 0, 10).get(0);

		// mark read
		assertEquals(1, pmDao.updateReadStatus(List.of(pm.getId()), true));
		assertTrue(pmDao.get(pm.getId()).getIsRead());

		// move to a different folder
		assertEquals(1, pmDao.moveMailsToFolder(List.of(pm.getId()), 5L));
		assertEquals(1, pmDao.count(owner.getId(), 5L, null).longValue());
		assertEquals(0, pmDao.count(owner.getId(), INBOX_FOLDER_ID, subject).longValue());

		// room lookup
		Room r = new Room();
		r.setName("tmsg-room-" + RND.nextInt());
		r.setType(Room.Type.CONFERENCE);
		r = roomDao.update(r, null);
		pm = pmDao.get(pm.getId());
		pm.setRoom(r);
		pmDao.update(pm, null);
		Long pmId = pm.getId();
		assertTrue(pmDao.getByRoom(r.getId()).stream().anyMatch(x -> x.getId().equals(pmId)));

		// delete
		assertEquals(1, pmDao.delete(List.of(pm.getId())));
		assertNull(pmDao.get(pm.getId()));
	}
}
