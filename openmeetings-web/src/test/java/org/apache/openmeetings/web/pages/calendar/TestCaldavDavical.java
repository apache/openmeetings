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
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.CALDAV_HREF;
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.CALDAV_PWD;
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.CALDAV_USER;
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.CONTENT_CALENDAR;
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.FULL_PATH_CAL_DLG;
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.PATH_APPT_DLG;
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.PATH_APPT_DLG_FRM;
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.PATH_CAL_DLG;
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.ical;
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.send;
import static org.apache.openmeetings.web.pages.calendar.TestCaldav.userAuth;
import static org.apache.openmeetings.web.pages.calendar.TestCalendar.openCalendar;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.Month;

import org.apache.openmeetings.db.dao.calendar.OmCalendarDao;
import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.calendar.OmCalendar;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.util.OmException;
import org.apache.openmeetings.web.AbstractWicketTesterTest;
import org.apache.openmeetings.web.user.calendar.CalendarPanel;
import org.apache.wicket.ajax.form.AjaxFormSubmitBehavior;
import org.apache.wicket.behavior.AbstractAjaxBehavior;
import org.apache.wicket.util.tester.FormTester;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.wicketstuff.jquery.ui.calendar7.CalendarView;

import jakarta.inject.Inject;

/**
 * CalDAV integration tests against a real DAViCal server (with PostgreSQL).
 * DAViCal advertises {@code sync-token}, so discovery lands on
 * {@code WEBDAV_SYNC} (RFC 6578); the CTAG test forces the Apple
 * {@code getctag} path on the same server.
 */
@Testcontainers
class TestCaldavDavical extends AbstractWicketTesterTest {
	private static final Logger log = LoggerFactory.getLogger(TestCaldavDavical.class);
	private static final String DB_PASS = "davical";
	// The image's root-URL rewrite is broken, so always address the script directly
	private static final String CALDAV_WORK = "/caldav.php" + CALDAV_HREF;

	private static final String MKCALENDAR_XML = """
			<?xml version="1.0"?>
			<C:mkcalendar xmlns:C="urn:ietf:params:xml:ns:caldav" xmlns:D="DAV:">
				<C:set>
					<C:prop>
						<C:calendar>
							<D:displayname>work</D:displayname>
						</C:calendar>
					</C:prop>
				</C:set>
			</C:mkcalendar>
			""";

	private static final Network NETWORK = Network.newNetwork();

	@SuppressWarnings("resource")
	static final GenericContainer<?> db = new GenericContainer<>("postgres:16-alpine")
			.withNetwork(NETWORK)
			.withNetworkAliases("db")
			.withEnv("POSTGRES_PASSWORD", DB_PASS);

	@SuppressWarnings("resource")
	static final GenericContainer<?> davicalServer = new GenericContainer<>("tuxnvape/davical-standalone:latest")
			.withNetwork(NETWORK)
			.withEnv("DBHOST", "db")
			.withEnv("PASSDAVDB", DB_PASS)
			.withEnv("PGSQL_ROOT_PASS", DB_PASS)
			.withEnv("ADMINDAVICALPASS", "admin")
			.withEnv("HOST_NAME", "davical.test")
			.withExposedPorts(80)
			.withStartupTimeout(Duration.ofMinutes(3))
			// the entrypoint only starts httpd once the schema is loaded, so 200 means ready
			.waitingFor(Wait.forHttp("/").forPort(80).forStatusCode(200));

	@Inject
	private OmCalendarDao calendarDao;

	@AfterEach
	void cleanUp() {
		Long uid = userDao.getByLogin(REGULAR_USERNAME, User.Type.USER, null).getId();
		calendarDao.getByUser(uid).forEach(calendarDao::delete);
	}

	@BeforeAll
	static void setUp() throws Exception {
		// db MUST be running before davicalServer: the entrypoint blocks on pg_isready until it is
		db.start();
		davicalServer.start();

		// DAViCal local auth resolves the principal from the principal table,
		// and only usr/principal rows exist for a fresh install
		db.execInContainer("psql", "-U", "postgres", "davical", "-c", """
			INSERT INTO usr (username, password, fullname, email, active, joined, updated)
				VALUES ('%1$s', '**%2$s', 'Alice', 'alice@example.com', 't', now(), now());
			INSERT INTO principal (type_id, user_no, displayname, default_privileges)
				SELECT 1, user_no, fullname, privilege_to_bits('read') FROM usr WHERE username = '%1$s'
			""".formatted(CALDAV_USER, CALDAV_PWD));

		// DAViCal honors the explicit MKCALENDAR target path
		send(getBaseUri().resolve(CALDAV_WORK)
			, HttpClient.newHttpClient()
			, "MKCALENDAR"
			, userAuth()
			, "application/xml"
			, MKCALENDAR_XML);
	}

