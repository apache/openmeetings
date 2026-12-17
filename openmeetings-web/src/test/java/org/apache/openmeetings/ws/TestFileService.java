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

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.UUID.randomUUID;
import static org.apache.openmeetings.web.AbstractOmServerTest.ADMIN_USERNAME;
import static org.apache.openmeetings.web.AbstractOmServerTest.UNIT_TEST_ARAB_EXT_TYPE;
import static org.apache.openmeetings.web.AbstractOmServerTest.USER_PASS;
import static org.apache.openmeetings.web.AbstractOmServerTest.createUser;
import static org.apache.openmeetings.web.AbstractOmServerTest.createPass;
import static org.apache.openmeetings.web.AbstractOmServerTest.getUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Collection;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

import org.apache.openmeetings.db.dao.file.FileItemDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.dao.user.GroupDao;
import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.dto.basic.ServiceResult;
import org.apache.openmeetings.db.dto.file.FileExplorerObject;
import org.apache.openmeetings.db.dto.file.FileItemDTO;
import org.apache.openmeetings.db.entity.file.BaseFileItem;
import org.apache.openmeetings.db.entity.file.FileItem;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.test.NonJenkinsTest;
import org.apache.wicket.util.encoding.UrlEncoder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import jakarta.ws.rs.core.Response;

class TestFileService extends AbstractWebServiceTest {

	@NonJenkinsTest
	void addFileTest() throws IOException {
		File img = null;
		try {
			img = Files.createTempFile("omtest", ".jpg").toFile();
			final Integer width = 150;
			final Integer height = 100;
			BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
			Graphics g = image.getGraphics();
			g.drawString("Hello World!!!", 10, 20);
			ImageIO.write(image, "jpg", img);
			CallResult<FileItemDTO> cr = createVerifiedFile(img, "test.txt", BaseFileItem.Type.PRESENTATION);
			assertEquals(BaseFileItem.Type.IMAGE, cr.getObj().getType(), "Type should be Image");
			assertEquals(width, cr.getObj().getWidth(), "Width should be determined");
			assertEquals(height, cr.getObj().getHeight(), "Height should be Image");
		} finally {
			if (img != null) {
				Files.deleteIfExists(img.toPath());
			}
		}
	}

	@Test
	void testGetRoom() {
		ServiceResult r = login();
		FileExplorerObject fo = getClient(getFileUrl())
				.path("/room/5")
				.query("sid", r.getMessage())
				.get(FileExplorerObject.class);
		assertNotNull(fo);
	}

	@Test
	void testGetExternal() {
		Group g = new Group();
		g.setExternal(true);
		g.setName(UNIT_TEST_ARAB_EXT_TYPE);
		g = getBean(GroupDao.class).update(g, null);
		User u = getUser(randomUUID().toString());
		u.addGroup(g);
		u = createUser(getBean(UserDao.class), u);

		FileItem f = new FileItem();
		f.setName("Arab external test");
		f.setType(BaseFileItem.Type.IMAGE);
		f.setInsertedBy(u.getId());
		getBean(FileItemDao.class).update(f);

		ServiceResult r = login();
		Collection<? extends FileItemDTO> list = getClient(getFileUrl())
				.path("/" + UrlEncoder.PATH_INSTANCE.encode(UNIT_TEST_ARAB_EXT_TYPE, UTF_8))
				.query("sid", r.getMessage())
				.getCollection(FileItemDTO.class);
		assertNotNull(list);
		assertFalse(list.isEmpty());
	}

	private static FileItem createFolder(String name, Consumer<FileItem> patcher, Long owner) {
		FileItem folder = new FileItem();
		folder.setName(name);
		folder.setType(BaseFileItem.Type.FOLDER);
		patcher.accept(folder);
		folder.setInsertedBy(owner);
		return folder;
	}

