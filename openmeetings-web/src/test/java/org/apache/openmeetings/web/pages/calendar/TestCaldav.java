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

import static java.time.ZoneOffset.UTC;
import static java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME;
import static java.util.UUID.randomUUID;
import static org.apache.openmeetings.web.common.BasePanel.EVT_CLICK;
import static org.apache.openmeetings.web.pages.calendar.TestCalendar.clickEvent;
import static org.apache.openmeetings.web.pages.calendar.TestCalendar.openCalendar;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.Base64;

import org.apache.openmeetings.db.dao.calendar.OmCalendarDao;
import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.calendar.OmCalendar;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.util.OmException;
import org.apache.openmeetings.web.AbstractWicketTesterTest;
import org.apache.openmeetings.web.user.calendar.CalendarDialog;
import org.apache.openmeetings.web.user.calendar.CalendarPanel;
import org.apache.wicket.ajax.AjaxEventBehavior;
import org.apache.wicket.ajax.form.AjaxFormSubmitBehavior;
import org.apache.wicket.behavior.AbstractAjaxBehavior;
import org.apache.wicket.util.tester.FormTester;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.wicketstuff.jquery.ui.calendar7.CalendarView;

import jakarta.inject.Inject;

@Testcontainers
class TestCaldav extends AbstractWicketTesterTest {
	private static final Logger log = LoggerFactory.getLogger(TestCaldav.class);
	static final String CONTENT_CALENDAR = "text/calendar";
	static final String CALDAV_USER = "alice";
	static final String CALDAV_PWD = "secret";
	private static final String CALDAV_SERVER_CONFIG = """
			[server]
			hosts = 0.0.0.0:5232

			[auth]
			type = htpasswd
			htpasswd_filename = /config/users
			htpasswd_encryption = plain

			[rights]
			type = from_file
			file = /config/rights

			[storage]
			filesystem_folder = /data/collections
			""";

	private static final String CALDAV_SERVER_RIGHTS = """
			[owner-write]
			user = .+
			collection = {user}(/.*)?
			permissions = RrWw

			[deny-anonymous-private]
			user = ^$
			collection = (?!public(/|$)).+
			permissions =

			[public-calendars]
			user = .*
			collection = public(/.*)?
			permissions = RrWw

			[root-create-public]
			user = .*
			collection =
			permissions = RW

			[fallback-read]
			user = .*
			collection = .*
			permissions = Rr
			""";

	private static final String EVENT_PUB_TITLE = "Test Public Event";
	private static final String EVENT_TITLE = "Test Event";
	static final String CALDAV_HREF = "/" + CALDAV_USER + "/work/";
	public static final String PATH_CAL_DLG = "calendarDialog";
	public static final String PATH_CAL_ITEM = "calendarListContainer:items:0";
	public static final String FULL_PATH_CAL_DLG = PATH_CHILD + ":" + PATH_CAL_DLG;
	static final String PATH_APPT_DLG = PATH_CHILD + ":calendarAppointment";
	static final String PATH_APPT_DLG_FRM = PATH_APPT_DLG + ":appForm";

	@Container
	@SuppressWarnings("resource")
	static GenericContainer<?> hybridServer = new GenericContainer<>("tomsquest/docker-radicale:latest")
			.withExposedPorts(5232)
			// Only copy config files to /config (read-only for radicale)
			.withCopyToContainer(Transferable.of(CALDAV_SERVER_CONFIG), "/config/config")
			.withCopyToContainer(Transferable.of(CALDAV_SERVER_RIGHTS), "/config/rights")
			.withCopyToContainer(Transferable.of(CALDAV_USER + ":" + CALDAV_PWD + "\n"), "/config/users")
			.waitingFor(Wait.forHttp("/.well-known/caldav").forStatusCode(200));

	@Inject
	private OmCalendarDao calendarDao;

