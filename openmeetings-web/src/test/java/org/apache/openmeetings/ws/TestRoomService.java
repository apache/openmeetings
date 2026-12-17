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
import static org.apache.openmeetings.util.OmFileHelper.getDefaultProfilePicture;
import static org.apache.openmeetings.web.AbstractOmServerTest.ADMIN_USERNAME;
import static org.apache.openmeetings.web.AbstractOmServerTest.USER_PASS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Collection;
import java.util.List;

import jakarta.ws.rs.core.Response;

import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.dto.basic.ServiceResult;
import org.apache.openmeetings.db.dto.basic.ServiceResult.Type;
import org.apache.openmeetings.db.dto.file.FileItemDTO;
import org.apache.openmeetings.db.dto.room.InvitationDTO;
import org.apache.openmeetings.db.dto.room.RoomDTO;
import org.apache.openmeetings.db.dto.room.RoomFileDTO;
import org.apache.openmeetings.db.dto.user.UserDTO;
import org.apache.openmeetings.db.entity.file.BaseFileItem;
import org.apache.openmeetings.db.entity.room.Invitation.Valid;
import org.apache.openmeetings.db.entity.room.Room;
import org.junit.jupiter.api.Test;

class TestRoomService extends AbstractWebServiceTest {
	private static final long CAPACITY = 666L;

	@Test
	void testExternal() {
		ServiceResult sr = login();
		String extId = randomUUID().toString();
		Room.Type type = Room.Type.PRESENTATION;
		String name = "Unit Test Ext Room";
		String comment = "Unit Test Ext Room Comments";
		RoomDTO r = new RoomDTO();
		r.setType(type);
		r.setName(name);
		r.setComment(comment);
		r.setCapacity(CAPACITY);
		RoomDTO room = getClient(getRoomUrl()).path(String.format("/%s/%s/%s", type, UNIT_TEST_EXT_TYPE, extId))
				.query("sid", sr.getMessage())
				.query("room", r.toString())
				.get(RoomDTO.class);
		assertNotNull(room, "Valid room should be returned");
		assertEquals(extId, room.getExternalId(), "External ID of room should match");
		assertNotNull(room.getId(), "Room ID should be not empty");

		RoomDTO room1 = getClient(getRoomUrl()).path(String.format("/%s/%s/%s", Room.Type.PRESENTATION, UNIT_TEST_EXT_TYPE, extId))
				.query("sid", sr.getMessage())
				.get(RoomDTO.class);
		assertNotNull(room1, "Valid room should be returned");
		assertEquals(extId, room1.getExternalId(), "External ID of room should match");
		assertEquals(room.getId(), room1.getId(), "Same Room should be returned");
	}

	@Test
	void testCreate1() {
		String extId = randomUUID().toString();
		Room.Type type = Room.Type.PRESENTATION;
		String name = "Unit Test Ext Room1";
		String comment = "Unit Test Ext Room Comments1";
		RoomDTO r = new RoomDTO();
		r.setType(type);
		r.setName(name);
		r.setComment(comment);
		r.setCapacity(CAPACITY);
		r.setExternalType(UNIT_TEST_EXT_TYPE);
		r.setExternalId(extId);

		createAndValidate(r);
	}

	@Test
	void testCreate2() {
		Room.Type type = Room.Type.PRESENTATION;
		String name = "Unit Test Ext Room2";
		String comment = "Unit Test Ext Room Comments2";
		RoomDTO r = new RoomDTO();
		r.setType(type);
		r.setName(name);
		r.setComment(comment);
		r.setCapacity(CAPACITY);

		createAndValidate(r);
	}

	@Test
	void testCreateWithFiles1() {
		Room.Type type = Room.Type.PRESENTATION;
		String name = "Unit Test Ext Room3";
		String comment = "Unit Test Ext Room Comments3";
		RoomDTO r = new RoomDTO();
		r.setType(type);
		r.setName(name);
		r.setComment(comment);
		r.setCapacity(CAPACITY);
		RoomFileDTO rf = new RoomFileDTO();
		rf.setFileId(-666L); //not existent
		r.getFiles().add(rf);

		CallResult<RoomDTO> res = createAndValidate(r);
		assertTrue(res.getObj().getFiles().isEmpty(), "No room files should be added");
	}

	@Test
	void testCreateWithFiles2() throws IOException {
		//lets create real file
		CallResult<FileItemDTO> fileCall = createVerifiedFile(getDefaultProfilePicture(), "img.png", BaseFileItem.Type.IMAGE);

		Room.Type type = Room.Type.PRESENTATION;
		String name = "Unit Test Ext Room4";
		String comment = "Unit Test Ext Room Comments4";
		RoomDTO r = new RoomDTO();
		r.setType(type);
		r.setName(name);
		r.setComment(comment);
		r.setCapacity(CAPACITY);

		RoomFileDTO rf = new RoomFileDTO();
		rf.setFileId(fileCall.getObj().getId()); //not existent
		r.getFiles().add(rf);

		CallResult<RoomDTO> res = createAndValidate(fileCall.getSid(), r);
		assertFalse(res.getObj().getFiles().isEmpty(), "Room files should NOT be empty");
	}

