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
package org.apache.openmeetings.web.pages.admin;

import static java.util.UUID.randomUUID;
import static org.apache.openmeetings.web.util.OmUrlFragment.TYPE_EXTRA;
import static org.apache.openmeetings.web.util.OmUrlFragment.TYPE_ROOM;
import static org.apache.openmeetings.web.util.OmUrlFragment.TYPE_USER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

import org.apache.openmeetings.db.dao.file.FileItemDao;
import org.apache.openmeetings.db.dao.room.ExtraMenuDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.entity.file.BaseFileItem;
import org.apache.openmeetings.db.entity.file.FileItem;
import org.apache.openmeetings.db.entity.room.ExtraMenu;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.room.RoomGroup;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.GroupUser;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.util.OmException;
import org.apache.openmeetings.web.AbstractWicketTesterTest;
import org.apache.openmeetings.web.admin.extra.ExtraPanel;
import org.apache.openmeetings.web.admin.rooms.RoomsPanel;
import org.apache.openmeetings.web.admin.users.UsersPanel;
import org.apache.openmeetings.web.util.OmSelect2MultiChoice;
import org.apache.openmeetings.web.util.OmUrlFragment.AreaKeys;
import org.apache.wicket.ajax.AjaxEventBehavior;
import org.apache.wicket.behavior.AbstractAjaxBehavior;
import org.apache.wicket.feedback.FeedbackMessage;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.FormComponent;
import org.apache.wicket.markup.repeater.Item;
import org.apache.wicket.markup.repeater.data.DataView;
import org.apache.wicket.protocol.ws.WebSocketAwareResourceIsolationRequestCycleListener;
import org.apache.wicket.request.cycle.IRequestCycleListener;
import org.apache.wicket.request.cycle.RequestCycleListenerCollection;
import org.apache.wicket.util.string.StringValue;
import org.apache.wicket.util.tester.FormTester;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.wicketstuff.select2.Settings;

import jakarta.inject.Inject;

class TestAdminUser extends AbstractWicketTesterTest {
	private static final String PATH_FORM = "form";
	@Inject
	private RoomDao roomDao;
	@Inject
	private FileItemDao fileDao;
	@Inject
	private ExtraMenuDao extraMenuDao;

	@BeforeEach
	void cleanListeners() throws Exception {
		RequestCycleListenerCollection listeners = tester.getApplication().getRequestCycleListeners();
		for (Iterator<IRequestCycleListener> iter = listeners.iterator(); iter.hasNext();) {
			IRequestCycleListener l = iter.next();
			if (l instanceof WebSocketAwareResourceIsolationRequestCycleListener) {
				listeners.remove(l);
				break;
			}
		}
	}

	@SuppressWarnings("unchecked")
	private Item<User> findUser(UsersPanel panel, String login) {
		DataView<User> userList = (DataView<User>)panel.get("listContainer:userList");
		return userList.streamChildren()
			.filter(Item.class::isInstance)
			.map(Item.class::cast)
			.filter(i -> login.equals(((User)i.getModelObject()).getLogin()))
			.findFirst().orElse(null);
	}

	private void testCreateUser(Long grpId, Consumer<String> checkCreated) throws OmException {
		testArea(GROUP_ADMIN_USERNAME, p -> {
			tester.getRequest().setParameter(AreaKeys.ADMIN.zone(), TYPE_USER);
			tester.executeBehavior(p.getBehaviors(AbstractAjaxBehavior.class).getFirst());
			tester.assertComponent(PATH_CHILD, UsersPanel.class);

			UsersPanel panel = (UsersPanel)p.get(PATH_CHILD);

			// open admin
			Item<User> adminItem = findUser(panel, ADMIN_USERNAME);
			assertNotNull(adminItem, "Admin should be in the list");
			User admin = adminItem.getModelObject();
			assertTrue(admin.getRights().contains(User.Right.ADMIN), "Admin user should have proper rights");
			tester.executeBehavior(adminItem.getBehaviors(AjaxEventBehavior.class).getFirst());
			@SuppressWarnings("unchecked")
			Form<User> form = (Form<User>)panel.get(PATH_FORM);
			assertEquals(admin.getId(), form.getModelObject().getId(), "Form was correctly updated");

			final String prefix = "TestAdminUser_testCreateUser";
			final String login = prefix + randomUUID();

			// open new
			tester.executeBehavior(panel.get(PATH_FORM + ":buttons:btn-new").getBehaviors(AjaxEventBehavior.class).getFirst());

			FormTester userTester = tester.newFormTester(PATH_CHILD + ":" + PATH_FORM);
			userTester.setValue("adminForm:login", login);
			userTester.setValue("adminForm:password", USER_PASS);
			userTester.setValue("adminForm:general:address.email", login + "@local");
			@SuppressWarnings("unchecked")
			FormComponent<GroupUser> groups = (FormComponent<GroupUser>)panel.get(PATH_FORM + ":adminForm:general:groupUsers");
			tester.getRequest()
				.getPostParameters()
				.setParameterValues(groups.getInputName(), List.of(StringValue.valueOf(grpId)));
			@SuppressWarnings("unchecked")
			FormComponent<User.Right> rights = (FormComponent<User.Right>)panel.get(PATH_FORM + ":adminForm:rights");
			tester.getRequest()
				.getPostParameters()
				.setParameterValues(rights.getInputName(), List.of(
					StringValue.valueOf(User.Right.DASHBOARD.name())
					, StringValue.valueOf(User.Right.LOGIN.name())
					, StringValue.valueOf(User.Right.ROOM.name())
					, StringValue.valueOf(User.Right.ADMIN.name())
					, StringValue.valueOf(User.Right.SOAP.name())
					));
			userTester.submit("buttons:btn-save");
			checkCreated.accept(login);
		});
	}

