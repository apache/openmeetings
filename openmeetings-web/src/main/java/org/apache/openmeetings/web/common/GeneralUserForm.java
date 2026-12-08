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
package org.apache.openmeetings.web.common;

import static org.apache.openmeetings.db.util.AuthLevelUtil.hasAdminLevel;
import static org.apache.openmeetings.db.util.AuthLevelUtil.hasGroupAdminLevel;
import static org.apache.openmeetings.util.OpenmeetingsVariables.isDisplayNameEditable;
import static org.apache.openmeetings.web.app.WebSession.AVAILABLE_TIMEZONES;
import static org.apache.openmeetings.web.app.WebSession.getRights;
import static org.apache.openmeetings.web.app.WebSession.getUserId;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.openmeetings.db.dao.user.GroupDao;
import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.GroupUser;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.db.entity.user.User.Salutation;
import org.apache.openmeetings.web.app.WebSession;
import org.apache.openmeetings.web.common.datetime.AjaxOmDatePicker;
import org.apache.openmeetings.web.util.CountryDropDown;
import org.apache.openmeetings.web.util.OmSelect2MultiChoice;
import org.apache.openmeetings.web.util.RestrictiveChoiceProvider;
import org.apache.wicket.extensions.validation.validator.RfcCompliantEmailAddressValidator;
import org.apache.wicket.markup.head.IHeaderResponse;
import org.apache.wicket.markup.head.JavaScriptHeaderItem;
import org.apache.wicket.markup.head.PriorityHeaderItem;
import org.apache.wicket.markup.html.form.DropDownChoice;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.LambdaChoiceRenderer;
import org.apache.wicket.markup.html.form.RequiredTextField;
import org.apache.wicket.markup.html.form.TextArea;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.markup.html.panel.IMarkupSourcingStrategy;
import org.apache.wicket.markup.html.panel.PanelMarkupSourcingStrategy;
import org.apache.wicket.model.IModel;
import org.apache.wicket.model.ResourceModel;
import org.apache.wicket.request.resource.JavaScriptResourceReference;
import org.apache.wicket.util.string.Strings;
import org.wicketstuff.select2.Response;

import jakarta.inject.Inject;

public class GeneralUserForm extends Form<User> {
	private static final long serialVersionUID = 1L;
	private final RequiredTextField<String> email = new RequiredTextField<>("address.email");
	private final List<GroupUser> grpUsers = new ArrayList<>();
	private final AjaxOmDatePicker bday = new AjaxOmDatePicker("age");
	private final OmSelect2MultiChoice<GroupUser> groupSelect = new OmSelect2MultiChoice<>("groupUsers", null, new RestrictiveChoiceProvider<GroupUser>() {
		private static final long serialVersionUID = 1L;

		@Override
		public String getDisplayValue(GroupUser choice) {
			return choice.getGroup().getName();
		}

		@Override
		public String toId(GroupUser choice) {
			Long id = choice.getGroup().getId();
			return id == null ? null : "" + id;
		}

		@Override
		public String getDisabledAttribute() {
			return "data-disabled";
		}

		@Override
		public boolean isDisabled(GroupUser choice) {
			if (hasAdminLevel(getRights())) {
				return false;
			}
			Long id = choice.getGroup().getId();
			return id != null && !adminGrps.contains(id);
		}

		@Override
		public void query(String term, int page, Response<GroupUser> response) {
			for (GroupUser ou : grpUsers) {
				if (Strings.isEmpty(term) || ou.getGroup().getName().contains(term)) {
					response.add(ou);
				}
			}
		}

		@Override
		public GroupUser fromId(String inId) {
			Long id = Long.parseLong(inId);
			User u = GeneralUserForm.this.getModelObject();
			Group g = groupDao.get(id);
			GroupUser gu = new GroupUser(g, u);
			int idx = grpUsers.indexOf(gu);
			return idx < 0 ? gu : grpUsers.get(idx);
		}
	});
	private final boolean isAdminForm;
	private final Set<Long> adminGrps;

	@Inject
	private GroupDao groupDao;
	@Inject
	private UserDao userDao;