	@AfterEach
	void cleanUp() {
		Long uid = userDao.getByLogin(REGULAR_USERNAME, User.Type.USER, null).getId();
		calendarDao.getByUser(uid).forEach(calendarDao::delete);
	}

	@BeforeAll
	static void seedCalendars() {
		HttpClient client = HttpClient.newHttpClient();

		// 1. Public principal folder -> public calendar -> sample event
		URI base = getBaseUri();
		send(base.resolve("/public/"), client, "MKCOL", null, null, null);
		send(base.resolve("/public/events/"), client, "MKCALENDAR", null, null, null);
		send(base.resolve("/public/events/event-123.ics"), client, "PUT", null, CONTENT_CALENDAR
				, ical("event-123@example.com", EVENT_PUB_TITLE));

		// 2. User's principal folder -> Users's work calendar -> sample event
		send(base.resolve(CALDAV_USER + "/work/"), client, "MKCALENDAR", userAuth(), null, null);
		send(base.resolve(CALDAV_USER + "/work/event-123.ics"), client, "PUT", userAuth(), CONTENT_CALENDAR
				, ical("event-123@example.com", EVENT_TITLE));
	}

	@AfterAll
	static void printLogs() {
		log.debug(hybridServer.getLogs());
	}

	static String ical(String uid, String summary) {
		return """
				BEGIN:VCALENDAR
				VERSION:2.0
				PRODID:-//Test//CalDAV//EN
				BEGIN:VEVENT
				UID:%s
				DTSTAMP:20260101T090000Z
				DTSTART:20260115T100000Z
				DTEND:20260115T110000Z
				SUMMARY:%s
				END:VEVENT
				END:VCALENDAR
				""".formatted(uid, summary);
	}

	static String userAuth() {
		return "Basic " + Base64.getEncoder().encodeToString((CALDAV_USER + ":" + CALDAV_PWD).getBytes(StandardCharsets.UTF_8));
	}

