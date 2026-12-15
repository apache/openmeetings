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
import static org.apache.openmeetings.web.AbstractOmServerTest.createPass;
import static org.apache.openmeetings.web.AbstractOmServerTest.createUser;
import static org.apache.openmeetings.web.AbstractOmServerTest.getUser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collector;
import java.util.stream.Stream;

import org.apache.openmeetings.db.dao.calendar.AppointmentDao;
import org.apache.openmeetings.db.dao.file.FileItemDao;
import org.apache.openmeetings.db.dao.record.RecordingDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.dao.user.GroupDao;
import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.dto.basic.ServiceResult;
import org.apache.openmeetings.db.dto.calendar.AppointmentDTO;
import org.apache.openmeetings.db.dto.room.RoomDTO;
import org.apache.openmeetings.db.dto.room.RoomFileDTO;
import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.file.BaseFileItem;
import org.apache.openmeetings.db.entity.file.FileItem;
import org.apache.openmeetings.db.entity.record.Recording;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.room.RoomFile;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.db.mapper.CalendarMapper;
import org.apache.openmeetings.webservice.util.AppointmentParamConverter;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.openjson.JSONArray;
import com.github.openjson.JSONObject;

import jakarta.ws.rs.core.Form;
import jakarta.ws.rs.core.Response;

class TestCalendarServiceRoom extends CalendarServiceTestBase {
	private static User goodFilesUser = null;

	@BeforeAll
	static void setupAll() {
		goodFilesUser = getUser(randomUUID().toString());
		goodFilesUser.addGroup(getBean(GroupDao.class).get(1L));
		createUser(getBean(UserDao.class), goodFilesUser);
	}

	private static List<JSONObject> wrongRoom() throws Exception {
		JSONObject appt = createAppointment("tempAppt");
		List<JSONObject> rooms = new ArrayList<>();
		rooms.add(new JSONObject()
					.put("id", Long.MAX_VALUE) // non-existent
					.put("type", Room.Type.PRESENTATION.name()));

		RoomDao roomDao = getBean(RoomDao.class);
		// private Room no owner
		{
			Room r = new Room();
			r.setName("Unique self-descriptive name_1");
			r.setType(Room.Type.INTERVIEW);
			r.setIspublic(false);
			roomDao.update(r, null); // saving our new room
			assertNotNull(r.getId(), "Room Id");
			rooms.add(new JSONObject(appt.getJSONObject("room").toString())
				.put("id", r.getId()));
		}
		// private Room different owner
		{
			// should pre-exist
			List<Room> adminRooms = roomDao.getMyRooms(Long.valueOf(1L), null, null);
			rooms.add(new RoomDTO(adminRooms.get(0)).toJson());
		}
		// admin appointment room
		{
			UserDao userDao = getBean(UserDao.class);
			Appointment a = createAppointment(null, userDao.get(1L));
			rooms.add(new RoomDTO(a.getRoom()).toJson());
		}
		// private Group
		{
			Room r = new Room();
			r.setName("Unique self-descriptive name_3");
			r.setComment("Even more descriptive comment_3");
			r.setType(Room.Type.PRESENTATION);
			r.setIspublic(false);
			Group g = new Group().setName("TestCalendarServiceRoom#wrongRoom");
			getBean(GroupDao.class).update(g, null);
			r.addGroup(g);
			r.setCapacity(100);
			roomDao.update(r, null); // saving our new room
			assertNotNull(r.getId(), "Room Id");
			rooms.add(new JSONObject(appt.getJSONObject("room").toString())
				.put("id", r.getId())
				.put("capacity", 0)
				.put("hiddenElements", Stream.of(Room.RoomElement.values())
					.map(Room.RoomElement::name)
					.collect(Collector.of(JSONArray::new, JSONArray::put, JSONArray::put))));
		}
		return rooms;
	}

	@ParameterizedTest
	@MethodSource("wrongRoom")
	void testCreateWrongRoom(JSONObject room) throws Exception {
		JSONObject jsonAppt1 = createAppointment("SOAP event")
				.put("room", room);

		String sid1 = loginNewUser();

		Response resp = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid1)
				.form(new Form().param("appointment", jsonAppt1.toString()));

		assertNotEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should NOT be successful");
	}

	private static JSONArray get(BaseFileItem fi) {
		return get(new RoomFileDTO(new RoomFile(null, fi, 0)));
	}

	private static JSONArray get(RoomFileDTO dto) {
		return new JSONArray().put(dto.toJson());
	}

	private static List<JSONArray> wrongFiles() {
		List<JSONArray> files = new ArrayList<>();
		FileItemDao fileDao = getBean(FileItemDao.class);
		files.add(get(new RoomFileDTO())); // non-existent
		// admin file
		{
			FileItem fi = new FileItem();
			fi.setType(FileItem.Type.IMAGE);
			fi.setOwnerId(Long.valueOf(1L));
			fileDao.update(fi);
			files.add(get(fi));
		}
		// different room file
		{
			FileItem fi = new FileItem();
			fi.setType(FileItem.Type.VIDEO);
			fi.setRoomId(Long.valueOf(1L));
			fileDao.update(fi);
			files.add(get(fi));
		}
		// different group
		{
			FileItem fi = new FileItem();
			fi.setType(FileItem.Type.VIDEO);
			Group g = new Group().setName("TestCalendarServiceRoom#wrongFiles");
			getBean(GroupDao.class).update(g, null);
			fi.setGroupId(g.getId());
			fileDao.update(fi);
			files.add(get(fi));
		}
		return files;
	}

	@ParameterizedTest
	@MethodSource("wrongFiles")
	void testCreateWrongFile(JSONArray files) throws Exception {
		JSONObject jsonAppt1 = createAppointment("SOAP event");
		jsonAppt1.getJSONObject("room").put("files", files);

		String sid1 = loginNewUser();

		Response resp = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid1)
				.form(new Form().param("appointment", jsonAppt1.toString()));

		assertNotEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should NOT be successful");
	}

	private static Recording publicRecording() {
		RecordingDao recDao = getBean(RecordingDao.class);
		Recording fi = new Recording();
		fi.setType(Recording.Type.RECORDING);
		recDao.update(fi);
		return fi;
	}

	private static FileItem selfFile() {
		FileItem fi = new FileItem();
		fi.setType(FileItem.Type.IMAGE);
		fi.setOwnerId(goodFilesUser.getId());
		return getBean(FileItemDao.class).update(fi);
	}

	private static List<JSONArray> goodFiles() {
		List<JSONArray> files = new ArrayList<>();
		FileItemDao fileDao = getBean(FileItemDao.class);
		files.add(get(selfFile())); // self file
		// same group
		{
			FileItem fi = new FileItem();
			fi.setType(FileItem.Type.VIDEO);
			fi.setGroupId(Long.valueOf(1L));
			fileDao.update(fi);
			files.add(get(fi));
		}
		files.add(get(publicRecording())); // public recording
		return files;
	}

	@ParameterizedTest
	@MethodSource("goodFiles")
	void testCreateGoodFile(JSONArray files) throws Exception {
		JSONObject jsonAppt1 = createAppointment("SOAP event");
		jsonAppt1.getJSONObject("room").put("files", files);

		ServiceResult sr = login(goodFilesUser.getLogin(), createPass());

		Response resp = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sr.getMessage())
				.form(new Form().param("appointment", jsonAppt1.toString()));

		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
		AppointmentDTO dto = resp.readEntity(AppointmentDTO.class);
		assertNotNull(dto, "Valid DTO should be returned");
		assertNotNull(dto.getId(), "DTO id should be valid");
		assertEquals(1, dto.getRoom().getFiles().size(), "Amount of files");
		assertEquals(files.getJSONObject(0).getLong("fileId")
			, dto.getRoom().getFiles().getFirst().getFileId()
			, "File Id");
	}

	@Test
	void testOthersRoomFile() {
		Recording rec = publicRecording();
		RoomDao roomDao = getBean(RoomDao.class);
		Room r1 = new Room();
		r1.setName("TestCalendarServiceRoom#testOthersRoomFile");
		r1.getFiles().add(new RoomFile(null, rec, 0));
		r1 = roomDao.update(r1, null);
		assertNotNull(r1, "Room should be created");
		assertNotNull(r1.getId(), "Room Id");
		assertEquals(1, r1.getFiles().size(), "Room Files count");
		RoomFileDTO rfd = new RoomFileDTO(r1.getFiles().getFirst());

		JSONObject jsonAppt1 = createAppointment("SOAP event");

		ServiceResult sr = login(goodFilesUser.getLogin(), createPass());

		// create
		Response resp1 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sr.getMessage())
				.form(new Form().param("appointment", jsonAppt1.toString()));

		assertEquals(Response.Status.OK.getStatusCode(), resp1.getStatus(), "Call should be successful");
		AppointmentDTO dto1 = resp1.readEntity(AppointmentDTO.class);
		assertNotNull(dto1, "Valid DTO should be returned");
		assertNotNull(dto1.getId(), "DTO id should be valid");

		// update with files
		FileItem fi = selfFile();
		RoomFile rf1hacked = new RoomFile(r1.getId(), fi, 666);
		rf1hacked.setId(rfd.getId());
		dto1.getRoom().getFiles().add(new RoomFileDTO(rf1hacked));
		Response resp2 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sr.getMessage())
				.form(new Form().param("appointment", dto1.toJson().toString()));

		assertNotEquals(Response.Status.OK.getStatusCode(), resp2.getStatus(), "Call should NOT be successful");
	}

	@Test
	void testMapper1() {
		Recording rec = publicRecording();
		JSONObject jsonAppt1 = createAppointment("SOAP event");
		jsonAppt1.getJSONObject("room")
			.put("files", new JSONArray().put(new RoomFileDTO().setId(1L).setFileId(rec.getId()).setWbIdx(666).toJson()));
		AppointmentParamConverter conv = new AppointmentParamConverter();
		CalendarMapper mapper = getBean(CalendarMapper.class);
		AppointmentDTO dto = conv.fromString(jsonAppt1.toString());
		Exception e = assertThrows(RuntimeException.class, () -> {
			mapper.get(dto, goodFilesUser);
		});
		assertTrue(e.getMessage().contains("Weird RoomFile from different Room"), "Got message: " + e.getMessage());
	}

	@Test
	void testMapper2() {
		Recording rec = publicRecording();
		RoomDao roomDao = getBean(RoomDao.class);
		Room r1 = new Room();
		r1.setName("TestCalendarServiceRoom#testMapper");
		r1.getFiles().add(new RoomFile(null, rec, 666));
		r1 = roomDao.update(r1, null);

		JSONObject jsonAppt1 = createAppointment("SOAP event");
		jsonAppt1.put("room", new RoomDTO(r1).toJson());
		AppointmentParamConverter conv = new AppointmentParamConverter();
		Appointment app = getBean(CalendarMapper.class).get(conv.fromString(jsonAppt1.toString()), goodFilesUser);
		assertNotNull(app, "Appointment");
		assertNotNull(app.getRoom(), "Room");
		assertNotNull(app.getRoom().getFiles(), "Files");
		RoomFile rf = app.getRoom().getFiles().getFirst();
		assertEquals(r1.getFiles().getFirst().getId(), rf.getId(), "RoomFile: id");
		assertEquals(r1.getId(), rf.getRoomId(), "RoomFile: room id");
		assertEquals(rec.getId(), rf.getFile().getId(), "RoomFile: file id");
		assertEquals(666, rf.getWbIdx(), "RoomFile: WB idx");
	}

	@Test
	void testCreateExistingPublicRoom() throws Exception {
		final String roomName = "Unique self-descriptive name";
		final String roomDesc = "Even more descriptive comment";
		RoomDao roomDao = getBean(RoomDao.class);
		Room r = new Room();
		r.setName(roomName);
		r.setComment(roomDesc);
		r.setType(Room.Type.PRESENTATION);
		r.setIspublic(true);
		r.setCapacity(100);
		roomDao.update(r, null); // saving our new room
		assertNotNull(r.getId(), "Room Id");

		JSONObject jsonAppt1 = createAppointment("SOAP event");
		JSONObject jsonRoom = jsonAppt1.getJSONObject("room");
		jsonRoom.put("id", r.getId());
		jsonRoom.put("capacity", 0);
		jsonRoom.put("hiddenElements", Stream.of(Room.RoomElement.values())
				.map(Room.RoomElement::name)
				.collect(Collector.of(JSONArray::new, JSONArray::put, JSONArray::put)));
		String sid1 = loginNewUser();

		Response resp1 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid1)
				.form(new Form().param("appointment", jsonAppt1.toString()));

		assertNotNull(resp1, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp1.getStatus(), "Call should be successful");
		AppointmentDTO dto = resp1.readEntity(AppointmentDTO.class);
		assertNotNull(dto, "Valid DTO should be returned");
		assertNotNull(dto.getId(), "DTO id should be valid");

		Room r2 = roomDao.get(r.getId());
		assertEquals(roomName, r2.getName(), "Room name should be preserved");
	}

	@Test
	void testReuseAppointmentRoom() {
		User u1 = getUser(randomUUID().toString());
		String sid1 = loginUser(u1);

		User u2 = getUser(randomUUID().toString());
		String sid2 = loginUser(u2);

		JSONObject u1Appt = createAppointment("U1 event")
				.put("meetingMembers", new JSONArray()
						.put(new JSONObject()
								.put("userId", u2.getId())));
		Response resp1 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid1)
				.form(new Form().param("appointment", u1Appt.toString()));
		assertNotNull(resp1, "Valid AppointmentDTO should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp1.getStatus(), "Call should be successful");
		AppointmentDTO dto1 = resp1.readEntity(AppointmentDTO.class);
		assertNotNull(dto1, "Valid DTO should be returned");
		assertNotNull(dto1.getId(), "DTO id should be valid");
		assertNotNull(dto1.getRoom(), "Appointment should have a room");
		assertNotNull(dto1.getRoom().getId(), "Room Must have ID");

		JSONObject u2Appt = createAppointment("U2 event");
		JSONObject jsonRoom = u2Appt.getJSONObject("room");
		jsonRoom.put("id", dto1.getRoom().getId());

		Response resp2 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid2)
				.form(new Form().param("appointment", u2Appt.toString()));
		assertNotNull(resp2, "Valid AppointmentDTO should be returned");
		assertNotEquals(Response.Status.OK.getStatusCode(), resp2.getStatus(), "Call should be successful");
	}

	@Test
	void testCreateIntoExistingAppointmentRoom() throws Exception {
		User u1 = getUser(randomUUID().toString());
		String sid1 = loginUser(u1);

		JSONObject u1Appt = createAppointment("U1 event");
		Response resp1 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid1)
				.form(new Form().param("appointment", u1Appt.toString()));
		assertEquals(Response.Status.OK.getStatusCode(), resp1.getStatus(), "Call should be successful");
		AppointmentDTO dto1 = resp1.readEntity(AppointmentDTO.class);
		assertNotNull(dto1.getId(), "DTO id should be valid");
		Long roomId = dto1.getRoom().getId();
		assertNotNull(roomId, "Room should have ID");

		// appointment room is one-shot: a new appointment must not reuse it
		JSONObject u1Appt2 = createAppointment("U1 event 2");
		u1Appt2.getJSONObject("room").put("id", roomId);
		Response resp2 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid1)
				.form(new Form().param("appointment", u1Appt2.toString()));
		assertNotEquals(Response.Status.OK.getStatusCode(), resp2.getStatus(), "Creating into an existing appointment room should be rejected");
	}

	@Test
	void testInviteeCannotDeleteOwnerAppointment() throws Exception {
		User u1 = getUser(randomUUID().toString());
		String sid1 = loginUser(u1);
		User u2 = getUser(randomUUID().toString());
		String sid2 = loginUser(u2);

		JSONObject u1Appt = createAppointment("U1 event")
				.put("meetingMembers", new JSONArray()
						.put(new JSONObject().put("userId", u2.getId())));
		Response resp1 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid1)
				.form(new Form().param("appointment", u1Appt.toString()));
		assertEquals(Response.Status.OK.getStatusCode(), resp1.getStatus(), "Call should be successful");
		AppointmentDTO dto1 = resp1.readEntity(AppointmentDTO.class);
		assertNotNull(dto1.getId(), "DTO id should be valid");
		Long roomId = dto1.getRoom().getId();

		Response resp2 = getClient(getCalendarUrl())
				.path("/" + dto1.getId())
				.query("sid", sid2)
				.delete();
		assertNotEquals(Response.Status.OK.getStatusCode(), resp2.getStatus(), "Invitee must not delete the owner appointment");

		Appointment a = getBean(AppointmentDao.class).get(dto1.getId());
		assertNotNull(a, "Appointment should still exist");
		assertFalse(a.isDeleted(), "Appointment must not be deleted");
		assertFalse(getBean(RoomDao.class).get(roomId).isDeleted(), "Owner room must survive");
	}

	@Test
	void testInviteeGetByRoomDenied() throws Exception {
		User u1 = getUser(randomUUID().toString());
		String sid1 = loginUser(u1);
		User u2 = getUser(randomUUID().toString());
		String sid2 = loginUser(u2);

		JSONObject u1Appt = createAppointment("U1 event")
				.put("meetingMembers", new JSONArray()
						.put(new JSONObject().put("userId", u2.getId())));
		Response resp1 = getClient(getCalendarUrl())
				.path("/")
				.query("sid", sid1)
				.form(new Form().param("appointment", u1Appt.toString()));
		assertEquals(Response.Status.OK.getStatusCode(), resp1.getStatus(), "Call should be successful");
		AppointmentDTO dto1 = resp1.readEntity(AppointmentDTO.class);
		assertNotNull(dto1.getId(), "DTO id should be valid");

		AppointmentDTO own = getClient(getCalendarUrl())
				.path("/room/" + dto1.getRoom().getId())
				.query("sid", sid1)
				.get(AppointmentDTO.class);
		assertNotNull(own, "Owner should retrieve own appointment");
		assertEquals(dto1.getId(), own.getId(), "Owner appointment id");

		AppointmentDTO inv = getClient(getCalendarUrl())
				.path("/room/" + dto1.getRoom().getId())
				.query("sid", sid2)
				.get(AppointmentDTO.class);
		assertNull(inv, "Invitee must not retrieve the owner appointment by room id");
	}
}
