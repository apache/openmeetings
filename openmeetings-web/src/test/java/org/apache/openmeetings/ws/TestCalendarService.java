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
package org.apache.openmeetings.ws;

import static java.util.UUID.randomUUID;
import static org.apache.openmeetings.util.CalendarHelper.getDate;
import static org.apache.openmeetings.web.AbstractOmServerTest.getUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Stream;

import org.apache.openmeetings.db.dao.calendar.MeetingMemberDao;
import org.apache.openmeetings.db.dao.room.InvitationDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.dto.basic.ServiceResult;
import org.apache.openmeetings.db.dto.calendar.AppointmentDTO;
import org.apache.openmeetings.db.dto.calendar.MeetingMemberDTO;
import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.calendar.MeetingMember;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.db.mapper.CalendarMapper;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.openjson.JSONArray;
import com.github.openjson.JSONObject;

import jakarta.ws.rs.core.Form;
import jakarta.ws.rs.core.Response;

class TestCalendarService extends CalendarServiceTestBase {
	@Test
	void testGetByAppRoom() {
		actualTest(null);
	}

	@Test
	void testGetByPublicRoom() {
		actualTest(getBean(RoomDao.class).get(5L)); //default public presentation room
	}

	// taken from here https://github.com/devspidr/XSS_payloads_list
	private static Stream<Arguments> providePayloads() {
		return Stream.of(
			Arguments.of("<img src/onerror=prompt(8)>", "")
			, Arguments.of("</scrip</script>t><img src =q onerror=prompt(8)>", "t&gt;")
			, Arguments.of("<script\\x20type=\"text/javascript\">javascript:alert(1);</script>", "javascript:alert(1);")
			, Arguments.of("'`\"><\\x3Cscript>javascript:alert(1)</script>", "&#39;&#96;&#34;&gt;&lt;\\x3Cscript&gt;javascript:alert(1)")
			, Arguments.of("<svg onResize svg onResize=\"javascript:javascript:alert(1)\"></svg onResize>", "")
			, Arguments.of("<script>javascript:alert(1)</script\\x0D", "")
			, Arguments.of("<a href=\"javas\\x0Bcript:javascript:alert(1)\" id=\"fuzzelement1\">test</a>", "test")
			, Arguments.of("ABC<div style=\"x:\\xE2\\x80\\x81expression(javascript:alert(1)\">DEF", "ABC<div>DEF</div>")
		);
	}

	@ParameterizedTest
	@MethodSource("providePayloads")
	void testSanitize(String payload, String filtered) {
		String baseDesc = "Русский Тест";
		LocalDateTime base = LocalDateTime.now()
				.plusDays(1)
				.withHour(12)
				.withMinute(0)
				.withSecond(0);
		Date from = getDate(base, "GMT");
		Date to = getDate(base.plusHours(2), "GMT");
		User u = new User();
		AppointmentDTO dto = new AppointmentDTO(AbstractOmServerTest.getAppointment(u, null, from, to));
		dto.setDescription(baseDesc + payload);
		Appointment appt = getBean(CalendarMapper.class).get(dto, u);
		assertEquals(baseDesc + filtered, appt.getDescription(), "desc should be sanitized: " + payload);
	}

	@Test
	void testCreate() {
		assertNotNull(createApp("test"));
	}

	@Test
	void testCreateWrongOwner() throws Exception {
		JSONObject o1 = createAppointment("SOAP event")
			.put("owner", new JSONObject().put("id", 1L));

		User u = getUser(randomUUID().toString());
		String sid = loginUser(u);

		Response resp1 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid)
				.form(new Form().param("appointment", o1.toString()));

		assertNotNull(resp1, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp1.getStatus(), "Call should be successful");
		AppointmentDTO dto = resp1.readEntity(AppointmentDTO.class);
		assertNotNull(dto, "Valid DTO should be returned");
		assertNotNull(dto.getId(), "DTO id should be valid");

