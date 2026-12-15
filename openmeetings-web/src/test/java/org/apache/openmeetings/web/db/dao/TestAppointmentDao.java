/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License") +  you may not use this file except in compliance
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

import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.util.CalendarHelper;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.junit.jupiter.api.Test;

import jakarta.inject.Inject;

class TestAppointmentDao extends AbstractOmServerTest {
	@Inject
	protected RoomDao roomDao;

	private Appointment createAppointment(User u, Room r) {
		Date start = new Date();
		return createAppointment(getAppointment(u, r, start, new Date(start.getTime() + CalendarHelper.ONE_HOUR)));
	}

	@Test
	void testAutoRoomFlags() {
		User u = createUser();
		Appointment a = createAppointment(u, null);
		Room r = roomDao.get(a.getRoom().getId());
		assertNotNull(r, "Auto room should exist");
		assertTrue(r.isAppointment(), "Auto room must be an appointment room");
		assertFalse(r.getIspublic(), "Auto room must be private");
		assertEquals(u.getId(), r.getOwnerId(), "Auto room owner");
	}

	@Test
	void testDeleteLastAppointmentDeletesRoom() {
		User u = createUser();
		Appointment a = createAppointment(u, null);
		Long roomId = a.getRoom().getId();

		appointmentDao.delete(a, u.getId());

		assertNull(roomDao.get(roomId), "Room must be deleted together with the last appointment");
	}

	@Test
	void testDeleteForeignAppointmentKeepsOwnerRoom() {
		User u1 = createUser();
		Appointment u1App = createAppointment(u1, null);
		Room r = u1App.getRoom();

		User u2 = createUser();
		Appointment u2App = createAppointment(u2, r);

		appointmentDao.delete(u2App, u2.getId());
		assertFalse(roomDao.get(r.getId()).isDeleted(), "Owner room must survive the foreign appointment deletion");

		appointmentDao.delete(u1App, u1.getId());
		assertNull(roomDao.get(r.getId()), "Room must be deleted together with the last appointment");
	}
}
