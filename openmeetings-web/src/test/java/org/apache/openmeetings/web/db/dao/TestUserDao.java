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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.apache.openmeetings.web.AbstractOmServerTest;
import org.apache.openmeetings.db.dao.basic.ChatDao;
import org.apache.openmeetings.db.dao.user.GroupUserDao;
import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.entity.basic.ChatMessage;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.GroupUser;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.util.OmException;
import org.junit.jupiter.api.Test;

import jakarta.inject.Inject;

class TestUserDao extends AbstractOmServerTest {
	@Inject
	private UserDao userDao;
	@Inject
	private GroupUserDao groupUserDao;
	@Inject
	private ChatDao chatDao;

	@Test
	void validLoginTest() {
		assertFalse(userDao.validLogin(null));
		assertFalse(userDao.validLogin(""));
		assertFalse(userDao.validLogin("ab"));
		assertTrue(userDao.validLogin("some-login"));
	}

	@Test
	void checkLoginEmailTest() {
		User u = createUser();
		User other = createUser();
		String freeLogin = "free-login-" + RND.nextInt();
		assertTrue(userDao.checkLogin(freeLogin, User.Type.USER, null, null));
		assertFalse(userDao.checkLogin(u.getLogin(), User.Type.USER, null, other.getId()));
		assertTrue(userDao.checkLogin(u.getLogin(), User.Type.USER, null, u.getId()));

		String freeEmail = "free-email-" + RND.nextInt() + "@x.com";
		assertTrue(userDao.checkEmail(freeEmail, User.Type.USER, null, null));
		assertFalse(userDao.checkEmail(u.getAddress().getEmail(), User.Type.USER, null, other.getId()));
		assertTrue(userDao.checkEmail(u.getAddress().getEmail(), User.Type.USER, null, u.getId()));
	}

	@Test
	void getByLoginAndEmailTest() {
		User u = createUser();
		// login lookup is case-insensitive and trimmed
		assertEquals(u.getId(), userDao.getByLogin("  " + u.getLogin().toUpperCase(Locale.ROOT) + "  ", User.Type.USER, null).getId());
		assertNull(userDao.getByLogin("no-such-login-zz", User.Type.USER, null));
		assertNull(userDao.getByLogin(u.getLogin(), User.Type.USER, 42L));

		assertEquals(u.getId(), userDao.getByEmail(u.getAddress().getEmail()).getId());
		assertNull(userDao.getByEmail("no-such@x.com"));
	}

	@Test
	void getUserByHashTest() {
		User u = createUser();
		u.setResethash("reset-hash-" + RND.nextInt());
		u.setResetDate(new Date(System.currentTimeMillis() - 2 * 3600_000L));
		u = userDao.update(u, null);
		final long userId = u.getId();
		assertEquals(userId, userDao.getUserByHash(u.getResethash()).getId());
		assertNull(userDao.getUserByHash(""));
		assertNull(userDao.getUserByHash("no-such-hash"));
		// reset date in the past, so the user is returned by expired-hash lookup
		assertTrue(userDao.getByExpiredHash(3600_000L).stream().anyMatch(x -> x.getId().equals(userId)));
	}

	@Test
	void getByActivationHashTest() {
		User u = createUser();
		u.setActivatehash("act-" + RND.nextInt());
		userDao.update(u, null);
		assertEquals(u.getId(), userDao.getByActivationHash(u.getActivatehash()).getId());
		assertNull(userDao.getByActivationHash("no-such-act"));
	}

	@Test
	void getExternalUserTest() {
		User u = getUser();
		u.setType(User.Type.EXTERNAL);
		u.setExternalId("ext-user-" + RND.nextInt());
		String extType = "TFD-EXT-USER-" + RND.nextInt();
		u = createUser(u);
		Group g = new Group();
		g.setName(extType);
		g.setExternal(true);
		g = groupDao.update(g, null);
		u.addGroup(g);
		u = userDao.update(u, null);

		assertEquals(u.getId(), userDao.getExternalUser(u.getExternalId(), extType).getId());
		assertNull(userDao.getExternalUser(u.getExternalId(), extType + "-x"));
		assertNull(userDao.getExternalUser("no-such-ext", extType));
	}

	@Test
	void groupUserUpdateUnsupportedTest() {
		GroupUser gu = new GroupUser();
		assertThrows(UnsupportedOperationException.class, () -> groupUserDao.update(gu, null));
	}

	@Test
	void getRightsTest() {
		assertTrue(userDao.getRights(null).isEmpty());
		assertEquals(Set.of(User.Right.ROOM), userDao.getRights(-1L));
		User u = createUser();
		assertEquals(UserDao.getDefaultRights(), userDao.getRights(u.getId()));
		assertFalse(userDao.getRights(1L).isEmpty());
	}

