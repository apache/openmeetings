/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.openmeetings.web.service.calendar;

import static java.time.Instant.parse;
import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.apache.openmeetings.db.util.ApplicationHelper.ensureApplication;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TimeZone;

import jakarta.inject.Inject;

import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.calendar.MeetingMember;
import org.apache.openmeetings.db.entity.calendar.OmCalendar;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.service.calendar.caldav.IcalUtils;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.junit.jupiter.api.Test;

import net.fortuna.ical4j.data.CalendarBuilder;
import net.fortuna.ical4j.model.Calendar;
import net.fortuna.ical4j.model.Component;
import net.fortuna.ical4j.model.ParameterList;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.model.component.CalendarComponent;
import net.fortuna.ical4j.model.component.VEvent;
import net.fortuna.ical4j.model.parameter.TzId;
import net.fortuna.ical4j.model.property.DtStart;

class TestIcalUtils extends AbstractOmServerTest {
	private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
	private static final TimeZone BANGKOK = TimeZone.getTimeZone("Asia/Bangkok");
	private static final TimeZone PARIS = TimeZone.getTimeZone("Europe/Paris");
	private final Random rnd = new Random();

	@Inject
	private IcalUtils icalUtils;

	@Test
	void addTimetoDateTest() {
		Date d = Date.from(parse("2026-01-15T10:00:00Z"));
		// Jan 15 has no DST transition in any IANA zone
		assertEquals(Date.from(parse("2026-01-15T11:00:00Z")), icalUtils.addTimetoDate(d, java.util.Calendar.HOUR_OF_DAY, 1), "add 1 hour");
		assertEquals(Date.from(parse("2026-01-14T10:00:00Z")), icalUtils.addTimetoDate(d, java.util.Calendar.DAY_OF_MONTH, -1), "subtract 1 day");
	}

	@Test
	void parseDateStringTest() {
		ensureApplication(rnd.nextLong(40));
		TimeZone bangkok = TimeZone.getTimeZone("Asia/Bangkok");
		assertEquals(Date.from(parse("2026-01-15T03:30:00Z")), icalUtils.parseDate("20260115T103000", bangkok), "local time");
		assertEquals(Date.from(parse("2026-01-15T10:30:00Z")), icalUtils.parseDate("20260115T103000Z", bangkok), "Z suffix means UTC");
		assertEquals(Date.from(parse("2026-01-15T00:00:00Z")), icalUtils.parseDate("20260115", UTC), "date only");
		assertNull(icalUtils.parseDate("not-a-date", UTC), "unparseable");
	}

	@Test
	void parseDatePropertyTest() {
		ensureApplication(rnd.nextLong(40));
		// ParameterList.add is immutable, the parameter must be passed to the constructor
		DtStart dt = new DtStart(new ParameterList(List.of(new TzId("Asia/Bangkok"))), "20260115T103000");
		assertEquals(Date.from(parse("2026-01-15T03:30:00Z")), icalUtils.parseDate(dt, UTC), "TZID parameter");
		assertEquals(Date.from(parse("2026-01-15T10:30:00Z")), icalUtils.parseDate(new DtStart("20260115T103000"), UTC), "given timezone");
		assertNull(icalUtils.parseDate((Property) null, UTC), "null property");
		assertNull(icalUtils.parseDate(new DtStart(""), UTC), "empty value");
	}

	@Test
	void parseTimeZoneTest() throws Exception {
		User u = createUser(getUser("ical-tz"));
		assertEquals(BANGKOK, icalUtils.parseTimeZone(null, u), "no calendar -> owner timezone");
		assertEquals(PARIS, icalUtils.parseTimeZone(icalWithVTimeZone("Europe/Paris"), u), "VTIMEZONE wins");
	}

