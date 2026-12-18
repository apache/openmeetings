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
package org.apache.openmeetings.web.db.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

import org.apache.openmeetings.web.AbstractOmServerTest;
import org.apache.openmeetings.db.dao.file.FileItemDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.dao.user.GroupDao;
import org.apache.openmeetings.db.entity.file.BaseFileItem;
import org.apache.openmeetings.db.entity.file.FileItem;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.util.OmFileHelper;
import org.junit.jupiter.api.Test;

import jakarta.inject.Inject;

class TestFileDao extends AbstractOmServerTest {
	@Inject
	protected FileItemDao fileDao;
	@Inject
	protected GroupDao groupDao;
	@Inject
	protected RoomDao roomDao;

	@Test
	void testExtType() {
		Group g = new Group();
		g.setExternal(true);
		g.setName(UNIT_TEST_ARAB_EXT_TYPE);
		g = groupDao.update(g, null);
		User u = getUser();
		u.addGroup(g);
		u = createUser(u);

		FileItem f = new FileItem();
		f.setName("Arab external test");
		f.setType(BaseFileItem.Type.IMAGE);
		f.setInsertedBy(u.getId());
		fileDao.update(f);

		List<FileItem> list1 = fileDao.getExternal(UNIT_TEST_ARAB_EXT_TYPE);
		assertNotNull(list1);
		assertFalse(list1.isEmpty());
	}

	private String newHash() {
		return "tfd" + Long.toHexString(RND.nextLong() & Long.MAX_VALUE);
	}

	private Room newRoom() {
		Room r = new Room();
		r.setName("tfd-room-" + RND.nextInt());
		r.setType(Room.Type.PRESENTATION);
		return roomDao.update(r, null);
	}

	private FileItem newFile(String name, BaseFileItem.Type type) {
		FileItem f = new FileItem();
		f.setName(name);
		f.setType(type);
		return fileDao.update(f);
	}

	private void writeUploadFile(String hash, int size) throws IOException {
		File f = new File(new File(OmFileHelper.getUploadFilesDir(), hash), hash + ".png");
		Files.createDirectories(f.getParentFile().toPath());
		Files.write(f.toPath(), new byte[size]);
	}

	@Test
	void testGetByOwnerRoomGroup() {
		User owner = createUser();
		User other = createUser();
		Room r = newRoom();
		Group g = new Group();
		g.setName("tfd-group-" + RND.nextInt());
		g = groupDao.update(g, null);

		FileItem personal = newFile("tfd-personal", BaseFileItem.Type.IMAGE);
		personal.setOwnerId(owner.getId());
		personal = fileDao.update(personal);
		FileItem personalId = personal;

		FileItem roomFile = newFile("tfd-roomfile", BaseFileItem.Type.VIDEO);
		roomFile.setRoomId(r.getId());
		roomFile = fileDao.update(roomFile);
		FileItem roomFileId = roomFile;

		FileItem groupFile = newFile("tfd-groupfile", BaseFileItem.Type.PRESENTATION);
		groupFile.setGroupId(g.getId());
		groupFile = fileDao.update(groupFile);
		FileItem groupFileId = groupFile;

		List<FileItem> byOwner = fileDao.getByOwner(owner.getId());
		assertTrue(byOwner.stream().anyMatch(f -> f.getId().equals(personalId.getId())));
		assertTrue(fileDao.getByOwner(other.getId()).isEmpty());

		List<FileItem> byRoom = fileDao.getByRoom(r.getId());
		assertTrue(byRoom.stream().anyMatch(f -> f.getId().equals(roomFileId.getId())));

		List<FileItem> byGroup = fileDao.getByGroup(g.getId());
		assertTrue(byGroup.stream().anyMatch(f -> f.getId().equals(groupFileId.getId())));
		// matching and non-matching type filters
		assertEquals(1, fileDao.getByGroup(g.getId(), List.of(BaseFileItem.Type.PRESENTATION)).size());
		assertTrue(fileDao.getByGroup(g.getId(), List.of(BaseFileItem.Type.VIDEO)).isEmpty());
		assertEquals(byGroup, fileDao.getByGroup(g.getId(), null));
	}

	@Test
	void testGetByParent() {
		Room r = newRoom();
		FileItem folder = newFile("tfd-folder", BaseFileItem.Type.FOLDER);
		folder.setRoomId(r.getId());
		folder = fileDao.update(folder);

		FileItem img = newFile("tfd-child-img", BaseFileItem.Type.IMAGE);
		FileItem vid = newFile("tfd-child-vid", BaseFileItem.Type.VIDEO);
		for (FileItem c : List.of(img, vid)) {
			c.setParentId(folder.getId());
			fileDao.update(c);
		}

		List<FileItem> all = fileDao.getByParent(folder.getId());
		assertEquals(2, all.size());
		assertEquals(1, fileDao.getByParent(folder.getId(), List.of(BaseFileItem.Type.IMAGE)).size());
		assertEquals(fileDao.getByParent(folder.getId()), fileDao.getByParent(folder.getId(), null));
		assertTrue(fileDao.getByParent(0L).isEmpty());
	}