	@Test
	void getContactTest() {
		User owner = createUser();
		String email = "ct-" + RND.nextInt() + "@local";
		User c = userDao.getContact(email, "fn", "ln", owner.getId());
		// a new contact is not persisted yet
		assertNull(c.getId());
		assertEquals(User.Type.CONTACT, c.getType());
		assertEquals(owner.getId() + "_" + email, c.getLogin());
		assertEquals(owner.getId(), c.getOwnerId());
		assertEquals(email, c.getAddress().getEmail());
		// language and tz inherited from owner
		assertEquals(owner.getLanguageId(), c.getLanguageId());
		assertEquals(owner.getTimeZoneId(), c.getTimeZoneId());

		c = userDao.update(c, null);
		assertNotNull(c.getId());
		assertEquals(c.getId(), userDao.getContact(email, "other", "names", owner.getId()).getId());

		// explicit language and timezone
		String email2 = "ct-" + RND.nextInt() + "@local";
		User c2 = userDao.getContact(email2, "f", "l", 1L, "Europe/Berlin", owner.getId());
		assertEquals(1L, c2.getLanguageId());
		assertEquals("Europe/Berlin", c2.getTimeZoneId());

		// owner overload
		User c3 = userDao.getContact("ct-overload-" + RND.nextInt() + "@local", owner);
		assertNull(c3.getId());
		// combined login shorter than minLoginLength falls back to a random one
		User c4 = userDao.getContact("x", "f", "l", 1L);
		assertEquals(User.Type.CONTACT, c4.getType());
		assertNotEquals("1_x", c4.getLogin());
	}

	@Test
	void loginTest() throws Exception {
		assertNotNull(userDao.login(REGULAR_USERNAME, USER_PASS));
		assertNull(userDao.login(REGULAR_USERNAME, "wrong-password"));
		assertNull(userDao.login("no-such-user-zz", USER_PASS));

		// no login right
		User noLogin = getUser();
		noLogin.getRights().remove(User.Right.LOGIN);
		noLogin = createUser(noLogin);
		final String noLoginLogin = noLogin.getLogin();
		final String noLoginPass = createPass();
		assertThrows(OmException.class, () -> userDao.login(noLoginLogin, noLoginPass));

		// no group
		User noGroup = createUser();
		assertThrows(OmException.class, () -> userDao.login(noGroup.getLogin(), createPass()));
	}

	@Test
	void updateAndVerifyPasswordTest() {
		User u = createUser();
		assertTrue(userDao.verifyPassword(u.getId(), createPass()));
		assertFalse(userDao.verifyPassword(u.getId(), "wrong-pass"));

		u = userDao.update(u, "changed-pass-1", u.getId());
		assertTrue(userDao.verifyPassword(u.getId(), "changed-pass-1"));
		assertFalse(userDao.verifyPassword(u.getId(), createPass()));

		u.setResethash("h");
		u = userDao.resetPassword(u, "reset-pass-2");
		assertNull(u.getResethash());
		assertTrue(userDao.verifyPassword(u.getId(), "reset-pass-2"));
	}

	@Test
	void getIdsTest() {
		User u1 = createUser();
		User u2 = createUser();
		assertEquals(2, userDao.get(List.of(u1.getId(), u2.getId())).size());
	}

	@Test
	void selectMaxTest() {
		User u = createUser();
		Long count = userDao.selectMaxFromUsersWithSearch(u.getLogin());
		assertNotNull(count);
		assertTrue(count >= 1);
	}

	@Test
	void purgeTest() {
		User u = createUser();
		ChatMessage cm = new ChatMessage();
		cm.setFromUser(u);
		cm.setFromName("John Purge");
		cm.setMessage("bye");
		cm.setStatus(ChatMessage.Status.OPEN);
		cm = chatDao.update(cm);

		userDao.purge(u, null);

		User purged = userDao.get(u.getId());
		assertNotNull(purged);
		assertTrue(purged.isDeleted());
		assertTrue(purged.getLogin().startsWith("Purged "));
		assertTrue(purged.getFirstname().startsWith("Purged "));
		assertTrue(purged.getLastname().startsWith("Purged "));
		assertTrue(purged.getRights().isEmpty());
		assertNull(purged.getResethash());
		assertNull(purged.getActivatehash());
		assertNull(purged.getAddress().getEmail());
		// chat messages keep the user id, but the name is purged
		assertEquals("Purged User", chatDao.get(cm.getId()).getFromName());
	}
}