	@Test
	void parseCalendartoAppointmentTest() throws Exception {
		OmCalendar oc = newOmCalendar();
		Appointment a = icalUtils.parseCalendartoAppointment(
			ical("DTEND:20260115T110000Z", "LOCATION:Room 42", "DESCRIPTION:Some description", "RRULE:FREQ=DAILY")
			, "http://caldav/event/1", "etag-1", oc);

		assertNull(a.getId(), "id");
		assertEquals("http://caldav/event/1", a.getHref(), "href");
		assertSame(oc, a.getCalendar(), "calendar");
		assertSame(oc.getOwner(), a.getOwner(), "owner");
		assertEquals(Appointment.Reminder.NONE, a.getReminder(), "reminder");
		assertTrue(a.getRoom().isAppointment(), "default room");
		assertFalse(a.isDeleted(), "deleted");
		assertEquals("etag-1", a.getEtag(), "etag");
		assertEquals("uid-1", a.getIcalId(), "uid");
		assertEquals("WS Event", a.getTitle(), "summary");
		assertEquals("Room 42", a.getLocation(), "location");
		assertEquals("Some description", a.getDescription(), "description");
		assertEquals(Date.from(parse("2026-01-15T10:00:00Z")), a.getStart(), "start");
		assertEquals(Date.from(parse("2026-01-15T11:00:00Z")), a.getEnd(), "end");
		assertEquals(Date.from(parse("2026-01-15T09:00:00Z")), a.getInserted(), "dtstamp");
		assertTrue(a.getIsDaily(), "daily");
		// only the flag matching FREQ is set on a fresh appointment
		assertNull(a.getIsWeekly(), "weekly");
		assertNull(a.getIsMonthly(), "monthly");
		assertNull(a.getIsYearly(), "yearly");
		assertTrue(a.getMeetingMembers().isEmpty(), "no organizer/attendees");
	}

	@Test
	void noDtEndTest() throws Exception {
		Appointment a = icalUtils.parseCalendartoAppointment(ical(), "h", "e", newOmCalendar());
		assertEquals(Date.from(parse("2026-01-15T11:00:00Z")), a.getEnd(), "end = start + 1 hour");
	}

	@Test
	void nullCalendarTest() {
		Appointment a = getAppointment();
		assertSame(a, icalUtils.parseCalendartoAppointment(a, null, "etag"), "null calendar -> unchanged");
	}

	@Test
	void parseCalendartoAppointmentsTest() throws Exception {
		String text =
			"""
			BEGIN:VCALENDAR\r
			VERSION:2.0\r
			BEGIN:VEVENT\r
			UID:uid-1\r
			SUMMARY:Event A\r
			DTSTART:20260115T100000Z\r
			END:VEVENT\r
			BEGIN:VEVENT\r
			UID:uid-2\r
			SUMMARY:Event B\r
			DTSTART:20260116T100000Z\r
			END:VEVENT\r
			END:VCALENDAR\r
			""";
		List<Appointment> aps = icalUtils.parseCalendartoAppointments(new CalendarBuilder().build(new StringReader(text)), 1L);
		assertEquals(2, aps.size(), "two events");
		assertEquals("uid-1", aps.get(0).getIcalId(), "uid 1");
		assertEquals("Event A", aps.get(0).getTitle(), "title 1");
		assertEquals("uid-2", aps.get(1).getIcalId(), "uid 2");
		for (Appointment a : aps) {
			assertEquals(1L, a.getOwner().getId(), "owner");
			assertEquals(Appointment.Reminder.NONE, a.getReminder(), "reminder");
			assertTrue(a.getRoom().isAppointment(), "default room");
			assertFalse(a.isDeleted(), "deleted");
		}
	}

	@Test
	void organizerSelfTest() throws Exception {
		Appointment a = getAppointment();
		icalUtils.parseCalendartoAppointment(a, ical("ORGANIZER:mailto:" + EMAIL), "e");
		assertTrue(a.getMeetingMembers().isEmpty(), "organizer == owner -> no member");
	}

	@Test
	void organizerUserTest() throws Exception {
		User u = createUser();
		Appointment a = getAppointment();
		icalUtils.parseCalendartoAppointment(a, ical("ORGANIZER:mailto:" + u.getAddress().getEmail()), "e");
		List<MeetingMember> members = a.getMeetingMembers();
		assertEquals(1, members.size(), "one member");
		assertEquals(u.getId(), members.get(0).getUser().getId(), "organizer user");
	}

	@Test
	void organizerContactTest() throws Exception {
		Appointment a = getAppointment();
		icalUtils.parseCalendartoAppointment(a, ical("ORGANIZER:mailto:stranger@local"), "e");
		List<MeetingMember> members = a.getMeetingMembers();
		assertEquals(1, members.size(), "one member");
		assertEquals("stranger@local", members.get(0).getUser().getAddress().getEmail(), "contact created");
	}