	@Test
	void testHash() {
		List<Room> rooms = getBean(RoomDao.class).get(0,  100);
		assertFalse(rooms.isEmpty(), "Room list should not be empty");

		ServiceResult sr = login();
		ServiceResult res = getClient(getRoomUrl())
				.path("/hash")
				.query("sid", sr.getMessage())
				.query("invite", new InvitationDTO()
						.setFirstname("Mark")
						.setLastname("Steven")
						.setEmail("abc@gmail.com")
						.setPassword("Sys@123!")
						.setPasswordProtected(true)
						.setSubject("Health Meeting")
						.setRoomId(rooms.get(0).getId())
						.setMessage("Meeting")
						.setValid(Valid.PERIOD)
						.setValidFrom("2018-03-19 02:25:12")
						.setValidTo("2018-04-20 02:25:12")
						.toString())
				.post("", ServiceResult.class);
		assertEquals(Type.SUCCESS.name(), res.getType(), "Login should be successful");
	}

	@Test
	void deleteTest() {
		CallResult<RoomDTO> room = createRoom("Room WS Delete");

		ServiceResult sr = login();
		Response resp = getClient(getRoomUrl())
				.path("/" + room.getObj().getId())
				.query("sid", sr.getMessage()).delete();
		ServiceResult res = resp.readEntity(ServiceResult.class);
		assertEquals(Type.SUCCESS.name(), res.getType(), "OM call should be successful");
		assertEquals("Deleted", res.getMessage(), "Room should be deleted");
		assertNull(getBean(RoomDao.class).get(room.getObj().getId()), "Room should be deleted");

		// room does not exist
		resp = getClient(getRoomUrl())
				.path("/9999999")
				.query("sid", sr.getMessage()).delete();
		res = resp.readEntity(ServiceResult.class);
		assertEquals(Type.SUCCESS.name(), res.getType(), "OM call should be successful");
		assertEquals("Not found", res.getMessage(), "Room should NOT be found");
	}

	@Test
	void countTest() {
		CallResult<RoomDTO> room = createRoom("Room WS Count");
		ServiceResult sr = login();
		ServiceResult res = getClient(getRoomUrl())
				.path("/count/" + room.getObj().getId())
				.query("sid", sr.getMessage()).get(ServiceResult.class);
		assertEquals(Type.SUCCESS.name(), res.getType(), "OM call should be successful");
		assertEquals("0", res.getMessage(), "No user should be streaming in the room");
	}

	@Test
	void usersTest() {
		CallResult<RoomDTO> room = createRoom("Room WS Users");
		ServiceResult sr = login();
		Collection<? extends UserDTO> users = getClient(getRoomUrl())
				.path("/users/" + room.getObj().getId())
				.query("sid", sr.getMessage()).getCollection(UserDTO.class);
		assertNotNull(users, "Collection should be not null");
		assertTrue(users.isEmpty(), "No user should be in the room");
	}

	@Test
	void getPublicTest() {
		List<Room> publicRooms = getBean(RoomDao.class).getPublicRooms();
		assertFalse(publicRooms.isEmpty(), "Public rooms should exist in test data");
		Room publicRoom = publicRooms.get(0);

		ServiceResult sr = login(ADMIN_USERNAME, USER_PASS);
		Collection<? extends RoomDTO> rooms = getClient(getRoomUrl())
				.path("/public/" + publicRoom.getType())
				.query("sid", sr.getMessage()).getCollection(RoomDTO.class);
		assertNotNull(rooms, "Collection should be not null");
		assertFalse(rooms.isEmpty(), "Public rooms should NOT be empty");
		assertTrue(rooms.stream().anyMatch(r -> publicRoom.getId().equals(r.getId())), "Public room should be returned");
	}

	@Test
	void getPublicBogusTest() {
		// bogus type throws outside of the call and results in a server error without entity
		ServiceResult sr = login(ADMIN_USERNAME, USER_PASS);
		Response resp = getClient(getRoomUrl())
						.path("/public/bogus")
						.query("sid", sr.getMessage())
						.get();
		assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), resp.getStatus(), "Call should NOT be successful");
	}

	@Test
	void openCloseTest() {
		CallResult<RoomDTO> room = createRoom("Room WS Open Close");
		ServiceResult sr = login();

		ServiceResult res = getClient(getRoomUrl())
				.path("/open/" + room.getObj().getId())
				.query("sid", sr.getMessage()).get(ServiceResult.class);
		assertEquals(Type.SUCCESS.name(), res.getType(), "OM call should be successful");
		assertFalse(getBean(RoomDao.class).get(room.getObj().getId()).isClosed(), "Room should be open");

		res = getClient(getRoomUrl())
				.path("/close/" + room.getObj().getId())
				.query("sid", sr.getMessage()).get(ServiceResult.class);
		assertEquals(Type.SUCCESS.name(), res.getType(), "OM call should be successful");
		assertTrue(getBean(RoomDao.class).get(room.getObj().getId()).isClosed(), "Room should be closed");
	}

	@Test
	void kickTest() {
		CallResult<RoomDTO> room = createRoom("Room WS Kick");
		ServiceResult sr = login();

		// result depends on the websocket connection manager state, so only the type is checked
		ServiceResult res = getClient(getRoomUrl())
				.path("/kick/" + room.getObj().getId())
				.query("sid", sr.getMessage()).get(ServiceResult.class);
		assertEquals(Type.SUCCESS.name(), res.getType(), "OM call should be successful");

		res = getClient(getRoomUrl())
				.path(String.format("/kick/%s/%s/%s", room.getObj().getId(), UNIT_TEST_EXT_TYPE, randomUUID()))
				.query("sid", sr.getMessage()).get(ServiceResult.class);
		assertEquals(Type.SUCCESS.name(), res.getType(), "OM call should be successful");
		assertEquals("Not kicked", res.getMessage(), "No user should be kicked");
	}

	private static CallResult<RoomDTO> createRoom(String name) {
		RoomDTO r = new RoomDTO();
		r.setType(Room.Type.PRESENTATION);
		r.setName(name);
		return createAndValidate(r);
	}
}
