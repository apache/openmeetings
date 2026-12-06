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
import static org.apache.openmeetings.web.util.OmUrlFragment.TYPE_ROOM;
import static org.apache.openmeetings.web.util.OmUrlFragment.TYPE_USER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.apache.openmeetings.db.dao.file.FileItemDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.entity.file.BaseFileItem;
import org.apache.openmeetings.db.entity.file.FileItem;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.room.RoomGroup;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.GroupUser;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.util.OmException;
import org.apache.openmeetings.web.AbstractWicketTesterTest;
import org.apache.openmeetings.web.admin.rooms.RoomsPanel;
import org.apache.openmeetings.web.admin.users.UsersPanel;
import org.apache.openmeetings.web.app.WebSession;
import org.apache.openmeetings.web.util.OmUrlFragment.AreaKeys;
import org.apache.wicket.ajax.AjaxEventBehavior;
import org.apache.wicket.behavior.AbstractAjaxBehavior;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.FormComponent;
import org.apache.wicket.markup.repeater.Item;
import org.apache.wicket.markup.repeater.data.DataView;
import org.apache.wicket.util.string.StringValue;
import org.apache.wicket.util.tester.FormTester;
import org.junit.jupiter.api.Test;

import jakarta.inject.Inject;

class TestAdminUser extends AbstractWicketTesterTest {
	private static final String PATH_FORM = "form";
	@Inject
	private RoomDao roomDao;
	@Inject
	private FileItemDao fileDao;

	@SuppressWarnings("unchecked")
	private Item<User> findUser(UsersPanel panel, String login) {
		DataView<User> userList = (DataView<User>)panel.get("listContainer:userList");
		return userList.streamChildren()
			.filter(Item.class::isInstance)
			.map(Item.class::cast)
			.filter(i -> login.equals(((User)i.getModelObject()).getLogin()))
			.findFirst().orElse(null);
	}

	@Test
	void groupAdminCreateUser() throws OmException {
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

			// open new
			tester.executeBehavior(panel.get(PATH_FORM + ":buttons:btn-new").getBehaviors(AjaxEventBehavior.class).getFirst());

			final String login = "TestAdminUser_groupAdminCreateUser" + randomUUID();
			// test create
			User grpAdmin = userDao.get(WebSession.getUserId());
			Group grp = grpAdmin.getGroupUsers().getFirst().getGroup();
			FormTester userTester = tester.newFormTester(PATH_CHILD + ":" + PATH_FORM);
			userTester.setValue("adminForm:login", login);
			userTester.setValue("adminForm:password", USER_PASS);
			userTester.setValue("adminForm:general:address.email", login + "@local");
			userTester.setValue("adminForm:general:groupUsers", "" + grp.getId());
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

			tester.assertNoErrorMessage();
			assertNotNull(userDao.getByLogin(login, User.Type.USER, null));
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

	@Test
	void groupAdminCreateRoom() throws OmException {
		testArea(GROUP_ADMIN_USERNAME, p -> {
			tester.getRequest().setParameter(AreaKeys.ADMIN.zone(), TYPE_ROOM);
			tester.executeBehavior(p.getBehaviors(AbstractAjaxBehavior.class).getFirst());
			tester.assertComponent(PATH_CHILD, RoomsPanel.class);

			RoomsPanel panel = (RoomsPanel)p.get(PATH_CHILD);

			final String roomName = "TestAdminUser_groupAdminCreateRoom" + randomUUID();
			// test create
			User grpAdmin = userDao.get(WebSession.getUserId());
			Group grp = grpAdmin.getGroupUsers().getFirst().getGroup();
			FormTester userTester = tester.newFormTester(PATH_CHILD + ":" + PATH_FORM);
			userTester.setValue("name", roomName);
			@SuppressWarnings("unchecked")
			FormComponent<RoomGroup> groups = (FormComponent<RoomGroup>)panel.get(PATH_FORM + ":groups");
			tester.getRequest()
				.getPostParameters()
				.setParameterValues(groups.getInputName(), List.of(StringValue.valueOf(grp.getId())));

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
			userTester.submit("buttons:btn-save");

			tester.assertNoErrorMessage();
			List<Room> rooms = roomDao.adminGet(roomName, 0, 1, null);
			assertEquals(1, rooms.size(), "The room should be created");
			assertNull(rooms.getFirst().getFiles(), "There should be no files");
		});
	}
}