	@Test
	void testGetById() {
		FileItem f = newFile("tfd-get-by-id", BaseFileItem.Type.IMAGE);
		FileItem got = fileDao.get(f.getId());
		assertNotNull(got);
		assertEquals(f.getId(), got.getId());
		assertNull(fileDao.get(0L));
		assertNull(fileDao.getBase(null));
		assertNull(fileDao.getBase(-1L));
		assertNotNull(fileDao.getAny(f.getId()));
	}

	@Test
	void testExternalLookupAndDelete() {
		FileItem f = newFile("tfd-external", BaseFileItem.Type.IMAGE);
		f.setExternalId("extid-" + RND.nextInt());
		f.setExternalType("TFD-EXT-TYPE");
		fileDao.update(f);

		assertEquals(f.getId(), fileDao.get(f.getExternalId(), "TFD-EXT-TYPE").getId());
		assertTrue(fileDao.getExternal("TFD-EXT-TYPE").stream().anyMatch(x -> x.getId().equals(f.getId())));
		assertNull(fileDao.get(f.getExternalId(), "OTHER-TYPE"));

		fileDao.delete(f.getExternalId(), "TFD-EXT-TYPE");
		assertNull(fileDao.get(f.getExternalId(), "TFD-EXT-TYPE"));
		// soft-deleted file must not be found by id either
		assertNull(fileDao.get(f.getId()));
	}

	@Test
	void testRename() {
		FileItem f = newFile("tfd-old-name", BaseFileItem.Type.IMAGE);
		assertEquals("tfd-new-name", fileDao.rename(f.getId(), "tfd-new-name").getName());
		assertNull(fileDao.rename(987654321L, "any"));
	}

	@Test
	void testMove() {
		User owner = createUser();
		Room r = newRoom();
		FileItem folder = newFile("tfd-move-folder", BaseFileItem.Type.FOLDER);
		folder.setRoomId(r.getId());
		folder = fileDao.update(folder);
		FileItem child = newFile("tfd-move-child", BaseFileItem.Type.IMAGE);
		child.setParentId(folder.getId());
		child = fileDao.update(child);

		// move folder to personal area, children follow
		folder = fileDao.move(folder.getId(), -1, owner.getId(), 0);
		assertNotNull(folder);
		assertEquals(owner.getId(), fileDao.get(folder.getId()).getOwnerId());
		assertNull(fileDao.get(folder.getId()).getRoomId());
		assertEquals(owner.getId(), fileDao.get(child.getId()).getOwnerId());
		assertNull(fileDao.get(child.getId()).getRoomId());

		// move folder to room, children follow
		folder = fileDao.move(folder.getId(), -2, 0, r.getId());
		assertNull(fileDao.get(folder.getId()).getOwnerId());
		assertEquals(r.getId(), fileDao.get(folder.getId()).getRoomId());
		assertEquals(r.getId(), fileDao.get(child.getId()).getRoomId());

		// move child under another folder
		FileItem target = newFile("tfd-move-target", BaseFileItem.Type.FOLDER);
		child = fileDao.move(child.getId(), target.getId(), 0, 0);
		assertEquals(target.getId(), child.getParentId());

		assertNull(fileDao.move(0, -1, owner.getId(), 0));
	}

	@Test
	void testGetAllRoomFiles() {
		Room r = newRoom();
		User owner = createUser();
		Group g = new Group();
		g.setName("tfd-allroom-group-" + RND.nextInt());
		g = groupDao.update(g, null);

		String unique = "tfd-allroom-" + RND.nextInt();
		FileItem roomFile = newFile(unique + "-room", BaseFileItem.Type.IMAGE);
		roomFile.setRoomId(r.getId());
		fileDao.update(roomFile);
		FileItem groupFile = newFile(unique + "-group", BaseFileItem.Type.IMAGE);
		groupFile.setRoomId(r.getId());
		groupFile.setGroupId(g.getId());
		fileDao.update(groupFile);
		FileItem personal = newFile(unique + "-personal", BaseFileItem.Type.IMAGE);
		personal.setOwnerId(owner.getId());
		fileDao.update(personal);

		// null-room files from other tests are included, so assert membership, not count
		final long roomFileId = roomFile.getId();
		final long groupFileId = groupFile.getId();
		final long personalId = personal.getId();
		List<BaseFileItem> all = fileDao.getAllRoomFiles(null, 0, 100, r.getId(), List.of(g));
		assertTrue(all.stream().anyMatch(x -> x.getId().equals(roomFileId)));
		assertTrue(all.stream().anyMatch(x -> x.getId().equals(groupFileId)));
		assertFalse(all.stream().anyMatch(x -> x.getId().equals(personalId)));
		List<BaseFileItem> found = fileDao.getAllRoomFiles(unique + "-room", 0, 100, r.getId(), List.of(g));
		assertEquals(1, found.size());
		assertTrue(fileDao.getAllRoomFiles("tfd-allroom-no-match", 0, 100, r.getId(), List.of(g)).isEmpty());
	}

