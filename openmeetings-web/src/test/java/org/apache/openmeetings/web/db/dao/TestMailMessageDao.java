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

import java.util.Calendar;

import jakarta.inject.Inject;
import jakarta.persistence.NoResultException;

import org.apache.openmeetings.db.dao.basic.MailMessageDao;
import org.apache.openmeetings.db.entity.basic.MailMessage;
import org.apache.openmeetings.db.entity.basic.MailMessage.Status;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.junit.jupiter.api.Test;

class TestMailMessageDao extends AbstractOmServerTest {
	@Inject
	private MailMessageDao mailMessageDao;

	private MailMessage create(String prefix) {
		MailMessage m = new MailMessage(prefix + "-rcpt@x.com", prefix + "-reply@x.com", prefix + "-subject", "body-" + RND.nextInt());
		return mailMessageDao.update(m, 1L);
	}

	@Test
	void updateAndGetTest() {
		MailMessage m = create("tmail");
		assertNotNull(m.getId());
		assertEquals("tmail-subject", mailMessageDao.get(m.getId()).getSubject());
		assertTrue(mailMessageDao.get(0L, 100L).stream().anyMatch(x -> x.getId().equals(m.getId())));

		m.setStatus(Status.SENDING);
		mailMessageDao.update(m, 1L);
		assertTrue(mailMessageDao.get(0L, 100L, Status.SENDING).stream().anyMatch(x -> x.getId().equals(m.getId())));
	}

	@Test
	void searchAndCountTest() {
		String subject = "tmail-search-" + RND.nextInt();
		MailMessage m = create(subject);
		assertTrue(mailMessageDao.count() >= 1);
		assertTrue(mailMessageDao.count(subject) >= 1);
		assertTrue(mailMessageDao.get(subject, 0L, 100L, null).stream().anyMatch(x -> x.getId().equals(m.getId())));
		assertTrue(mailMessageDao.get("tmail-no-such-zz", 0L, 100L, null).stream()
				.noneMatch(x -> x.getId().equals(m.getId())));
	}

	@Test
	void resetSendingStatusTest() {
		MailMessage m = create("tmail-reset");
		m.setStatus(Status.SENDING);
		m.setErrorCount(3);
		mailMessageDao.update(m, 1L);
		mailMessageDao.resetSendingStatus(m.getId());
		assertEquals(Status.NONE, mailMessageDao.get(m.getId()).getStatus());
		assertEquals(0, mailMessageDao.get(m.getId()).getErrorCount());

		MailMessage m2 = create("tmail-reset-date");
		m2.setStatus(Status.SENDING);
		mailMessageDao.update(m2, 1L);
		Calendar cal = Calendar.getInstance();
		cal.add(Calendar.DAY_OF_MONTH, 1); // future, so updated < date
		mailMessageDao.resetSendingStatus(cal);
		assertEquals(Status.NONE, mailMessageDao.get(m2.getId()).getStatus());
	}

	@Test
	void deleteTest() {
		MailMessage m = create("tmail-del");
		final long id = m.getId();
		mailMessageDao.delete(m, 1L);
		assertThrows(NoResultException.class, () -> mailMessageDao.get(id));
		// null guards
		mailMessageDao.delete((Long)null);
		mailMessageDao.delete((MailMessage)null, 1L);
	}
}
