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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;
import java.util.List;

import org.apache.openmeetings.db.dao.basic.ChatDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.entity.basic.ChatMessage;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.junit.jupiter.api.Test;

import jakarta.inject.Inject;
import jakarta.persistence.NoResultException;

class TestChatDao extends AbstractOmServerTest {
	private static final long HOUR = 3600_000L;

	@Inject
	private ChatDao chatDao;
	@Inject
	private RoomDao roomDao;

	private Room newRoom() {
		Room r = new Room();
		r.setName("TCHT-ROOM-" + RND.nextInt());
		r.setType(Room.Type.PRESENTATION);
		return roomDao.update(r, null);
	}

	private ChatMessage newMessage(User from, Room room, User to, String message, boolean moderation) {
		ChatMessage m = new ChatMessage();
		m.setFromUser(from);
		if (room != null) {
			m.setToRoom(room);
		}
		if (to != null) {
			m.setToUser(to);
		}
		m.setMessage(message);
		m.setNeedModeration(moderation);
		m.setFromName(from.getLogin());
		m.setStatus(ChatMessage.Status.OPEN);
		return chatDao.update(m);
	}

	@Test
	void globalTest() {
		User u = createUser();
		ChatMessage g = newMessage(u, null, null, "global-" + RND.nextInt(), false);
		final long msgId = g.getId();

		ChatMessage found = chatDao.get(msgId);
		assertEquals(msgId, found.getId());
		assertEquals(g.getMessage(), found.getMessage());
		assertNotNull(found.getSent());

		assertTrue(chatDao.getGlobal(0, 100).stream().anyMatch(m -> m.getId().equals(msgId)));
		// export list
		assertTrue(chatDao.get(0, 100).stream().anyMatch(m -> m.getId().equals(msgId)));
	}

	@Test
	void roomTest() {
		User u = createUser();
		Room r = newRoom();
		ChatMessage visible = newMessage(u, r, null, "visible", false);
		ChatMessage moderated = newMessage(u, r, null, "moderated", true);
		final long roomId = r.getId();
		final long visibleId = visible.getId();
		final long moderatedId = moderated.getId();

		List<ChatMessage> all = chatDao.getRoom(roomId, 0, 100, true);
		assertTrue(all.stream().anyMatch(m -> m.getId().equals(visibleId)));
		assertTrue(all.stream().anyMatch(m -> m.getId().equals(moderatedId)));

		List<ChatMessage> noModerated = chatDao.getRoom(roomId, 0, 100, false);
		assertTrue(noModerated.stream().anyMatch(m -> m.getId().equals(visibleId)));
		assertTrue(noModerated.stream().noneMatch(m -> m.getId().equals(moderatedId)));
	}

	@Test
	void userTest() {
		User u1 = createUser();
		User u2 = createUser();
		ChatMessage pm = newMessage(u1, null, u2, "personal", false);
		final long msgId = pm.getId();

		// bidirectional lookup
		assertTrue(chatDao.getUser(u1.getId(), u2.getId(), 0, 100).stream().anyMatch(m -> m.getId().equals(msgId)));
		assertTrue(chatDao.getUser(u2.getId(), u1.getId(), 0, 100).stream().anyMatch(m -> m.getId().equals(msgId)));

		// recent messages of the receiver, before and after closing
		Date since = new Date(System.currentTimeMillis() - HOUR);
		assertTrue(chatDao.getUserRecent(u2.getId(), since, 0, 100).stream().anyMatch(m -> m.getId().equals(msgId)));
		// closing covers the whole thread, both directions
		chatDao.closeMessages(u2.getId());
		assertTrue(chatDao.getUserRecent(u2.getId(), since, 0, 100).stream().noneMatch(m -> m.getId().equals(msgId)));
		assertTrue(chatDao.getUserRecent(u1.getId(), since, 0, 100).stream().noneMatch(m -> m.getId().equals(msgId)));
	}

	@Test
	void updateSentTest() {
		User u = createUser();
		ChatMessage m = newMessage(u, null, null, "sent-update", false);
		Date sent = new Date(System.currentTimeMillis() - 10_000);
		ChatMessage updated = chatDao.update(m, sent);
		assertEquals(sent, updated.getSent());
		assertEquals(m.getId(), chatDao.get(m.getId()).getId());
	}

	@Test
	void deleteTest() {
		User u = createUser();
		Room r = newRoom();
		ChatMessage m = newMessage(u, r, null, "to-delete", false);
		chatDao.delete(m, u.getId());
		Long msgId = m.getId();
		assertThrows(NoResultException.class, () -> chatDao.get(msgId));
	}

	@Test
	void bulkDeleteTest() {
		User u1 = createUser();
		User u3 = createUser();
		User u4 = createUser();
		User u5 = createUser();
		Room r = newRoom();

		ChatMessage roomMsg = newMessage(u1, r, null, "room-bulk", false);
		ChatMessage userMsg = newMessage(u3, null, u4, "user-bulk", false);
		ChatMessage globalMsg = newMessage(u5, null, null, "global-bulk", false);

		chatDao.deleteRoom(r.getId());
		Long roomMsgId = roomMsg.getId();
		assertThrows(NoResultException.class, () -> chatDao.get(roomMsgId));

		chatDao.deleteUser(u3.getId(), u4.getId());
		Long userMsgId = userMsg.getId();
		assertThrows(NoResultException.class, () -> chatDao.get(userMsgId));

		chatDao.deleteGlobal();
		Long globalMsgId = globalMsg.getId();
		assertThrows(NoResultException.class, () -> chatDao.get(globalMsgId));
	}
}
