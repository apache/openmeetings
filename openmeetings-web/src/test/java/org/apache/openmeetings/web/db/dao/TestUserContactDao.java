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

import org.apache.openmeetings.web.AbstractOmServerTest;
import org.apache.openmeetings.db.dao.user.UserContactDao;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.db.entity.user.UserContact;
import org.junit.jupiter.api.Test;

import jakarta.inject.Inject;

class TestUserContactDao extends AbstractOmServerTest {
	@Inject
	private UserContactDao contactDao;

	@Test
	void addAndGetTest() {
		User u1 = createUser();
		User u2 = createUser();
		User u3 = createUser();

		UserContact accepted = contactDao.add(u2.getId(), u1.getId(), false);
		assertNotNull(accepted);
		assertTrue(contactDao.isContact(u2.getId(), u1.getId()));
		assertFalse(contactDao.isContact(u1.getId(), u2.getId()));

		// pending contact is not a contact yet
		UserContact pending = contactDao.add(u3.getId(), u1.getId(), true);
		assertNotNull(pending);
		assertFalse(contactDao.isContact(u3.getId(), u1.getId()));

		UserContact got = contactDao.get(u2.getId(), u1.getId());
		assertEquals(accepted.getId(), got.getId());
		assertEquals(accepted.getId(), contactDao.get(accepted.getId()).getId());
		assertTrue(contactDao.get().stream().anyMatch(c -> c.getId().equals(accepted.getId())));

		// u1's contacts vs requests coming to u2
		assertEquals(2, contactDao.getContactsByUserAndStatus(u1.getId(), false).size()
				+ contactDao.getContactsByUserAndStatus(u1.getId(), true).size());
		assertEquals(1, contactDao.getContactsByUserAndStatus(u1.getId(), true).size());
		assertEquals(1, contactDao.getContactRequestsByUserAndStatus(u2.getId(), false).size());
		assertEquals(0, contactDao.getContactRequestsByUserAndStatus(u2.getId(), true).size());

		// queries parameterized by contact id
		assertEquals(1, contactDao.count(u2.getId()));
		assertEquals(1, contactDao.get(u2.getId(), 0, 10).size());
	}

	@Test
	void updateStatusTest() {
		User u1 = createUser();
		User u2 = createUser();
		UserContact c = contactDao.add(u2.getId(), u1.getId(), true);

		assertEquals(c.getId(), contactDao.updateContactStatus(c.getId(), false));
		assertTrue(contactDao.isContact(u2.getId(), u1.getId()));
		assertNull(contactDao.updateContactStatus(987654321L, true));
	}

	@Test
	void deleteTest() {
		User u1 = createUser();
		User u2 = createUser();
		User u3 = createUser();
		User u4 = createUser();
		contactDao.add(u2.getId(), u1.getId(), false);
		contactDao.add(u3.getId(), u1.getId(), false);
		UserContact c4 = contactDao.add(u4.getId(), u1.getId(), false);

		contactDao.delete(c4.getId());
		assertNull(contactDao.get(u4.getId(), u1.getId()));
		assertFalse(contactDao.isContact(u4.getId(), u1.getId()));

		assertEquals(2, contactDao.deleteAllUserContacts(u1.getId()).intValue());
		assertTrue(contactDao.getContactsByUserAndStatus(u1.getId(), false).isEmpty());
		assertNull(contactDao.get(u2.getId(), u1.getId()));
	}
}