	@Test
	void groupAdminCreateUserWrongGroup() throws OmException {
		Group grp2 = new Group();
		grp2.setName("TestAdminUser_groupAdminCreateUserWrongGroupGrp" + randomUUID());
		groupDao.update(grp2, null);
		assertNotNull(grp2.getId(), "New group ID");

		testCreateUser(grp2.getId(), login -> {
			assertEquals(1, tester.getMessages(FeedbackMessage.ERROR).size(), "Expected exactly one error");
		});
	}

	@Test
	void groupAdminCreateUser() throws OmException {
		User grpAdmin = userDao.getByLogin(GROUP_ADMIN_USERNAME, User.Type.USER, null);
		Group grp = grpAdmin.getGroupUsers().getFirst().getGroup();

		testCreateUser(grp.getId(), login -> {
			tester.assertNoErrorMessage();

			User created = userDao.getByLogin(login, User.Type.USER, null);
			assertNotNull(created);
			assertEquals(1, created.getGroupUsers().size(), "Groups");
			assertEquals(3, created.getRights().size(), "Rights");
		});
	}

	@Test
	void groupAdminEditGroupAdmin() throws Exception {
		final String prefix = "TestAdminUser_groupAdminEditGroupAdmin";
		Group grp2 = new Group();
		grp2.setName(prefix + "Grp" + randomUUID());
		groupDao.update(grp2, null);

		User admin2 = createUser();
		admin2.addGroup(groupDao.get(GROUP));
		GroupUser gu = new GroupUser(grp2, admin2);
		gu.setModerator(true);
		admin2.getGroupUsers().add(gu);
		userDao.update(admin2, null);

		testArea(GROUP_ADMIN_USERNAME, p -> {
			tester.getRequest().setParameter(AreaKeys.ADMIN.zone(), TYPE_USER);
			tester.executeBehavior(p.getBehaviors(AbstractAjaxBehavior.class).getFirst());
			tester.assertComponent(PATH_CHILD, UsersPanel.class);

			UsersPanel panel = (UsersPanel)p.get(PATH_CHILD);

			// open admin2
			Item<User> adminItem = findUser(panel, admin2.getLogin());
			assertNotNull(adminItem, "Admin2 should be in the list");
			User admin = adminItem.getModelObject();
			assertFalse(admin.getRights().contains(User.Right.ADMIN), "Admin2 should NOT be admin user");
			tester.executeBehavior(adminItem.getBehaviors(AjaxEventBehavior.class).getFirst());
			@SuppressWarnings("unchecked")
			Form<User> form = (Form<User>)panel.get(PATH_FORM);
			assertEquals(admin.getId(), form.getModelObject().getId(), "Form was correctly updated");
			assertFalse(form.get("adminForm").isEnabled(), "Form must be disabled");
		});
	}

	private void testCreateRoom(Long grpId, Consumer<String> checkCreated) throws OmException {
		testArea(GROUP_ADMIN_USERNAME, p -> {
			tester.getRequest().setParameter(AreaKeys.ADMIN.zone(), TYPE_ROOM);
			tester.executeBehavior(p.getBehaviors(AbstractAjaxBehavior.class).getFirst());
			tester.assertComponent(PATH_CHILD, RoomsPanel.class);

			RoomsPanel panel = (RoomsPanel)p.get(PATH_CHILD);

			{
				@SuppressWarnings("unchecked")
				OmSelect2MultiChoice<RoomGroup> groups = (OmSelect2MultiChoice<RoomGroup>)panel.get(PATH_FORM + ":groups");
				tester.getRequest().setParameter(Settings.DEFAULT_QUERY_PARAM, "");
				tester.executeListener(groups);
			}

			final String roomName = "TestAdminUser_testCreateRoom" + randomUUID();
			// test create
			FormTester roomTester = tester.newFormTester(PATH_CHILD + ":" + PATH_FORM);
			roomTester.setValue("name", roomName);
			@SuppressWarnings("unchecked")
			OmSelect2MultiChoice<RoomGroup> groups = (OmSelect2MultiChoice<RoomGroup>)panel.get(PATH_FORM + ":groups");
			tester.getRequest()
				.getPostParameters()
				.setParameterValues(groups.getInputName(), List.of(StringValue.valueOf(grpId)));

			FileItem fi = new FileItem();
			fi.setType(FileItem.Type.IMAGE);
			fi.setOwnerId(userDao.getByLogin(ADMIN_USERNAME, User.Type.USER, null).getId());
			fi = fileDao.update(fi);
			assertNotNull(fi.getId(), "FileItem should be created");

			@SuppressWarnings("unchecked")
			FormComponent<BaseFileItem> files = (FormComponent<BaseFileItem>)panel.get(PATH_FORM + ":filesForm:files2add");
			tester.getRequest()
				.getPostParameters()
				.setParameterValues(files.getInputName(), List.of(StringValue.valueOf(fi.getId())));
			tester.executeBehavior(panel.get(PATH_FORM + ":filesForm:addFiles").getBehaviors(AjaxEventBehavior.class).getFirst());
			roomTester.submit("buttons:btn-save");

			checkCreated.accept(roomName);
		});
	}

