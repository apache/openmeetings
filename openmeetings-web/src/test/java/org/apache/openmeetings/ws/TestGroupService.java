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
import static org.apache.openmeetings.web.AbstractOmServerTest.ADMIN_USERNAME;
import static org.apache.openmeetings.web.AbstractOmServerTest.USER_PASS;
import static org.apache.openmeetings.web.AbstractOmServerTest.createUser;
import static org.apache.openmeetings.web.AbstractOmServerTest.getUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collection;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.core.Response;

import org.apache.openmeetings.db.dao.user.GroupUserDao;
import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.dto.basic.ServiceResult;
import org.apache.openmeetings.db.dto.basic.ServiceResult.Type;
import org.apache.openmeetings.db.dto.room.RoomDTO;
import org.apache.openmeetings.db.dto.user.GroupDTO;
import org.apache.openmeetings.db.dto.user.UserSearchResult;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.User;
import org.junit.jupiter.api.Test;

class TestGroupService extends AbstractWebServiceTest {
	public static final String GROUP_SERVICE_MOUNT = "group";

	@Test
	void list() {
		ServiceResult r = login();
		Collection<? extends GroupDTO> groups = getClient(getGroupUrl())
				.path("/")
				.query("sid", r.getMessage()).getCollection(GroupDTO.class);
		assertNotNull(groups, "Collection should be not null");
		assertFalse(groups.isEmpty(), "Collection should be not empty");
	}

	@Test
	void putTest() {
		ServiceResult r = login();
		Response resp = getClient(getGroupUrl())
				.path("/")
				.query("sid", r.getMessage()).put("");
		assertEquals(Response.Status.METHOD_NOT_ALLOWED.getStatusCode(), resp.getStatus(), "Call should NOT be successful");
	}

