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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collector;
import java.util.stream.Stream;

import org.apache.openmeetings.db.dao.file.FileItemDao;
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
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.room.RoomFile;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.User;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.openjson.JSONArray;
import com.github.openjson.JSONObject;

import jakarta.ws.rs.core.Form;
import jakarta.ws.rs.core.Response;

class TestCalendarServiceRoom extends BaseCalendarServiceTest {
	private static User goodFilesUser = null;

	@BeforeAll
	static void setupAll() throws Exception {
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

	private static List<JSONArray> goodFiles() {
		List<JSONArray> files = new ArrayList<>();
		FileItemDao fileDao = getBean(FileItemDao.class);
		// self file
		{
			FileItem fi = new FileItem();
			fi.setType(FileItem.Type.IMAGE);
			fi.setOwnerId(goodFilesUser.getId());
			fileDao.update(fi);
			files.add(get(fi));
		}
		// same group
		{
			FileItem fi = new FileItem();
			fi.setType(FileItem.Type.VIDEO);
			fi.setGroupId(Long.valueOf(1L));
			fileDao.update(fi);
			files.add(get(fi));
		}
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

		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should NOT be successful");
		AppointmentDTO dto = resp.readEntity(AppointmentDTO.class);
		assertNotNull(dto, "Valid DTO should be returned");
		assertNotNull(dto.getId(), "DTO id should be valid");
		assertEquals(1, dto.getRoom().getFiles().size(), "Amount of files");
		assertEquals(files.getJSONObject(0).getLong("fileId")
			, dto.getRoom().getFiles().getFirst().getFileId()
			, "File Id");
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

}
