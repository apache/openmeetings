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
package org.apache.openmeetings.web;

import static java.util.UUID.randomUUID;
import static java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME;
import static java.time.ZoneOffset.UTC;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.LocalDateTime;
import java.time.Month;
import java.util.List;
import java.util.function.Consumer;

import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.web.pages.MainPage;
import org.apache.openmeetings.web.user.calendar.CalendarPanel;
import org.apache.openmeetings.util.OmException;
import org.apache.wicket.Component;
import org.apache.wicket.behavior.AbstractAjaxBehavior;
import org.apache.wicket.feedback.FeedbackMessage;
import org.apache.wicket.util.tester.FormTester;
import org.junit.jupiter.api.Test;
import org.wicketstuff.jquery.ui.calendar7.CalendarView;

import de.agilecoders.wicket.core.markup.html.bootstrap.navbar.Navbar;
import jakarta.inject.Inject;

class TestCalendar extends AbstractWicketTesterTest {
	private static final String PATH_APPOINTMENT_DLG = PATH_CHILD + ":calendarAppointment";
	private static final String PATH_APPOINTMENT_DLG_FRM = PATH_APPOINTMENT_DLG + ":appForm";

	@Inject
	private RoomDao roomDao;

	private void doTest(MainPage p, Consumer<User> continuation) {
		Navbar menu = (Navbar)p.get(PATH_MENU);
		assertNotNull(menu);
		Component btn = menu.get("container:collapse:navLeftListEnclosure:navLeftList:0:component:dropdown-menu:buttons:1:button");
		tester.executeBehavior(btn.getBehaviors(AbstractAjaxBehavior.class).get(0));

		tester.assertComponent(PATH_CHILD, CalendarPanel.class);
		CalendarPanel cal = (CalendarPanel)p.get(PATH_CHILD);
		tester.executeAllTimerBehaviors(cal);

		User u = userDao.getByLogin(REGULAR_USERNAME, User.Type.USER, null);
		//test create month
		tester.getRequest().setParameter("allDay", String.valueOf(false));
		final String date = LocalDateTime.of(2017, Month.NOVEMBER, 13, 13, 13).atOffset(UTC).format(ISO_OFFSET_DATE_TIME);
		tester.getRequest().setParameter("startDate", date);
		tester.getRequest().setParameter("endDate", date);
		tester.getRequest().setParameter("viewName", CalendarView.dayGridMonth.name());
		tester.executeBehavior(cal.get("form:calendar").getBehaviors(AbstractAjaxBehavior.class).get(1)); //OnSelectAjaxBehavior

		continuation.accept(u);
	}

	@Test
	void testEventCreate() throws OmException {
		testArea(REGULAR_USERNAME, p -> {
			doTest(p, (u) -> {
				FormTester appTester = tester.newFormTester(PATH_APPOINTMENT_DLG_FRM);
				assertFalse(p.get(PATH_APPOINTMENT_DLG_FRM + ":inviteeType:groupContainer").isVisible(), "groupContainer shouldn't be visible");
				final String title = "title" + randomUUID();
				appTester.setValue("title", title);
				tester.executeBehavior(getButtonBehavior(PATH_APPOINTMENT_DLG, 0));

				List<Appointment> appts = appointmentDao.searchByTitle(u.getId(), title);
				assertEquals(1, appts.size(), "Appointment should be created");
				assertEquals(title, appts.get(0).getTitle(), "Appointment should be created");
			});
		});
	}

	@Test
	void testCreateWithRoom() throws OmException {
		List<Room> adminRooms = roomDao.getMyRooms(Long.valueOf(1L), null, null);
		testArea(REGULAR_USERNAME, p -> {
			doTest(p, (u) -> {
				// enable room chooser
				tester.getRequest().setParameter("createRoom", String.valueOf(true));
				tester.executeAjaxEvent(p.get(PATH_APPOINTMENT_DLG_FRM + ":createRoom"), "click");
				FormTester appTester = tester.newFormTester(PATH_APPOINTMENT_DLG_FRM);
				final String title = "title" + randomUUID();
				appTester.setValue("title", title);
				appTester.setValue("groom", String.valueOf(adminRooms.getFirst().getId()));

				tester.executeBehavior(getButtonBehavior(PATH_APPOINTMENT_DLG, 0));

				assertEquals(1, tester.getMessages(FeedbackMessage.ERROR).size(), "Expected exactly one error");
			});
		});
	}
}
