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

import java.lang.reflect.Method;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import jakarta.inject.Inject;

import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.util.CalendarHelper;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.apache.openmeetings.web.app.Application;
import org.junit.jupiter.api.Test;

@Deprecated(since = "9.3.0", forRemoval = true)
class TestAppointmentRoomsUpgrade extends AbstractOmServerTest {
	@Inject
	private RoomDao roomDao;

	private Room createRoom(User owner, boolean ispublic) {
		Room r = new Room();
		r.setType(Room.Type.CONFERENCE);
		r.setAppointment(true);
		r.setIspublic(ispublic);
		if (owner != null) {
			r.setOwnerId(owner.getId());
		}
		return roomDao.update(r, null);
	}

	private Appointment createApp(User u, Room r) {
		Date start = new Date();
		return createAppointment(getAppointment(u, r, start, new Date(start.getTime() + CalendarHelper.ONE_HOUR)));
	}

	// the upgrade class is package-private and runs on a virtual thread, so invoke it by name and poll the result
	private static void runBackfill() throws Exception {
		Class<?> cls = Class.forName("org.apache.openmeetings.db.dao.upgrade.AppointmentRoomsUpgrade");
		Object up = Application.get().getBean(cls);
		Method m = cls.getDeclaredMethod("backfillRooms");
		m.setAccessible(true);
		m.invoke(up);
	}

	private Room awaitOwner(Long roomId, Long expectedOwner) throws Exception {
		Instant deadline = Instant.now().plus(Duration.ofSeconds(15));
		Room r = null;
		while (Instant.now().isBefore(deadline)) {
			//r = dbRoom(roomId);
			r = roomDao.get(roomId);
			if (r != null && expectedOwner.equals(r.getOwnerId())) {
				return r;
			}
			try {
				// Virtual-thread friendly: unmounts the virtual thread without blocking an OS carrier thread
				Thread.sleep(100);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException("Interrupted while waiting for batch update", e);
			}
		}
		assertEquals(expectedOwner, r == null ? null : r.getOwnerId(), "Backfill should assign owner " + expectedOwner);
		return r;
	}

	@Test
	void testBackfillUnownedAppointmentRoom() throws Exception {
		User u1 = createUser();
		User u2 = createUser();
		Room legacy = createRoom(null, true); // pre-owner_id legacy room
		createApp(u1, legacy);
		Room owned = createRoom(u2, false);
		createApp(u2, owned);
		Room plain = new Room();
		plain.setType(Room.Type.PRESENTATION);
		plain = roomDao.update(plain, null);

		runBackfill();

		Room r = awaitOwner(legacy.getId(), u1.getId());
		assertFalse(r.getIspublic(), "Backfilled room must be private");
		assertEquals(u2.getId(), roomDao.get(owned.getId()).getOwnerId(), "Owned room must be untouched");
		assertNull(roomDao.get(plain.getId()).getOwnerId(), "Non-appointment room must be untouched");
	}

	@Test
	void testBackfillMixedOwnershipAssignsOldestOwner() throws Exception {
		User u1 = createUser();
		User u2 = createUser();
		Room mixed = createRoom(null, false);
		Appointment a1 = createApp(u1, mixed);
		createApp(u2, mixed);
		assertNotNull(a1.getId(), "First appointment id");

		runBackfill();

		Room r = awaitOwner(mixed.getId(), u1.getId());
		assertEquals(u1.getId(), r.getOwnerId(), "Oldest appointment owner wins");

		// idempotent: a second run keeps the assigned owner
		runBackfill();
		assertEquals(u1.getId(), roomDao.get(mixed.getId()).getOwnerId(), "Second run must keep the owner");
	}
}