	private FileItem prepareGetParent(User admin, String prefix, Consumer<FileItem> patcher) {
		FileItemDao fileDao = getBean(FileItemDao.class);
		FileItem parent0 = createFolder(prefix + " Parent 0", patcher, admin.getId());
		fileDao.update(parent0);

		FileItem parent1 = createFolder(prefix + " Parent 1", patcher, admin.getId());
		parent1.setParentId(parent0.getId());
		fileDao.update(parent1);

		FileItem parent2 = createFolder(prefix + " Parent 2", patcher, admin.getId());
		parent2.setParentId(parent1.getId());
		fileDao.update(parent2);

		FileItem parent3 = createFolder(prefix + " Parent 3", patcher, admin.getId());
		parent3.setParentId(parent2.getId());
		fileDao.update(parent3);

		FileItem adminFolder = createFolder(prefix + " Folder", patcher, admin.getId());
		adminFolder.setParentId(parent3.getId());
		fileDao.update(adminFolder);

		FileItem adminFile = new FileItem();
		adminFile.setName(prefix + " File");
		adminFile.setType(BaseFileItem.Type.POLL_CHART);
		patcher.accept(adminFile);
		adminFile.setParentId(adminFolder.getId());
		adminFile.setInsertedBy(admin.getId());
		fileDao.update(adminFile);

		return adminFolder;
	}

	private void accessRoomByParentDenied(Long fldId, long roomId, String user, String pass) {
		ServiceResult r = login(user, pass);
		Response resp = getClient(getFileUrl())
				.path("/room/" + roomId + "/" + fldId)
				.query("sid", r.getMessage())
				.get();
		assertEquals(Response.Status.INTERNAL_SERVER_ERROR.getStatusCode(), resp.getStatus(), "Call should NOT be successful");
	}

	private void accessRoomByParentGranted(Long fldId, long roomId, String user, String pass) {
		ServiceResult r = login(user, pass);
		Collection<? extends FileItemDTO> list = getClient(getFileUrl())
				.path("/room/" + roomId + "/" + fldId)
				.query("sid", r.getMessage())
				.getCollection(FileItemDTO.class);
		assertNotNull(list);
		assertFalse(list.isEmpty());
	}

	private User newUser(UserDao userDao, String uuid, String grp) {
		Group g = new Group();
		g.setName(grp);
		getBean(GroupDao.class).update(g, null);
		User u = getUser(uuid);
		u.addGroup(g);
		return createUser(userDao, u);
	}

	private User userInGroup(Group g) {
		User u = getUser(randomUUID().toString());
		u.addGroup(g);
		return createUser(getBean(UserDao.class), u);
	}

	private User admin() {
		return getBean(UserDao.class).getByLogin(ADMIN_USERNAME, User.Type.USER, null);
	}

	private Room adminRestrictedRoom() {
		return getBean(RoomDao.class).getMyRooms(admin().getId(), "conference", "restricted").get(0);
	}

	@Test
	void testGetRoomByParentRoomDenied() {
		User u = newUser(getBean(UserDao.class), randomUUID().toString(), "group_testGetRoomByParentRoomDenied");
		accessRoomByParentDenied(-2L, adminRestrictedRoom().getId(), u.getLogin(), createPass());
	}

	@Test
	void testGetRoomByParentOwnerFolder() {
		User admin = admin();
		FileItem adminFolder = prepareGetParent(admin, "Admin", fi -> fi.setOwnerId(admin.getId()));
		User u = newUser(getBean(UserDao.class), randomUUID().toString(), "group_testGetRoomByParentOwner");
		accessRoomByParentDenied(adminFolder.getId(), 5, u.getLogin(), createPass());
		accessRoomByParentGranted(adminFolder.getId(), 5, ADMIN_USERNAME, USER_PASS);
	}

	@Test
	void testGetRoomByParentGroupFolder() {
		User u = newUser(getBean(UserDao.class), randomUUID().toString(), "group_testGetRoomByParentGroup");
		FileItem groupFolder = prepareGetParent(admin(), "Group", fi -> fi.setGroupId(u.getGroupUsers().getFirst().getGroup().getId()));
		accessRoomByParentDenied(groupFolder.getId(), 5, ADMIN_USERNAME, USER_PASS);
		accessRoomByParentGranted(groupFolder.getId(), 5, u.getLogin(), createPass());
	}

	@Test
	void testGetRoomByParentRoomFolder() {
		User u = newUser(getBean(UserDao.class), randomUUID().toString(), "group_testGetRoomByParentRoom");
		FileItem roomFolder = prepareGetParent(admin(), "Room5", fi -> fi.setRoomId(5L));
		accessRoomByParentDenied(roomFolder.getId(), 4, ADMIN_USERNAME, USER_PASS);
		accessRoomByParentGranted(roomFolder.getId(), 5, u.getLogin(), createPass());
	}