		assertEquals(u.getId(), dto.getOwner().getId(), "Appointment Owner");
	}

	@Test
	void testUpdateWrongOwner() throws Exception {
		JSONObject o1 = createAppointment("SOAP event");

		String sid1 = loginNewUser();

		Response resp1 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid1)
				.form(new Form().param("appointment", o1.toString()));

		assertNotNull(resp1, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp1.getStatus(), "Call should be successful");
		AppointmentDTO dto = resp1.readEntity(AppointmentDTO.class);
		assertNotNull(dto, "Valid DTO should be returned");
		assertNotNull(dto.getId(), "DTO id should be valid");

		JSONObject o2 = dto.toJson();
		o2.put("title", "hijacked").put("owner", null);

		String sid2 = loginNewUser();
		Response resp2 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid2)
				.form(new Form().param("appointment", o2.toString()));
		assertNotNull(resp2, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), resp2.getStatus(), "Call should NOT be successful");
	}

	@Test
	void testUpdateExistingRoomWrongOwner() throws Exception {
		JSONObject o1 = createAppointment("SOAP event")
			.put("room", new JSONObject()
					.put("id", 5)
					.put("type", Room.Type.PRESENTATION.name())
			); // use public room accessible to anyone

		String sid1 = loginNewUser();

		Response resp1 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid1)
				.form(new Form().param("appointment", o1.toString()));

		assertNotNull(resp1, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp1.getStatus(), "Call should be successful");
		AppointmentDTO dto = resp1.readEntity(AppointmentDTO.class);
		assertNotNull(dto, "Valid DTO should be returned");
		assertNotNull(dto.getId(), "DTO id should be valid");

		JSONObject o2 = dto.toJson();
		o2.put("title", "hijacked").put("owner", null);

		String sid2 = loginNewUser();
		Response resp2 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid2)
				.form(new Form().param("appointment", o2.toString()));
		assertNotNull(resp2, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), resp2.getStatus(), "Call should NOT be successful");
	}

	@Test
	void testDeleteError() {
		ServiceResult sr = login();
		Response resp = getClient(getCalendarUrl())
				.path("/" + Long.MAX_VALUE) //non-existent ID
				.query("sid", sr.getMessage())
				.delete();

		assertNotEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should NOT be successful");
	}

	@Test
	void testDelete() {
		String sid = loginNewUser();

		JSONObject o = createAppointment("test delete");
		Response resp1 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid)
				.form(new Form().param("appointment", o.toString()));

		assertNotNull(resp1, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp1.getStatus(), "Call should be successful");
		AppointmentDTO dto = resp1.readEntity(AppointmentDTO.class);
		assertNotNull(dto, "Valid DTO should be returned");

		Response resp2 = getClient(getCalendarUrl())
				.path("/" + dto.getId())
				.query("sid", sid)
				.delete();

		assertEquals(Response.Status.OK.getStatusCode(), resp2.getStatus(), "Call should be successful");
	}

	@Test
	void testCreateWithOmMm() throws Exception {
		JSONObject o = createAppointment("test")
				.put("meetingMembers", new JSONArray()
					.put(new JSONObject().put("userId", 1)));

		String sid = loginNewUser();

		Response resp = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid)
				.form(new Form().param("appointment", o.toString()));

		assertNotNull(resp, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
		AppointmentDTO dto = resp.readEntity(AppointmentDTO.class);
		assertNotNull(dto, "Valid DTO should be returned");
		assertNotNull(dto.getId(), "DTO id should be valid");
	}

	@Test
	void testCreateWithGuests() throws Exception {
		String sid = loginNewUser();
		AppointmentDTO dto = createEventWithGuests(sid);

		//try to change MM list
		JSONObject o1 = dto.toJson()
				.put("meetingMembers", new JSONArray()
						.put(new JSONObject().put("userId", 1)));

		Response resp = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid)
				.form(new Form().param("appointment", o1.toString()));

		assertNotNull(resp, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
		dto = resp.readEntity(AppointmentDTO.class);
		assertNotNull(dto, "Valid DTO should be returned");
		assertNotNull(dto.getId(), "DTO id should be valid");
		assertEquals(1, dto.getMeetingMembers().size(), "DTO should have 1 attendees");
	}

	@Test
	void testCreateWithGuestsCleanOne() throws Exception {
		String sid = loginNewUser();
		AppointmentDTO dto = createEventWithGuests(sid);
		List<MeetingMemberDTO> initialList = new ArrayList<>(dto.getMeetingMembers());
		MeetingMemberDao mmDao = getBean(MeetingMemberDao.class);
		MeetingMember mm = mmDao.get(initialList.get(initialList.size() - 1).getId());
		Long mmId = mm.getId();
		Long mmUserId = mm.getUser().getId();
		String hash = mm.getInvitation().getHash();
		dto.getMeetingMembers().remove(initialList.size() - 1);

		//try to change MM list
		JSONObject o = dto.toJson();
		Response resp = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid)
				.form(new Form().param("appointment", o.toString()));

		assertNotNull(resp, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
		dto = resp.readEntity(AppointmentDTO.class);
		assertNotNull(dto, "Valid DTO should be returned");
		assertNotNull(dto.getId(), "DTO id should be valid");
		assertEquals(1, dto.getMeetingMembers().size(), "DTO should have 1 attendees");

		assertNull(mmDao.get(mmId), "Meeting member should deleted");
		assertNull(getBean(InvitationDao.class).getByHash(hash, true), "Invitation should deleted");
		User uc = getBean(UserDao.class).get(mmUserId);
		assertNotNull(uc, "Meeting member user should not be deleted");
		assertFalse(uc.isDeleted(), "Meeting member user should not be deleted");
	}

	@Test
	void testGetByTitle() {
		String title = "title" + randomUUID().toString();
		String sid = createApp(title);
		@SuppressWarnings("unchecked")
		List<AppointmentDTO> list = (List<AppointmentDTO>)getClient(getCalendarUrl())
			.path("/title/" + title)
			.query("sid", sid)
			.getCollection(AppointmentDTO.class);

		assertEquals(1, list.size(), "List of one item should be returned");
		assertEquals(title, list.get(0).getTitle(), "Title should match");

		title = randomUUID().toString();
		@SuppressWarnings("unchecked")
		List<AppointmentDTO> list1 = (List<AppointmentDTO>)getClient(getCalendarUrl())
			.path("/title/" + title)
			.query("sid", sid)
			.getCollection(AppointmentDTO.class);
		assertEquals(0, list1.size(), "None items should be returned");
	}
}