	@Test
	void testGetByIds() {
		FileItem f1 = newFile("tfd-ids-1", BaseFileItem.Type.IMAGE);
		FileItem f2 = newFile("tfd-ids-2", BaseFileItem.Type.VIDEO);
		List<BaseFileItem> list = fileDao.get(List.of(String.valueOf(f1.getId()), String.valueOf(f2.getId())));
		assertEquals(2, list.size());
	}

	@Test
	void testSizes() throws IOException {
		User owner = createUser();
		Room r = newRoom();

		String h1 = newHash();
		writeUploadFile(h1, 1024);
		FileItem own = newFile("tfd-size-own", BaseFileItem.Type.IMAGE);
		own.setHash(h1);
		own.setOwnerId(owner.getId());
		fileDao.update(own);
		assertEquals(1024, fileDao.getOwnSize(owner.getId()));

		String h2 = newHash();
		writeUploadFile(h2, 512);
		FileItem roomImg = newFile("tfd-size-room", BaseFileItem.Type.IMAGE);
		roomImg.setHash(h2);
		roomImg.setRoomId(r.getId());
		fileDao.update(roomImg);
		assertEquals(512, fileDao.getRoomSize(r.getId()));

		// folder size sums its children, file without on-disk data adds nothing
		FileItem folder = newFile("tfd-size-folder", BaseFileItem.Type.FOLDER);
		folder.setRoomId(r.getId());
		folder = fileDao.update(folder);
		String h3 = newHash();
		writeUploadFile(h3, 256);
		FileItem child = newFile("tfd-size-child", BaseFileItem.Type.IMAGE);
		child.setHash(h3);
		child.setParentId(folder.getId());
		fileDao.update(child);
		assertEquals(512 + 256, fileDao.getRoomSize(r.getId()));
		assertEquals(256, fileDao.getSize(folder));

		FileItem noData = newFile("tfd-size-nodata", BaseFileItem.Type.IMAGE);
		noData.setHash(newHash());
		fileDao.update(noData);
		assertEquals(0, fileDao.getSize(noData));
	}

	@Test
	void testGetRoot() {
		FileItem root = newFile("tfd-root-0", BaseFileItem.Type.FOLDER);
		FileItem mid = newFile("tfd-root-1", BaseFileItem.Type.FOLDER);
		mid.setParentId(root.getId());
		mid = fileDao.update(mid);
		FileItem leaf = newFile("tfd-root-2", BaseFileItem.Type.IMAGE);
		leaf.setParentId(mid.getId());
		leaf = fileDao.update(leaf);

		assertEquals(root.getId(), fileDao.getRoot(leaf.getId()).getId());
		assertEquals(root.getId(), fileDao.getRoot(mid.getId()).getId());
		assertEquals(root.getId(), fileDao.getRoot(root.getId()).getId());
	}

	@Test
	void testExternalTypeInheritance() {
		FileItem folder = newFile("tfd-ext-folder", BaseFileItem.Type.FOLDER);
		folder.setExternalType("TFD-EXT-HERIT");
		folder = fileDao.update(folder);

		FileItem child = newFile("tfd-ext-child", BaseFileItem.Type.IMAGE);
		child.setParentId(folder.getId());
		child = fileDao.update(child);
		assertEquals("TFD-EXT-HERIT", fileDao.getBase(child.getId()).getExternalType());
	}

	@Test
	void testIsAllowedToUser() {
		User u = createUser();
		User other = createUser();
		Room r = newRoom();
		Group g = new Group();
		g.setName("tfd-allow-group-" + RND.nextInt());
		g = groupDao.update(g, null);
		User member = getUser();
		member.addGroup(g);
		member = createUser(member);

		FileItem personal = newFile("tfd-allow-personal", BaseFileItem.Type.IMAGE);
		personal.setOwnerId(u.getId());
		personal = fileDao.update(personal);
		FileItem roomFile = newFile("tfd-allow-room", BaseFileItem.Type.IMAGE);
		roomFile.setRoomId(r.getId());
		roomFile = fileDao.update(roomFile);
		FileItem groupFile = newFile("tfd-allow-group", BaseFileItem.Type.IMAGE);
		groupFile.setGroupId(g.getId());
		groupFile = fileDao.update(groupFile);

		assertFalse(fileDao.isAllowedToUser(null, r.getId(), u.getId()));
		assertTrue(fileDao.isAllowedToUser(personal, null, u.getId()));
		assertFalse(fileDao.isAllowedToUser(personal, null, other.getId()));
		assertTrue(fileDao.isAllowedToUser(roomFile, r.getId(), other.getId()));
		assertTrue(fileDao.isAllowedToUser(groupFile, null, member.getId()));
		assertFalse(fileDao.isAllowedToUser(groupFile, null, other.getId()));
	}
}