	public GeneralUserForm(String id, IModel<User> model, boolean isAdminForm) {
		super(id, model);
		this.isAdminForm = isAdminForm;
		updateModelObject(getModelObject(), isAdminForm);
		setOutputMarkupId(true);
		adminGrps = userDao.get(WebSession.getUserId()).getGroupUsers().stream()
				.filter(GroupUser::isModerator)
				.map(GroupUser::getGroup)
				.map(Group::getId)
				.collect(Collectors.toSet());
	}

	@Override
	protected void onInitialize() {
		super.onInitialize();
		add(email);
		email.setLabel(new ResourceModel("119"));
		email.add(RfcCompliantEmailAddressValidator.getInstance());
		add(new DropDownChoice<>("salutation"
				, List.of(Salutation.values())
				, new LambdaChoiceRenderer<>(s -> getString("user.salutation." + s.name()), Salutation::name)));
		add(new TextField<String>("firstname"));
		add(new TextField<String>("lastname"));
		add(new TextField<String>("displayName").setEnabled(isAdminForm || isDisplayNameEditable()));
		add(new DropDownChoice<>("timeZoneId", AVAILABLE_TIMEZONES));
		add(new LanguageDropDown("languageId"));
		add(new TextField<String>("address.phone"));
		add(bday);
		add(new TextField<String>("address.street"));
		add(new TextField<String>("address.additionalname"));
		add(new TextField<String>("address.zip"));
		add(new TextField<String>("address.town"));
		add(new CountryDropDown("address.country"));
		add(new TextArea<String>("address.comment"));
		groupSelect.getSettings()
				.setTemplateSelection("templateSelectionWithDisabled")
				.setTemplateResult("templateResultWithDisabled")
				.setDataAdapter("OmWithDisabledAdapter");
		add(groupSelect
				.setLabel(new ResourceModel("161"))
				.setRequired(isAdminForm && hasGroupAdminLevel(getRights()))
				.setEnabled(isAdminForm));
	}

	@Override
	protected void onModelChanged() {
		super.onModelChanged();
		RestrictiveChoiceProvider.reset(groupSelect);
	}

	@Override
	public void renderHead(IHeaderResponse response) {
		super.renderHead(response);
		response.render(new PriorityHeaderItem(JavaScriptHeaderItem.forReference(new JavaScriptResourceReference(getClass(), "general-user-form.js"), "general-user-form")));
	}

	public void updateModelObject(User u, boolean isAdminForm) {
		grpUsers.clear();
		grpUsers.addAll(u.getGroupUsers());
		if (isAdminForm) {
			List<Group> grpList = hasGroupAdminLevel(getRights())
					? groupDao.adminGet(null, getUserId(), 0, Integer.MAX_VALUE, null)
					: groupDao.get(0, Integer.MAX_VALUE);
			for (Group g : grpList) {
				GroupUser gu = new GroupUser(g, u);
				int idx = grpUsers.indexOf(gu);
				if (idx < 0) {
					grpUsers.add(gu);
				}
			}
		}
	}

	@Override
	protected void onValidate() {
		User u = getModelObject();
		if (!userDao.checkEmail(email.getConvertedInput(), u.getType(), u.getDomainId(), u.getId())) {
			error(getString("error.email.inuse"));
		}
		if (isAdminForm && !hasAdminLevel(getRights())) {
			Collection<GroupUser> curGrps = groupSelect.getConvertedInput();
			// this one is required for group admin
			if (curGrps == null || curGrps.isEmpty()) {
				groupSelect.error(getString("204") + " " + getString("161"));
			}
			// group admin, let's check group modifications
			Set<Long> originalGroups = u.getId() == null ? Set.of() : userDao.get(u.getId()).getGroupUsers().stream()
				.map(GroupUser::getGroup)
				.map(Group::getId)
				.collect(Collectors.toSet());
			Set<Long> currentGroups = curGrps.stream()
				.map(GroupUser::getGroup)
				.map(Group::getId)
				.collect(Collectors.toSet());
			if (Stream.concat(originalGroups.stream().filter(Predicate.not(currentGroups::contains))
					, currentGroups.stream().filter(Predicate.not(originalGroups::contains)))
				.anyMatch(Predicate.not(adminGrps::contains)))
			{
				groupSelect.error(getString("204") + " " + getString("161"));
			}
		}
		super.onValidate();
	}

	@Override
	protected IMarkupSourcingStrategy newMarkupSourcingStrategy() {
		return new PanelMarkupSourcingStrategy(false);
	}
}