	@AfterAll
	static void tearDown() {
		log.debug(davicalServer.getLogs());
		log.debug(db.getLogs());
		if (davicalServer.isRunning()) {
			davicalServer.close();
		}
		if (db.isRunning()) {
			db.close();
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

	// All DAViCal HREFs echo the request's URL form, so the script prefix must stay in the base
	private static URI getBaseUri() {
		return URI.create("http://" + davicalServer.getHost() + ":" + davicalServer.getMappedPort(80));
	}

	// Add a calendar by its direct URL; discovery persists the entity with the server's displayname
	private OmCalendar addCalendar(CalendarPanel cal, String url) {
		tester.clickLink(cal.get("submitCalendar"));

		FormTester form = tester.newFormTester(FULL_PATH_CAL_DLG + ":calform");
		form.setValue("title", "added");
		form.setValue("url", url);
		form.setValue("login", CALDAV_USER);
		form.setValue("password", CALDAV_PWD);
		tester.executeBehavior(cal.get(PATH_CAL_DLG + String.format(PATH_BTN_TMPL, 0))
				.getBehaviors(AjaxFormSubmitBehavior.class).getFirst());

		Long uid = userDao.getByLogin(REGULAR_USERNAME, User.Type.USER, null).getId();
		return calendarDao.getByUser(uid).stream()
			.filter(c -> c.getHref() != null && c.getHref().endsWith(CALDAV_HREF))
			.findFirst()
			.orElse(null);
	}

	private void seedEvent(String uid, String title) {
		send(getBaseUri().resolve(CALDAV_WORK + uid + ".ics"), HttpClient.newHttpClient(), "PUT", userAuth(), CONTENT_CALENDAR,
				ical(uid + "@example.com", title));
	}

	private void deleteEvent(String uid) {
		send(getBaseUri().resolve(CALDAV_WORK + uid + ".ics"), HttpClient.newHttpClient(), "DELETE", userAuth(), null, null);
	}

	private Appointment pulledAppointment(Long calId, String title) {
		return appointmentDao.getbyCalendar(calId).stream()
				.filter(a -> title.equals(a.getTitle())).findFirst().orElseThrow();
	}

	@Test
	void testSyncServerSideUpdate() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			String uid = randomUUID().toString();
			seedEvent(uid, "before" + uid);

			OmCalendar c = addCalendar(cal, getBaseUri().resolve(CALDAV_WORK).toString());
			assertNotNull(c, "Calendar should be added");
			assertEquals(OmCalendar.SyncType.WEBDAV_SYNC, c.getSyncType(), "DAViCal should be discovered via sync-token");
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);
			Appointment a = pulledAppointment(c.getId(), "before" + uid);
			String etag = a.getEtag();
			assertNotNull(etag, "Pulled event should have an etag");

			// modify the event on the server, then resync
			seedEvent(uid, "after" + uid);
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);

			a = appointmentDao.get(a.getId());
			assertEquals("after" + uid, a.getTitle(), "Title should follow the server change");
			assertEquals(OmCalendar.SyncType.WEBDAV_SYNC, c.getSyncType(), "Sync type should be kept");
		}));
	}

	@Test
	void testSyncServerSideDelete() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			String uid = randomUUID().toString();
			seedEvent(uid, "delete" + uid);

			OmCalendar c = addCalendar(cal, getBaseUri().resolve(CALDAV_WORK).toString());
			assertNotNull(c, "Calendar should be added");
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);
			Appointment a = pulledAppointment(c.getId(), "delete" + uid);

			// delete the event on the server, then resync
			deleteEvent(uid);
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);

			assertNull(appointmentDao.get(a.getId()), "Appointment should follow the server delete");
		}));
	}

	@Test
	void testSyncServerSideAdd() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			OmCalendar c = addCalendar(cal, getBaseUri().resolve(CALDAV_WORK).toString());
			assertNotNull(c, "Calendar should be added");
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);

			// add a new event on the server, then resync
			String uid = randomUUID().toString();
			seedEvent(uid, "added" + uid);
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);

			Appointment a = pulledAppointment(c.getId(), "added" + uid);
			assertNotNull(a.getHref(), "Newly pulled event should have an href");
		}));
	}

	@Test
	void testCtagSync() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			String uid = randomUUID().toString();
			seedEvent(uid, "ctag" + uid);

			OmCalendar c = addCalendar(cal, getBaseUri().resolve(CALDAV_WORK).toString());
			assertNotNull(c, "Calendar should be added");

			// discovery prefers sync-token, so force the Apple getctag path
			c.setSyncType(OmCalendar.SyncType.CTAG);
			c.setToken(null);
			calendarDao.update(c);

			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);
			Appointment a = pulledAppointment(c.getId(), "ctag" + uid);
			assertNotNull(a.getEtag(), "Pulled event should have an etag");

			// the server ctag changes on item updates, triggering the full resync
			seedEvent(uid, "ctag after" + uid);
			tester.executeAjaxEvent(cal.get("syncCalendarButton"), EVT_CLICK);

			a = appointmentDao.get(a.getId());
			assertEquals("ctag after" + uid, a.getTitle(), "Title should follow the server change");
			assertEquals(OmCalendar.SyncType.CTAG, c.getSyncType(), "Sync type should be kept");
		}));
	}

	@Test
	void testPushNewAppointment() throws OmException {
		testArea(REGULAR_USERNAME, p -> openCalendar(tester, p, cal -> {
			OmCalendar c = addCalendar(cal, getBaseUri().resolve(CALDAV_WORK).toString());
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
