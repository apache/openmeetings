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
package org.apache.openmeetings.web.pages.calendar;

import static java.util.UUID.randomUUID;
import static java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME;
import static java.time.ZoneOffset.UTC;
import static org.apache.openmeetings.web.common.BasePanel.EVT_CLICK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.time.Month;
import java.util.Date;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.web.AbstractWicketTesterTest;
import org.apache.openmeetings.web.pages.MainPage;
import org.apache.openmeetings.web.user.calendar.CalendarPanel;
import org.apache.openmeetings.web.util.UserMultiChoice;
import org.apache.openmeetings.util.OmException;
import org.apache.wicket.Component;
import org.apache.wicket.behavior.AbstractAjaxBehavior;
import org.apache.wicket.feedback.FeedbackMessage;
import org.apache.wicket.util.string.StringValue;
import org.apache.wicket.util.tester.FormTester;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.Test;
import org.wicketstuff.jquery.ui.calendar7.CalendarView;
import org.wicketstuff.select2.Settings;

import de.agilecoders.wicket.core.markup.html.bootstrap.navbar.Navbar;
import jakarta.inject.Inject;

class TestCalendar extends AbstractWicketTesterTest {
	private static final String PATH_APPOINTMENT_DLG = PATH_CHILD + ":calendarAppointment";
	private static final String PATH_APPOINTMENT_DLG_FRM = PATH_APPOINTMENT_DLG + ":appForm";

	@Inject
	private RoomDao roomDao;

	static void openCalendar(WicketTester tester, MainPage p, Consumer<CalendarPanel> continuation) {
		Navbar menu = (Navbar)p.get(PATH_MENU);
		assertNotNull(menu);
		Component btn = menu.get("container:collapse:navLeftListEnclosure:navLeftList:0:component:dropdown-menu:buttons:1:button");
		tester.executeBehavior(btn.getBehaviors(AbstractAjaxBehavior.class).get(0));

		tester.assertComponent(PATH_CHILD, CalendarPanel.class);
		CalendarPanel cal = (CalendarPanel)p.get(PATH_CHILD);
		tester.executeAllTimerBehaviors(cal);

		continuation.accept(cal);
	}

	static AbstractAjaxBehavior getCalendarBehavior(CalendarPanel cal, String simpleName) {
		return cal.get("form:calendar").getBehaviors(AbstractAjaxBehavior.class).stream()
				.filter(b -> simpleName.equals(b.getClass().getSimpleName()))
				.findFirst()
				.orElseThrow(() -> new AssertionError("Calendar behavior not found: " + simpleName));
	}

	static void clickEvent(WicketTester tester, CalendarPanel cal, Appointment a) {
		tester.getRequest().setParameter("eventId", String.valueOf(a.getId()));
		tester.getRequest().setParameter("viewName", CalendarView.dayGridMonth.name());
		tester.executeBehavior(getCalendarBehavior(cal, "OnEventClickAjaxBehavior"));
	}

	private void doTest(String login, BiConsumer<MainPage, User> continuation) throws OmException {
		testArea(login, p -> {
			openCalendar(tester, p, cal -> {
				User u = userDao.getByLogin(login, User.Type.USER, null);
				//test create month
				tester.getRequest().setParameter("allDay", String.valueOf(false));
				final String date = LocalDateTime.of(2017, Month.NOVEMBER, 13, 13, 13).atOffset(UTC).format(ISO_OFFSET_DATE_TIME);
				tester.getRequest().setParameter("startDate", date);
				tester.getRequest().setParameter("endDate", date);
				tester.getRequest().setParameter("viewName", CalendarView.dayGridMonth.name());
				tester.executeBehavior(cal.get("form:calendar").getBehaviors(AbstractAjaxBehavior.class).get(1)); //OnSelectAjaxBehavior

				continuation.accept(p, u);
			});
		});
	}

	private Appointment createAppointment(User u, String title) {
		FormTester appTester = tester.newFormTester(PATH_APPOINTMENT_DLG_FRM);
		appTester.setValue("title", title);
		tester.executeBehavior(getButtonBehavior(PATH_APPOINTMENT_DLG, 0));

		List<Appointment> appts = appointmentDao.searchByTitle(u.getId(), title);
		assertEquals(1, appts.size(), "Appointment should be created");
		return appts.getFirst();
	}

	@Test
	void testEventCreate() throws OmException {
		doTest(REGULAR_USERNAME, (p, u) -> {
			assertFalse(p.get(PATH_APPOINTMENT_DLG_FRM + ":inviteeType:groupContainer").isVisible(), "groupContainer shouldn't be visible");
			assertNotNull(createAppointment(u, "title" + randomUUID()));
		});
	}

