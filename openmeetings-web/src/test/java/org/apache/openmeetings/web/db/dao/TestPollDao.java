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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;

import org.apache.openmeetings.db.dao.room.PollDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.room.RoomPoll;
import org.apache.openmeetings.db.entity.room.RoomPollAnswer;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.junit.jupiter.api.Test;

import jakarta.inject.Inject;

class TestPollDao extends AbstractOmServerTest {
	@Inject
	private PollDao pollDao;
	@Inject
	private RoomDao roomDao;

	private Room newRoom() {
		Room r = new Room();
		r.setName("TPOL-ROOM-" + RND.nextInt());
		r.setType(Room.Type.PRESENTATION);
		return roomDao.update(r, null);
	}

	private RoomPoll createPoll(Room r, User creator) {
		RoomPoll p = new RoomPoll();
		p.setName("TPOL-" + RND.nextInt());
		p.setQuestion("question " + RND.nextInt());
		p.setType(RoomPoll.Type.YES_NO);
		p.setRoom(r);
		p.setCreator(creator);
		return pollDao.update(p);
	}

	@Test
	void updateAndGetTest() {
		User u = createUser();
		Room r = newRoom();

		assertFalse(pollDao.hasPoll(r.getId()));
		RoomPoll p = createPoll(r, u);
		assertNotNull(p.getId());
		assertNotNull(p.getCreated());

		assertTrue(pollDao.hasPoll(r.getId()));
		assertEquals(p.getId(), pollDao.getByRoom(r.getId()).getId());
		assertEquals(p.getId(), pollDao.get(p.getId()).getId());
		// backup list
		final long pollId = p.getId();
		assertTrue(pollDao.get().stream().anyMatch(x -> x.getId().equals(pollId)));
	}

	@Test
	void notVotedTest() {
		User voter = createUser();
		User other = createUser();
		Room r = newRoom();
		RoomPoll p = createPoll(r, voter);

		assertTrue(pollDao.notVoted(r.getId(), voter.getId()));
		assertTrue(pollDao.notVoted(r.getId(), other.getId()));

		RoomPollAnswer a = new RoomPollAnswer();
		a.setVotedUser(voter);
		a.setAnswer(Boolean.TRUE);
		a.setVoteDate(new Date());
		a.setRoomPoll(p);
		p.getAnswers().add(a);
		pollDao.update(p);

		assertFalse(pollDao.notVoted(r.getId(), voter.getId()));
		assertTrue(pollDao.notVoted(r.getId(), other.getId()));
	}

	@Test
	void closeTest() {
		User u = createUser();
		Room r = newRoom();
		RoomPoll p = createPoll(r, u);
		final long roomId = r.getId();
		final long pollId = p.getId();

		assertTrue(pollDao.close(r.getId()));
		assertFalse(pollDao.hasPoll(roomId));
		assertNull(pollDao.getByRoom(roomId));
		assertEquals(1, pollDao.getArchived(roomId).size());
		// an empty room has nothing to close
		Room empty = newRoom();
		assertFalse(pollDao.close(empty.getId()));

		// a second poll of the same room can be deleted
		RoomPoll p2 = createPoll(r, u);
		assertTrue(pollDao.getArchived(roomId).stream().noneMatch(x -> x.getId().equals(pollId) && !x.isArchived()));
		assertTrue(pollDao.delete(p2));
		assertNull(pollDao.get(p2.getId()));
	}
}