	@Test
	void groupAdminCreateRoomWrongGroup() throws OmException {
		Group grp2 = new Group();
		grp2.setName("TestAdminUser_groupAdminCreateRoomWrongGroupGrp" + randomUUID());
		groupDao.update(grp2, null);
		assertNotNull(grp2.getId(), "New group ID");

		testCreateRoom(grp2.getId(), roomName -> {
			assertEquals(1, tester.getMessages(FeedbackMessage.ERROR).size(), "Expected exactly one error");
		});
	}

	@Test
	void groupAdminCreateRoom() throws OmException {
		User grpAdmin = userDao.getByLogin(GROUP_ADMIN_USERNAME, User.Type.USER, null);
		Group grp = grpAdmin.getGroupUsers().getFirst().getGroup();

		testCreateRoom(grp.getId(), roomName -> {
			tester.assertNoErrorMessage();

			List<Room> rooms = roomDao.adminGet(roomName, 0, 1, null);
			assertEquals(1, rooms.size(), "The room should be created");
			assertNull(rooms.getFirst().getFiles(), "There should be no files");
		});
	}

	private void testCreateExtraMenu(Long grpId, Consumer<String> checkCreated) throws OmException {
		testArea(GROUP_ADMIN_USERNAME, p -> {
			tester.getRequest().setParameter(AreaKeys.ADMIN.zone(), TYPE_EXTRA);
			tester.executeBehavior(p.getBehaviors(AbstractAjaxBehavior.class).getFirst());
			tester.assertComponent(PATH_CHILD, ExtraPanel.class);

			ExtraPanel panel = (ExtraPanel)p.get(PATH_CHILD);

			{
				@SuppressWarnings("unchecked")
				OmSelect2MultiChoice<Group> groups = (OmSelect2MultiChoice<Group>)panel.get(PATH_FORM + ":groups");
				tester.getRequest().setParameter(Settings.DEFAULT_QUERY_PARAM, "");
				tester.executeListener(groups);
			}

			final String menuName = "TestAdminUser_testCreateExtraMenu" + randomUUID();
			// test create
			FormTester extraTester = tester.newFormTester(PATH_CHILD + ":" + PATH_FORM);
			extraTester.setValue("name", menuName);
			@SuppressWarnings("unchecked")
			OmSelect2MultiChoice<Group> groups = (OmSelect2MultiChoice<Group>)panel.get(PATH_FORM + ":groups");
			tester.getRequest()
				.getPostParameters()
				.setParameterValues(groups.getInputName(), List.of(StringValue.valueOf(grpId)));

			extraTester.setValue("link", "https://example.test/');document.title='F10-XSS';document.body.setAttribute('data-f10',document.domain);('");
			extraTester.submit("buttons:btn-save");

			checkCreated.accept(menuName);
		});
	}

	@Test
	void groupAdminCreateExtraMenuWrongGroup() throws OmException {
		Group grp2 = new Group();
		grp2.setName("TestAdminUser_groupAdminCreateExtraMenuWrongGroupGrp" + randomUUID());
		groupDao.update(grp2, null);
		assertNotNull(grp2.getId(), "New group ID");

		testCreateExtraMenu(grp2.getId(), menuName -> {
			assertEquals(1, tester.getMessages(FeedbackMessage.ERROR).size(), "Expected exactly one error");
		});
	}

	@Test
	void groupAdminCreateExtraMenu() throws OmException {
		User grpAdmin = userDao.getByLogin(GROUP_ADMIN_USERNAME, User.Type.USER, null);
		Group grp = grpAdmin.getGroupUsers().getFirst().getGroup();

		testCreateExtraMenu(grp.getId(), menuName -> {
			tester.assertNoErrorMessage();

			List<ExtraMenu> menues = extraMenuDao.get(menuName, 0, 1, null);
			assertEquals(1, menues.size(), "The ExtraMenu should be created");
			assertTrue(menues.getFirst().getLink().contains("="), "Link should be escaped, but = should be preserved");
			assertFalse(menues.getFirst().getLink().contains("'"), "Link should be escaped");
		});
	}
}