	@Test
	void testCreateWithGuests() throws OmException {
		doTest(REGULAR_USERNAME, (p, u) -> {
			String title = "title" + randomUUID();
			UserMultiChoice attendees = (UserMultiChoice)p.get(PATH_APPOINTMENT_DLG_FRM + ":inviteeType:attendees");
			String gEmail = "max@local";
			String guest = "\"Max Local\" <" + gEmail + ">";
			tester.getRequest().setParameter(Settings.DEFAULT_QUERY_PARAM, guest);
			tester.executeListener(attendees);
			FormTester appTester = tester.newFormTester(PATH_APPOINTMENT_DLG_FRM);
			appTester.setValue("title", title);
			tester.getRequest()
				.getPostParameters()
				.setParameterValues(attendees.getInputName(), List.of(StringValue.valueOf(u.getId() + "_" + gEmail)));
			tester.executeBehavior(getButtonBehavior(PATH_APPOINTMENT_DLG, 0));

			List<Appointment> appts = appointmentDao.searchByTitle(u.getId(), title);
			assertEquals(1, appts.size(), "Appointment should be created");
			assertNotNull(appts.getFirst());
			assertEquals(1, appts.getFirst().getMeetingMembers().size());
		});
	}

	@Test
	void testCreateWithRoom() throws OmException {
		List<Room> adminRooms = roomDao.getMyRooms(Long.valueOf(1L), null, null);
		doTest(REGULAR_USERNAME, (p, u) -> {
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
	}

	@Test
	void testEventUpdate() throws OmException {
		doTest(REGULAR_USERNAME, (p, u) -> {
			Appointment a = createAppointment(u, "title" + randomUUID());
			clickEvent(tester, (CalendarPanel)p.get(PATH_CHILD), a);

			final String newTitle = "updated" + randomUUID();
			FormTester appTester = tester.newFormTester(PATH_APPOINTMENT_DLG_FRM);
			appTester.setValue("title", newTitle);
			tester.executeBehavior(getButtonBehavior(PATH_APPOINTMENT_DLG, 0));

			assertEquals(newTitle, appointmentDao.get(a.getId()).getTitle(), "Appointment title should be updated");
		});
	}

	@Test
	void testEventDelete() throws OmException {
		doTest(REGULAR_USERNAME, (p, u) -> {
			Appointment a = createAppointment(u, "title" + randomUUID());
			clickEvent(tester, (CalendarPanel)p.get(PATH_CHILD), a);

			Component delBtn = p.get(PATH_APPOINTMENT_DLG + String.format(PATH_BTN_TMPL, 2));
			assertTrue(delBtn.isVisible(), "Delete button MUST be displayed");
			tester.executeAjaxEvent(delBtn, EVT_CLICK);

			assertNull(appointmentDao.get(a.getId()), "Appointment should be deleted");
		});
	}

	@Test
	void testEventDrop() throws OmException {
		doTest(REGULAR_USERNAME, (p, u) -> {
			CalendarPanel cal = (CalendarPanel)p.get(PATH_CHILD);
			Appointment a = createAppointment(u, "title" + randomUUID());
			Date start = a.getStart(), end = a.getEnd();

			tester.getRequest().setParameter("eventId", String.valueOf(a.getId()));
			tester.getRequest().setParameter("delta", "{\"years\":0,\"months\":0,\"days\":0,\"milliseconds\":86400000}");
			tester.getRequest().setParameter("allDay", "false");
			tester.executeBehavior(getCalendarBehavior(cal, "OnEventDropAjaxBehavior"));

			Appointment after = appointmentDao.get(a.getId());
			assertEquals(new Date(start.getTime() + 86_400_000L), after.getStart(), "Start should be shifted");
			assertEquals(new Date(end.getTime() + 86_400_000L), after.getEnd(), "End should be shifted");
		});
	}

	@Test
	void testEventResize() throws OmException {
		doTest(REGULAR_USERNAME, (p, u) -> {
			CalendarPanel cal = (CalendarPanel)p.get(PATH_CHILD);
			Appointment a = createAppointment(u, "title" + randomUUID());
			Date start = a.getStart(), end = a.getEnd();

			tester.getRequest().setParameter("eventId", String.valueOf(a.getId()));
			tester.getRequest().setParameter("delta", "{\"years\":0,\"months\":0,\"days\":0,\"milliseconds\":3600000}");
			tester.executeBehavior(getCalendarBehavior(cal, "OnEventResizeAjaxBehavior"));

			Appointment after = appointmentDao.get(a.getId());
			assertEquals(start, after.getStart(), "Start should not be changed");
			assertEquals(new Date(end.getTime() + 3_600_000L), after.getEnd(), "End should be extended");
		});
	}
}
