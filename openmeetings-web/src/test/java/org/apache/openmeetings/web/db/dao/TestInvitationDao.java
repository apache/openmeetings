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

import org.apache.openmeetings.db.dao.room.InvitationDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.dao.user.GroupDao;
import org.apache.openmeetings.db.entity.room.Invitation;
import org.apache.openmeetings.db.entity.room.Invitation.Valid;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.junit.jupiter.api.Test;

import jakarta.inject.Inject;

class TestInvitationDao extends AbstractOmServerTest {
	private static final long HOUR = 3600_000L;

	@Inject
	private InvitationDao invitationDao;
	@Inject
	private RoomDao roomDao;
	@Inject
	private GroupDao groupDao;

	private Room newRoom() {
		Room r = new Room();
		r.setName("TINV-ROOM-" + RND.nextInt());
		r.setType(Room.Type.PRESENTATION);
		return roomDao.update(r, null);
	}

	private Invitation createInvitation(User inviter, Room r, User invitee, Valid valid, Date from, Date to) {
		Invitation i = Invitation.Builder.of(null, inviter, r, null)
				.withValid(valid, from, to)
				.withInvitee(invitee, null)
				.get();
		return invitationDao.update(i);
	}

	@Test
	void updateAndGetTest() {
		User inviter = createUser();
		User invitee = createUser();
		invitee.setFirstname("Tinv" + RND.nextInt());
		invitee.setLastname("Invited");
		invitee = userDao.update(invitee, null);
		Room r = newRoom();

		Invitation i = createInvitation(inviter, r, invitee, Valid.ENDLESS, null, null);
		assertNotNull(i.getId());
		assertFalse(i.isUsed());
		assertFalse(i.isDeleted());
		assertNotNull(i.getHash());

		Invitation found = invitationDao.get(i.getId());
		assertNotNull(found);
		assertEquals(i.getHash(), found.getHash());
		assertEquals(invitee.getId(), found.getInvitee().getId());
		assertTrue(found.isOwner(inviter.getId()));
		assertFalse(found.isOwner(invitee.getId()));

		// search by invitee first name
		assertTrue(invitationDao.count() >= 1);
		long count = invitationDao.count(invitee.getFirstname());
		assertTrue(count >= 1);
		final long invId = i.getId();
		assertTrue(invitationDao.get(invitee.getFirstname(), 0, 100, null).stream()
				.anyMatch(x -> x.getId().equals(invId)));
	}

	@Test
	void userGroupListsTest() {
		User inviter = createUser();
		User unrelated = createUser();
		Room r = newRoom();
		Invitation i = createInvitation(inviter, r, createUser(), Valid.ENDLESS, null, null);
		final long invId = i.getId();
		final long inviterId = inviter.getId();

		assertTrue(invitationDao.getUser((String)null, 0L, 100L, inviterId, null).stream()
				.anyMatch(x -> x.getId().equals(invId)));
		assertTrue(invitationDao.countUser(null, inviterId) >= 1);
		assertEquals(0, invitationDao.countUser(null, unrelated.getId()));

		// group: moderator of a group sees invitations created by group members
		User moderator = createUser();
		Group g = new Group();
		g.setName("TINV-GRP-" + RND.nextInt());
		g = groupDao.update(g, null);
		moderator.addGroup(g);
		moderator.getGroupUsers().get(0).setModerator(true);
		inviter.addGroup(g);
		userDao.update(moderator, null);
		userDao.update(inviter, null);

		assertTrue(invitationDao.getGroup((String)null, 0L, 100L, moderator.getId(), null).stream()
				.anyMatch(x -> x.getId().equals(invId)));
		assertTrue(invitationDao.countGroup(null, moderator.getId()) >= 1);
		assertEquals(0, invitationDao.countGroup(null, unrelated.getId()));
	}

	@Test
	void passwordAndHidePassTest() {
		User u = createUser();
		Room r = newRoom();
		Invitation i = Invitation.Builder.of(null, u, r, null)
				.withPassword(true, "secret-1")
				.withValid(Valid.ONE_TIME, null, null)
				.withInvitee(createUser(), null)
				.get();
		i = invitationDao.update(i);
		assertTrue(i.isPasswordProtected());

		assertTrue(invitationDao.getByHash(i.getHash(), false).isAllowEntry());
		assertNotNull(invitationDao.getByHash(i.getHash(), false).getPassword());
		assertNull(invitationDao.getByHash(i.getHash(), true).getPassword());
		assertNull(invitationDao.getByHash("no-such-hash", false));
	}

	@Test
	void markUsedTest() {
		User u = createUser();
		Room r = newRoom();
		Invitation oneTime = createInvitation(u, r, createUser(), Valid.ONE_TIME, null, null);
		assertTrue(invitationDao.getByHash(oneTime.getHash(), false).isAllowEntry());
		invitationDao.markUsed(oneTime);
		assertTrue(invitationDao.get(oneTime.getId()).isUsed());
		assertFalse(invitationDao.getByHash(oneTime.getHash(), false).isAllowEntry());

		// markUsed is a no-op for non ONE_TIME
		long now = System.currentTimeMillis();
		Invitation period = createInvitation(u, r, createUser(), Valid.PERIOD,
				new Date(now - 2 * HOUR), new Date(now + 2 * HOUR));
		invitationDao.markUsed(period);
		assertFalse(invitationDao.get(period.getId()).isUsed());
	}

	@Test
	void periodAllowEntryTest() {
		User u = createUser();
		Room r = newRoom();
		long now = System.currentTimeMillis();

		Invitation active = createInvitation(u, r, createUser(), Valid.PERIOD,
				new Date(now - 2 * HOUR), new Date(now + 2 * HOUR));
		assertTrue(invitationDao.getByHash(active.getHash(), false).isAllowEntry());

		Invitation expired = createInvitation(u, r, createUser(), Valid.PERIOD,
				new Date(now - 4 * HOUR), new Date(now - 3 * HOUR));
		assertFalse(invitationDao.getByHash(expired.getHash(), false).isAllowEntry());
	}

	@Test
	void deleteTest() {
		User u = createUser();
		Room r = newRoom();
		Invitation i = createInvitation(u, r, createUser(), Valid.ENDLESS, null, null);
		invitationDao.delete(i, u.getId());
		assertNull(invitationDao.get(i.getId()));
	}
}