	@Test
	void attendeesTest() throws Exception {
		User u = createUser();
		Appointment a = getAppointment();
		icalUtils.parseCalendartoAppointment(a, ical(
			"ORGANIZER:mailto:" + EMAIL,
			"ATTENDEE;ROLE=CHAIR:mailto:" + EMAIL,
			"ATTENDEE;ROLE=REQ-PARTICIPANT:mailto:" + u.getAddress().getEmail(),
			"ATTENDEE;ROLE=REQ-PARTICIPANT:mailto:guest@local"), "e");
		// members are stored in a HashSet, compare as a set
		Set<String> emails = a.getMeetingMembers().stream().map(m -> m.getUser().getAddress().getEmail()).collect(toSet());
		assertEquals(Set.of(u.getAddress().getEmail(), "guest@local"), emails, "CHAIR matching organizer skipped");
	}

	@Test
	void parseAppointmenttoCalendarTest() {
		Appointment a = getAppointment();
		a.setIcalId(null);

		Calendar cal = icalUtils.parseAppointmenttoCalendar(a);
		assertEquals(IcalUtils.PROD_ID, cal.getPropertyList().getProperty("PRODID").get().getValue(), "prodid");
		assertEquals(1, cal.getComponents(Component.VTIMEZONE).size(), "owner timezone");

		List<CalendarComponent> events = cal.getComponents(Component.VEVENT);
		assertEquals(1, events.size(), "one event");
		VEvent v = (VEvent) events.get(0);
		assertEquals("appointmentName", v.getSummary().getValue(), "summary");
		assertEquals("appointmentLocation", v.getLocation().getValue(), "location");
		assertNotNull(a.getIcalId(), "uid assigned");
		assertEquals(a.getIcalId(), v.getProperty(Property.UID).get().getValue(), "uid");
		assertEquals("mailto:" + EMAIL, v.getOrganizer().getValue(), "organizer");
		assertEquals(1, v.getAttendees().size(), "owner as CHAIR only");
		assertEquals("mailto:" + EMAIL, v.getAttendees().get(0).getValue(), "chair");
	}

	@Test
	void parseAppointmentstoCalendarTest() {
		User owner = userDao.get(1L);
		User u = createUser();
		Date start = new Date();
		Date end = new Date(start.getTime() + 3_600_000);
		Appointment a1 = getAppointment(owner, null, start, end);
		Appointment a2 = getAppointment(owner, null, start, end);

		MeetingMember m = new MeetingMember();
		m.setUser(u);
		m.setDeleted(false);
		m.setAppointment(a1);
		a1.setMeetingMembers(new ArrayList<>(List.of(m)));

		Calendar cal = icalUtils.parseAppointmentstoCalendar(List.of(a1, a2), owner.getId());
		List<CalendarComponent> events = cal.getComponents(Component.VEVENT);
		assertEquals(2, events.size(), "two events");
		assertEquals(2, ((VEvent) events.get(0)).getAttendees().size(), "member + owner CHAIR");
	}

	private OmCalendar newOmCalendar() {
		OmCalendar oc = new OmCalendar();
		oc.setOwner(userDao.get(1L));
		return oc;
	}

	// parses a VCALENDAR with a single VEVENT, with optional extra properties
	private static Calendar ical(String... eventProps) throws Exception {
		StringBuilder sb = new StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n")
			.append("BEGIN:VEVENT\r\nUID:uid-1\r\nSUMMARY:WS Event\r\n")
			.append("DTSTAMP:20260115T090000Z\r\nDTSTART:20260115T100000Z\r\n");
		for (String prop : eventProps) {
			sb.append(prop).append("\r\n");
		}
		sb.append("END:VEVENT\r\nEND:VCALENDAR");
		return new CalendarBuilder().build(new StringReader(sb.toString()));
	}

	private static Calendar icalWithVTimeZone(String tzid) throws Exception {
		String text = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nBEGIN:VTIMEZONE\r\nTZID:" + tzid + "\r\nEND:VTIMEZONE\r\nEND:VCALENDAR";
		return new CalendarBuilder().build(new StringReader(text));
	}
}