	@Test
	void testGetRoomByParent1() {
		UserDao userDao = getBean(UserDao.class);
		User admin = userDao.getByLogin(ADMIN_USERNAME, User.Type.USER, null);
		RoomDao roomDao = getBean(RoomDao.class);
		Room myRoom = roomDao.getMyRooms(admin.getId(), "conference", "restricted").get(0);
		FileItem roomFolder = prepareGetParent(admin, "Room" + myRoom.getId(), fi -> fi.setRoomId(myRoom.getId()));

		User u = newUser(userDao, randomUUID().toString(), "group_testGetRoomByParent");
		accessRoomByParentDenied(roomFolder.getId(), myRoom.getId(), u.getLogin(), createPass());
	}

	@Test
	void testGetRoomByParentRoomOwnerGranted() {
		Room myRoom = adminRestrictedRoom();
		FileItem roomFolder = prepareGetParent(admin(), "OwnerRoom" + myRoom.getId(), fi -> fi.setRoomId(myRoom.getId()));
		accessRoomByParentGranted(roomFolder.getId(), myRoom.getId(), ADMIN_USERNAME, USER_PASS);
		accessRoomByParentGranted(-2L, myRoom.getId(), ADMIN_USERNAME, USER_PASS);
	}

	@Test
	void testGetRoomByParentRoomGroupGranted() {
		User admin = admin();
		Group g = new Group();
		g.setName("group_testGetRoomByParentRoomGroup");
		getBean(GroupDao.class).update(g, null);
		Room room = new Room();
		room.setName("groupRoom_testGetRoomByParentRoomGroup");
		room.setType(Room.Type.CONFERENCE);
		room.setIspublic(false);
		room.setOwnerId(admin.getId());
		room.addGroup(g);
		getBean(RoomDao.class).update(room, admin.getId());

		User u = userInGroup(g);
		FileItem roomFolder = prepareGetParent(admin, "GroupRoom" + room.getId(), fi -> fi.setRoomId(room.getId()));
		accessRoomByParentGranted(roomFolder.getId(), room.getId(), u.getLogin(), createPass());
	}

	private enum FolderAccess {
		OWNER,
		GROUP;
	}

	@ParameterizedTest
	@EnumSource(FolderAccess.class)
	void testGetRoomByParentFolderVisibleButNoRoomAccess(FolderAccess access) {
		Room myRoom = adminRestrictedRoom();
		User u = newUser(getBean(UserDao.class), randomUUID().toString(), "group_testGetRoomByParentNoRoomAccess");
		FileItem folder = prepareGetParent(u, access.name() + myRoom.getId(), fi -> {
			if (FolderAccess.OWNER == access) {
				fi.setOwnerId(u.getId());
				fi.setRoomId(myRoom.getId());
			} else {
				fi.setGroupId(u.getGroupUsers().getFirst().getGroup().getId());
			}
		});
		accessRoomByParentDenied(folder.getId(), myRoom.getId(), u.getLogin(), createPass());
	}

	@Test
	void testGetRoomByParentOwnFiles() {
		Room myRoom = adminRestrictedRoom();
		User u = newUser(getBean(UserDao.class), randomUUID().toString(), "group_testGetRoomByParentOwnFiles");
		FileItem ownFile = createFolder("ownFile_" + randomUUID(), fi -> {
			fi.setType(BaseFileItem.Type.POLL_CHART);
			fi.setOwnerId(u.getId());
		}, u.getId());
		getBean(FileItemDao.class).update(ownFile);

		ServiceResult r = login(u.getLogin(), createPass());
		Collection<? extends FileItemDTO> list = getClient(getFileUrl())
				.path("/room/" + myRoom.getId() + "/" + String.valueOf(-1L))
				.query("sid", r.getMessage())
				.getCollection(FileItemDTO.class);
		assertTrue(list.stream().anyMatch(f -> ownFile.getName().equals(f.getName())), "Own file should be listed");
	}

	@Test
	void testGetRoomByParentNoRoomRightDenied() {
		Group g = new Group();
		g.setName("group_testGetRoomByParentNoRoomRight");
		g = getBean(GroupDao.class).update(g, null);
		User u = getUser(randomUUID().toString());
		u.addGroup(g);
		u.getRights().remove(User.Right.ROOM);
		createUser(getBean(UserDao.class), u);
		accessRoomByParentDenied(-1L, 5, u.getLogin(), createPass());
	}
}