	private static Long createGroup(String sid, String name) {
		Response resp = getClient(getGroupUrl())
				.path("/")
				.query("sid", sid).query("name", name).post("");
		assertNotNull(resp, "Valid ServiceResult should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
		ServiceResult r1 = resp.readEntity(ServiceResult.class);
		assertEquals(Type.SUCCESS.name(), r1.getType(), "OM Call should be successful");
		return Long.valueOf(r1.getMessage());
	}

	@Test
	void addRemoveTest() {
		ServiceResult r = login(ADMIN_USERNAME, USER_PASS);
		Long groupId = createGroup(r.getMessage(), "Test Group");
		//delete group created
		{
			Response resp = getClient(getGroupUrl())
					.path("/" + groupId)
					.query("sid", r.getMessage()).delete();
			assertNotNull(resp, "Valid ServiceResult should be returned");
			assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
			ServiceResult r1 = resp.readEntity(ServiceResult.class);
			assertEquals(Type.SUCCESS.name(), r1.getType(), "OM Call should be successful");
		}
	}

	@Test
	void addRoomErrTest() {
		ServiceResult sr = login();
		RoomDTO rdto = new RoomDTO();
		rdto.setName("Group WS Room");
		String msg = sr.getMessage();
		assertThrows(BadRequestException.class, () -> create(msg, rdto));
	}

	@Test
	void addRoomTest() {
		//create new group
		ServiceResult sr = login();
		Long groupId = createGroup(sr.getMessage(), "Group WS");
		RoomDTO rdto = new RoomDTO();
		rdto.setType(Room.Type.PRESENTATION);
		rdto.setName("Group WS Room");
		CallResult<RoomDTO> room = createAndValidate(sr.getMessage(), rdto);

		Response resp = getClient(getGroupUrl())
				.path(String.format("/%s/rooms/add/%s", groupId, room.getObj().getId()))
				.query("sid", sr.getMessage()).query("name", "Test Group").post("");
		assertNotNull(resp, "Valid ServiceResult should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
		ServiceResult sr1 = resp.readEntity(ServiceResult.class);
		assertEquals(Type.SUCCESS.name(), sr1.getType(), "OM Call should be successful");
	}

	@Test
	void addUserTest() {
		ServiceResult r = login(ADMIN_USERNAME, USER_PASS);
		Long groupId = createGroup(r.getMessage(), "Group WS AddUser");
		User u = createUser(getBean(UserDao.class), getUser(randomUUID().toString()));

		addUser(groupId, r.getMessage(), u.getId());
		assertTrue(getBean(GroupUserDao.class).isUserInGroup(groupId, u.getId()), "User should be in the group");

		// already in the group
		addUser(groupId, r.getMessage(), u.getId());
		assertTrue(getBean(GroupUserDao.class).isUserInGroup(groupId, u.getId()), "User should be in the group");
	}

	@Test
	void removeUserTest() {
		ServiceResult r = login(ADMIN_USERNAME, USER_PASS);
		Long groupId = createGroup(r.getMessage(), "Group WS RemoveUser");
		User u = createUser(getBean(UserDao.class), getUser(randomUUID().toString()));
		addUser(groupId, r.getMessage(), u.getId());

		removeUser(groupId, r.getMessage(), u.getId());
		assertFalse(getBean(GroupUserDao.class).isUserInGroup(groupId, u.getId()), "User should NOT be in the group");

		// not in the group
		removeUser(groupId, r.getMessage(), u.getId());
		assertFalse(getBean(GroupUserDao.class).isUserInGroup(groupId, u.getId()), "User should NOT be in the group");
	}

	@Test
	void getUsersTest() {
		ServiceResult r = login(ADMIN_USERNAME, USER_PASS);
		Long groupId = createGroup(r.getMessage(), "Group WS GetUsers");
		User u1 = createUser(getBean(UserDao.class), getUser(randomUUID().toString()));
		User u2 = createUser(getBean(UserDao.class), getUser(randomUUID().toString()));
		addUser(groupId, r.getMessage(), u1.getId());
		addUser(groupId, r.getMessage(), u2.getId());

		UserSearchResult res = getGroupUsers(groupId, r.getMessage(), "id");
		assertEquals(2L, res.getRecords(), "Records should match");
		assertEquals(2, res.getResult().size(), "Result should contain both users");
		assertTrue(res.getResult().stream().anyMatch(d -> u1.getId().equals(d.getId())), "First user should be returned");
		assertTrue(res.getResult().stream().anyMatch(d -> u2.getId().equals(d.getId())), "Second user should be returned");

		// not an alphanumeric orderby should fallback to id
		res = getGroupUsers(groupId, r.getMessage(), "id!name");
		assertEquals(2L, res.getRecords(), "Records should match");
	}

	@Test
	void addRoomNotAddedTest() {
		ServiceResult r = login(ADMIN_USERNAME, USER_PASS);
		Long groupId = createGroup(r.getMessage(), "Group WS Room Err");
		RoomDTO rdto = new RoomDTO();
		rdto.setType(Room.Type.PRESENTATION);
		rdto.setName("Group WS Room Err");
		CallResult<RoomDTO> room = createAndValidate(r.getMessage(), rdto);

		Response resp = postAddRoom(groupId, r.getMessage(), room.getObj().getId());
		assertEquals(Type.SUCCESS.name(), resp.readEntity(ServiceResult.class).getType(), "OM call should be successful");

		// already on the room
		resp = postAddRoom(groupId, r.getMessage(), room.getObj().getId());
		assertEquals(Type.ERROR.name(), resp.readEntity(ServiceResult.class).getType(), "OM call should NOT be successful");

		// room does not exist
		resp = postAddRoom(groupId, r.getMessage(), 9999999L);
		assertEquals(Type.ERROR.name(), resp.readEntity(ServiceResult.class).getType(), "OM call should NOT be successful");
	}

	private static void addUser(Long groupId, String sid, Long userId) {
		Response resp = getClient(getGroupUrl())
				.path(String.format("/%s/users/%s", groupId, userId))
				.query("sid", sid).post("");
		assertNotNull(resp, "Valid ServiceResult should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
		assertEquals(Type.SUCCESS.name(), resp.readEntity(ServiceResult.class).getType(), "OM call should be successful");
	}

	private static void removeUser(Long groupId, String sid, Long userId) {
		Response resp = getClient(getGroupUrl())
				.path(String.format("/%s/users/%s", groupId, userId))
				.query("sid", sid).delete();
		assertNotNull(resp, "Valid ServiceResult should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
		assertEquals(Type.SUCCESS.name(), resp.readEntity(ServiceResult.class).getType(), "OM call should be successful");
	}

	private static UserSearchResult getGroupUsers(Long groupId, String sid, String orderby) {
		Response resp = getClient(getGroupUrl())
				.path("/users/" + groupId)
				.query("sid", sid).query("start", "0").query("max", "10")
				.query("orderby", orderby).query("asc", "true").get();
		assertNotNull(resp, "Valid UserSearchResult should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
		return resp.readEntity(UserSearchResult.class);
	}

	private static Response postAddRoom(Long groupId, String sid, Long roomId) {
		Response resp = getClient(getGroupUrl())
				.path(String.format("/%s/rooms/add/%s", groupId, roomId))
				.query("sid", sid).post("");
		assertNotNull(resp, "Valid ServiceResult should be returned");
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Call should be successful");
		return resp;
	}

	protected static String getGroupUrl() {
		return getServiceUrl(GROUP_SERVICE_MOUNT);
	}
}