	static void send(URI uri, HttpClient client, String method, String auth, String contentType, String body) {
		try {
			HttpRequest.Builder builder = HttpRequest.newBuilder(uri);
			if (auth != null) {
				builder.header("Authorization", auth);
			}
			if (body != null) {
				builder.header("Content-Type", contentType);
				builder.method(method, HttpRequest.BodyPublishers.ofString(body));
			} else {
				builder.method(method, HttpRequest.BodyPublishers.noBody());
			}
			HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() >= 300) {
				throw new IllegalStateException(method + " " + uri + " failed: " + response.statusCode() + " " + response.body());
			}
		} catch (Exception e) {
			throw new IllegalStateException(method + " " + uri + " failed", e);
		}
	}

	private static HttpResponse<String> httpGet(String path) {
		try {
			return HttpClient.newHttpClient().send(
					HttpRequest.newBuilder(getBaseUri().resolve(path)).header("Authorization", userAuth()).GET().build(),
					HttpResponse.BodyHandlers.ofString());
		} catch (Exception e) {
			throw new IllegalStateException("GET " + path + " failed", e);
		}
	}

	private static URI getBaseUri() {
		return URI.create("http://" + hybridServer.getHost() + ":" + hybridServer.getMappedPort(5232));
	}

	// Add a calendar via the dialog form and return the created entity, if any.
	// Discovery persists the server's collection with its displayname, so the
	// typed title is ignored and the entity is matched by href
	private OmCalendar addCalendar(CalendarPanel cal, String url, String pwd) {
		return addCalendar(cal, url, CALDAV_USER, pwd, CALDAV_HREF);
	}

	private OmCalendar addCalendar(CalendarPanel cal, String url, String login, String pwd, String hrefSuffix) {
		tester.clickLink(cal.get("submitCalendar"));

		FormTester form = tester.newFormTester(FULL_PATH_CAL_DLG + ":calform");
		form.setValue("title", "added");
		form.setValue("url", url);
		if (login != null) {
			form.setValue("login", login);
			form.setValue("password", pwd);
		}
		tester.executeBehavior(cal.get(PATH_CAL_DLG + String.format(PATH_BTN_TMPL, 0))
				.getBehaviors(AjaxFormSubmitBehavior.class).getFirst());

		Long uid = userDao.getByLogin(REGULAR_USERNAME, User.Type.USER, null).getId();
		return calendarDao.getByUser(uid).stream()
			.filter(c -> c.getHref() != null && c.getHref().endsWith(hrefSuffix))
			.findFirst()
			.orElse(null);
	}

	private void seedEvent(String path, String uid, String title) {
		send(getBaseUri().resolve(path)
			, HttpClient.newHttpClient()
			, "PUT"
			, userAuth()
			, CONTENT_CALENDAR
			, ical(uid + "@example.com", title));
	}

	private Appointment pulledAppointment(Long calId, String title) {
		return appointmentDao.getbyCalendar(calId).stream()
				.filter(a -> title.equals(a.getTitle())).findFirst().orElseThrow();
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void testAddPositive(boolean search) throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			OmCalendar c = addCalendar(cal
				, (search ? getBaseUri() : getBaseUri().resolve(CALDAV_USER + "/")).toString()
				, CALDAV_PWD);
			assertNotNull(c, "Calendar should be added");

			var calItem = cal.get(PATH_CAL_ITEM);
			assertNotNull(calItem, "Calendar item should be added");
			tester.executeBehavior(calItem.getBehaviors(AjaxEventBehavior.class).getFirst());

			CalendarDialog dlg = (CalendarDialog)cal.get(PATH_CAL_DLG);
			assertTrue(dlg.isVisible(), "Dialog MUST be displayed");

			// delete
			var delBtn = cal.get(PATH_CAL_DLG + String.format(PATH_BTN_TMPL, 1));
			assertTrue(delBtn.isVisible(), "Delete button MUST be displayed");
			tester.executeAjaxEvent(delBtn, EVT_CLICK);

			assertNull(cal.get(PATH_CAL_ITEM), "Calendar item should be deleted");
		}));
	}

	@Test
	void testAddPublicPositive() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve("public/events/").toString()
				, null
				, null
				, "/public/events/");
			assertNotNull(c, "Public calendar should be added");
			// a direct collection keeps the typed title, unlike principal discovery
			assertEquals("added", c.getTitle());
		}));
	}

	@Test
	void testAddNegative() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			// Radicale answers the OPTIONS preflight without auth, so a wrong password
			// passes testConnection; an unreachable address is what fails it
			assertNull(addCalendar(cal, "http://localhost:1/", "wrong" + randomUUID()),
					"Calendar should not be added");
			checkErrors(1);
		}));
	}

	@Test
	void testSyncPositive() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve(CALDAV_USER + "/").toString()
				, CALDAV_PWD);
			assertNotNull(c, "Calendar should be added");

			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);

			Appointment a = pulledAppointment(c.getId(), EVENT_TITLE);
			assertNotNull(a.getHref(), "Pulled event should have an href");
		}));
	}

	@Test
	void testSyncPublic() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve("public/events/").toString()
				, null
				, null
				, "/public/events/");
			assertNotNull(c, "Public calendar should be added");

			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);

			Appointment a = pulledAppointment(c.getId(), EVENT_PUB_TITLE);
			assertNotNull(a.getHref(), "Pulled event should have an href");
		}));
	}

	@Test
	void testAppointmentUpdate() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			String uid = randomUUID().toString();
			send(getBaseUri().resolve(CALDAV_USER + "/work/" + uid + ".ics")
				, HttpClient.newHttpClient()
				, "PUT"
				, userAuth()
				, CONTENT_CALENDAR
				, ical(uid + "@example.com", "update" + uid));

			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve(CALDAV_USER + "/").toString()
				, CALDAV_PWD);
			assertNotNull(c, "Calendar should be added");
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);
			Appointment a = pulledAppointment(c.getId(), "update" + uid);

			clickEvent(tester, cal, a);
			String newTitle = "pushed" + uid;
			FormTester form = tester.newFormTester(PATH_APPT_DLG_FRM);
			form.setValue("title", newTitle);
			tester.executeBehavior(getButtonBehavior(PATH_APPT_DLG, 0));

			a = appointmentDao.get(a.getId());
			assertNotNull(a.getHref(), "Href should be set after push");
			HttpResponse<String> r = httpGet(a.getHref());
			assertEquals(200, r.statusCode(), "Pushed event should exist on the server");
			assertTrue(r.body().contains(newTitle), "Server should store the updated title");
		}));
	}

	@Test
	void testAppointmentUpdatePublic() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			String uid = randomUUID().toString();
			seedEvent("public/events/" + uid + ".ics", uid, "update" + uid);

			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve("public/events/").toString()
				, null
				, null
				, "/public/events/");
			assertNotNull(c, "Public calendar should be added");
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);
			Appointment a = pulledAppointment(c.getId(), "update" + uid);

			clickEvent(tester, cal, a);
			String newTitle = "pushed" + uid;
			FormTester form = tester.newFormTester(PATH_APPT_DLG_FRM);
			form.setValue("title", newTitle);
			tester.executeBehavior(getButtonBehavior(PATH_APPT_DLG, 0));

			a = appointmentDao.get(a.getId());
			assertNotNull(a.getHref(), "Href should be set after push");
			HttpResponse<String> r = httpGet(a.getHref());
			assertEquals(200, r.statusCode(), "Pushed event should exist on the server");
			assertTrue(r.body().contains(newTitle), "Server should store the updated title");
		}));
	}

	@Test
	void testAppointmentDelete() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			String uid = randomUUID().toString();
			send(getBaseUri().resolve(CALDAV_USER + "/work/" + uid + ".ics")
				, HttpClient.newHttpClient()
				, "PUT"
				, userAuth()
				, CONTENT_CALENDAR
				, ical(uid + "@example.com", "delete" + uid));

			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve(CALDAV_USER + "/").toString()
				, CALDAV_PWD);
			assertNotNull(c, "Calendar should be added");
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);
			Appointment a = pulledAppointment(c.getId(), "delete" + uid);
			String href = a.getHref();

			clickEvent(tester, cal, a);
			var delBtn = p.get(PATH_APPT_DLG + String.format(PATH_BTN_TMPL, 2));
			assertTrue(delBtn.isVisible(), "Delete button MUST be displayed");
			tester.executeAjaxEvent(delBtn, EVT_CLICK);

			assertNull(appointmentDao.get(a.getId()), "Appointment should be deleted");
			assertEquals(404, httpGet(href).statusCode(), "Event should be deleted on the server");
		}));
	}

	@Test
	void testAppointmentDeletePublic() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			String uid = randomUUID().toString();
			seedEvent("public/events/" + uid + ".ics", uid, "delete" + uid);

			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve("public/events/").toString()
				, null
				, null
				, "/public/events/");
			assertNotNull(c, "Public calendar should be added");
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);
			Appointment a = pulledAppointment(c.getId(), "delete" + uid);
			String href = a.getHref();

			clickEvent(tester, cal, a);
			var delBtn = p.get(PATH_APPT_DLG + String.format(PATH_BTN_TMPL, 2));
			assertTrue(delBtn.isVisible(), "Delete button MUST be displayed");
			tester.executeAjaxEvent(delBtn, EVT_CLICK);

			assertNull(appointmentDao.get(a.getId()), "Appointment should be deleted");
			assertEquals(404, httpGet(href).statusCode(), "Event should be deleted on the server");
		}));
	}

	@Test
	void testSyncServerSideUpdate() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			String uid = randomUUID().toString();
			seedEvent(CALDAV_USER + "/work/" + uid + ".ics", uid, "before" + uid);

			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve(CALDAV_USER + "/").toString()
				, CALDAV_PWD);
			assertNotNull(c, "Calendar should be added");
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);
			Appointment a = pulledAppointment(c.getId(), "before" + uid);
			String etag = a.getEtag();
			assertNotNull(etag, "Pulled event should have an etag");

			// modify the event on the server, then resync
			seedEvent(CALDAV_USER + "/work/" + uid + ".ics", uid, "after" + uid);
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);

			a = appointmentDao.get(a.getId());
			assertEquals("after" + uid, a.getTitle(), "Title should follow the server change");
			assertNotEquals(etag, a.getEtag(), "Etag should be refreshed");
		}));
	}

	@Test
	void testSyncServerSideDelete() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			String uid = randomUUID().toString();
			seedEvent(CALDAV_USER + "/work/" + uid + ".ics", uid, "delete" + uid);

			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve(CALDAV_USER + "/").toString()
				, CALDAV_PWD);
			assertNotNull(c, "Calendar should be added");
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);
			Appointment a = pulledAppointment(c.getId(), "delete" + uid);

			// delete the event on the server, then resync
			send(getBaseUri().resolve(CALDAV_USER + "/work/" + uid + ".ics")
				, HttpClient.newHttpClient()
				, "DELETE"
				, userAuth()
				, CONTENT_CALENDAR
				, null);
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);

			assertNull(appointmentDao.get(a.getId()), "Appointment should follow the server delete");
		}));
	}

	@Test
	void testSyncServerSideAdd() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve(CALDAV_USER + "/").toString()
				, CALDAV_PWD);
			assertNotNull(c, "Calendar should be added");
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);
			assertNotNull(pulledAppointment(c.getId(), EVENT_TITLE), "Seeded event should be pulled");

			// add a new event on the server, then resync
			String uid = randomUUID().toString();
			seedEvent(CALDAV_USER + "/work/" + uid + ".ics", uid, "added" + uid);
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);

			Appointment a = pulledAppointment(c.getId(), "added" + uid);
			assertNotNull(a.getHref(), "Newly pulled event should have an href");
		}));
	}

	@Test
	void testPushNewAppointment() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			OmCalendar c = addCalendar(cal
				, getBaseUri().resolve(CALDAV_USER + "/").toString()
				, CALDAV_PWD);
			assertNotNull(c, "Calendar should be added");

			// open the new appointment dialog and save the event to the calendar
			tester.getRequest().setParameter("allDay", String.valueOf(false));
			final String date = LocalDateTime.of(2017, Month.NOVEMBER, 13, 13, 13).atOffset(UTC).format(ISO_OFFSET_DATE_TIME);
			tester.getRequest().setParameter("startDate", date);
			tester.getRequest().setParameter("endDate", date);
			tester.getRequest().setParameter("viewName", CalendarView.dayGridMonth.name());
			tester.executeBehavior(cal.get("form:calendar").getBehaviors(AbstractAjaxBehavior.class).get(1)); //OnSelectAjaxBehavior

			String title = "pushed" + randomUUID();
			FormTester form = tester.newFormTester(PATH_APPT_DLG_FRM);
			form.setValue("title", title);
			form.setValue("calendar", String.valueOf(c.getId()));
			tester.executeBehavior(getButtonBehavior(PATH_APPT_DLG, 0));

			User u = userDao.getByLogin(REGULAR_USERNAME, User.Type.USER, null);
			Appointment a = appointmentDao.searchByTitle(u.getId(), title).getFirst();
			assertNotNull(a.getHref(), "Href should be set after push");
			HttpResponse<String> r = httpGet(a.getHref());
			assertEquals(200, r.statusCode(), "Pushed event should exist on the server");
			assertTrue(r.body().contains(title), "Server should store the pushed event");
		}));
	}
}
