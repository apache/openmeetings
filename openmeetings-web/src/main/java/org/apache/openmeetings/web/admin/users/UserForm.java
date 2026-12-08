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
package org.apache.openmeetings.web.admin.users;

import static java.util.UUID.randomUUID;
import static org.apache.openmeetings.db.dao.user.UserDao.getNewUserInstance;
import static org.apache.openmeetings.db.entity.user.User.DISPLAY_NAME_NA;
import static org.apache.openmeetings.db.util.AuthLevelUtil.hasAdminLevel;
import static org.apache.openmeetings.db.util.AuthLevelUtil.hasGroupAdminLevel;
import static org.apache.openmeetings.util.OmException.LOGIN_IN_USE_KEY;
import static org.apache.openmeetings.util.OmException.UNKNOWN_KEY;
import static org.apache.openmeetings.util.OpenmeetingsVariables.getMinLoginLength;
import static org.apache.openmeetings.util.OpenmeetingsVariables.isOtpEnabled;
import static org.apache.openmeetings.util.OpenmeetingsVariables.isSendRegisterEmail;
import static org.apache.openmeetings.web.app.WebSession.getRights;
import static org.apache.openmeetings.web.app.WebSession.getUserId;
import static org.apache.wicket.validation.validator.StringValidator.minimumLength;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.openmeetings.core.util.StrongPasswordValidator;
import org.apache.openmeetings.db.dao.server.LdapConfigDao;
import org.apache.openmeetings.db.dao.server.OAuth2Dao;
import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.entity.server.LdapConfig;
import org.apache.openmeetings.db.entity.server.OAuthServer;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.GroupUser;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.db.entity.user.User.Right;
import org.apache.openmeetings.db.entity.user.User.Type;
import org.apache.openmeetings.db.util.AuthLevelUtil;
import org.apache.openmeetings.service.mail.EmailManager;
import org.apache.openmeetings.web.admin.AdminBaseForm;
import org.apache.openmeetings.web.app.UserManager;
import org.apache.openmeetings.web.app.WebSession;
import org.apache.openmeetings.web.common.CommunityUserForm;
import org.apache.openmeetings.web.common.GeneralUserForm;
import org.apache.openmeetings.web.common.UploadableProfileImagePanel;
import org.apache.openmeetings.web.util.DateLabel;
import org.apache.openmeetings.web.util.OmSelect2MultiChoice;
import org.apache.openmeetings.web.util.RestrictiveChoiceProvider;
import org.apache.wicket.ajax.AjaxRequestTarget;
import org.apache.wicket.ajax.form.OnChangeAjaxBehavior;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.CheckBox;
import org.apache.wicket.markup.html.form.DropDownChoice;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.LambdaChoiceRenderer;
import org.apache.wicket.markup.html.form.PasswordTextField;
import org.apache.wicket.markup.html.form.RequiredTextField;
import org.apache.wicket.markup.html.panel.IMarkupSourcingStrategy;
import org.apache.wicket.markup.html.panel.PanelMarkupSourcingStrategy;
import org.apache.wicket.model.CompoundPropertyModel;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.ResourceModel;
import org.apache.wicket.util.string.Strings;
import org.danekja.java.util.function.serializable.SerializableConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.wicketstuff.select2.Response;

import de.agilecoders.wicket.core.markup.html.bootstrap.dialog.Modal;
import jakarta.inject.Inject;

/**
 * CRUD operations in form for {@link User}
 *
 * @author swagner
 *
 */
public class UserForm extends AdminBaseForm<User> {
	private static final long serialVersionUID = 1L;
	private static final Logger log = LoggerFactory.getLogger(UserForm.class);
	private final WebMarkupContainer mainContainer = new WebMarkupContainer("adminForm");
	private final WebMarkupContainer listContainer;
	private final WebMarkupContainer domain = new WebMarkupContainer("domain");
	private GeneralUserForm generalForm;
	private OmSelect2MultiChoice<Right> rightsSelect;
	private final RequiredTextField<String> login = new RequiredTextField<>("login");
	private StrongPasswordValidator passValidator;
	private final PasswordTextField password = new PasswordTextField("password", new Model<>());
	private final Modal<String> warning;
	private final DropDownChoice<Long> domainId = new DropDownChoice<>("domainId");
	private final PasswordDialog adminPass;
	private final UploadableProfileImagePanel avatar = new UploadableProfileImagePanel("avatar", null);
	private final CheckBox otpEnabled = new CheckBox("otp-enabled", Model.of(false));

	@Inject
	private UserDao userDao;
	@Inject
	private UserManager userManager;
	@Inject
	private EmailManager emailManager;
	@Inject
	private LdapConfigDao ldapDao;
	@Inject
	private OAuth2Dao oauthDao;

	public UserForm(String id, WebMarkupContainer listContainer, final User user, final PasswordDialog adminPass, Modal<String> warning) {
		super(id, new CompoundPropertyModel<>(user));
		setOutputMarkupId(true);
		this.listContainer = listContainer;
		this.warning = warning;
		this.adminPass = adminPass;
	}

	@Override
	protected void onInitialize() {
		super.onInitialize();
		add(mainContainer);
		mainContainer.add(avatar.setOutputMarkupPlaceholderTag(true));
		mainContainer.add(generalForm = new GeneralUserForm("general", getModel(), true));
		mainContainer.add(password.setResetPassword(false).setLabel(new ResourceModel("110")).setRequired(false)
				.add(passValidator = new StrongPasswordValidator(getModelObject())));
		mainContainer.add(otpEnabled.setLabel(new ResourceModel("otp.enabled")));
		login.setLabel(new ResourceModel("108"));
		mainContainer.add(login.add(minimumLength(getMinLoginLength())));

		mainContainer.add(new DropDownChoice<>("type", List.of(Type.values())).add(new OnChangeAjaxBehavior() {
			private static final long serialVersionUID = 1L;

			@Override
			protected void onUpdate(AjaxRequestTarget target) {
				updateDomain(target);
			}
		}));
		update(null);
		mainContainer.add(domain.add(domainId).setOutputMarkupId(true).setOutputMarkupPlaceholderTag(true));
		mainContainer.add(new Label("ownerId"));
		mainContainer.add(new DateLabel("inserted"));
		mainContainer.add(new DateLabel("updated"));

		rightsSelect = new OmSelect2MultiChoice<>("rights", null, new RestrictiveChoiceProvider<Right>() {
			private static final long serialVersionUID = 1L;

			@Override
			public String getDisplayValue(Right choice) {
				return choice.name();
			}

			@Override
			public String toId(Right choice) {
				return choice.name();
			}

			public String getDisabledAttribute() {
				return "data-disabled";
			}

			@Override
			public boolean isDisabled(Right choice) {
				if (hasAdminLevel(getRights())) {
					return false;
				}
				return choice == null || !choice.isGroupAdminAllowed();
			}

			@Override
			public void query(String term, int page, Response<Right> response) {
				boolean isGroupAdmin = hasGroupAdminLevel(getRights());
				Right.getAllowed(isGroupAdmin)
					.filter(r -> Strings.isEmpty(term) || r.name().contains(term))
					.forEach(r -> response.add(r));
			}

			@Override
			public Right fromId(String id) {
				return Right.valueOf(id);
			}
		});
		mainContainer.add(rightsSelect.setLabel(new ResourceModel("881")));
		rightsSelect.getSettings()
				.setTemplateSelection("templateSelectionWithDisabled")
				.setTemplateResult("templateResultWithDisabled")
				.setDataAdapter("OmWithDisabledAdapter");

		mainContainer.add(new CommunityUserForm("comunity", getModel()));
		remove(validationBehavior);
		setNewRecordVisible(true);
	}

	@Override
	protected void onConfigure() {
		super.onConfigure();
		onModelChanged();
	}

	@Override
	protected void onModelChanged() {
		super.onModelChanged();
		User u = getModelObject();
		boolean isNew = u.getId() == null;
		boolean enabled = isEditable(u);
		mainContainer.setEnabled(enabled);
		otpEnabled.setModelObject(u.getOtpSecret() != null)
				.setEnabled(isOtpEnabled() && u.getOtpSecret() != null); // admin can only disable OTP
		setSaveVisible(enabled);
		setDelVisible(enabled && !isNew);
		setRestoreVisible(enabled && u.isDeleted());
		setPurgeVisible(enabled && !isNew);

		RestrictiveChoiceProvider.reset(rightsSelect);
		password.setModelObject(null);
		generalForm.updateModelObject(u, true);
		passValidator.setUser(u);
	}

	@Override
	protected void onRestoreSubmit(AjaxRequestTarget target, Form<?> form) {
		User u = getModelObject();
		u.setDeleted(false);
		if (!userDao.checkLogin(u.getLogin(), u.getType(), u.getDomainId(), u.getId())) {
			error(getString(LOGIN_IN_USE_KEY));
		}
		if (u.getAddress() != null && !userDao.checkEmail(u.getAddress().getEmail(), u.getType(), u.getDomainId(), u.getId())) {
			error(getString("error.email.inuse"));
		}
		if (hasError()) {
			u.setDeleted(true);
			target.add(this);
		} else {
			onSaveSubmit(target, form);
		}
	}

	@Override
	protected void onPurgeSubmit(AjaxRequestTarget target, Form<?> form) {
		if (isAdminPassRequired()) {
			adminPass.setAction(this::purgeUser);
			adminPass.show(target);
		} else {
			purgeUser(target);
		}
	}

	@Override
	protected void onSaveSubmit(AjaxRequestTarget target, Form<?> form) {
		if (isAdminPassRequired()) {
			adminPass.setAction((SerializableConsumer<AjaxRequestTarget>)t -> saveUser(t, password.getModelObject()));
			adminPass.show(target);
		} else {
			saveUser(target, password.getConvertedInput());
		}
	}

	// This form is enabled if:
	private boolean isEditable(User u) {
		if (u.isDeleted()) {
			return false; // MUST 'restore' first
		}
		if (isAdmin(getRights()) // edited by 'full' admin
			|| u.getId() == null // the user is new
			// group admin can edit themselves
			|| WebSession.getUserId().equals(u.getId())
		) {
			return true;
		}
		User curAdmin = userDao.get(getUserId());
		Set<Long> curAdminedGroups = curAdmin.getGroupUsers().stream()
			.filter(GroupUser::isModerator)
			.map(GroupUser::getGroup)
			.map(Group::getId)
			.collect(Collectors.toSet());
		Set<Long> userAdminedGroups = u.getGroupUsers().stream()
			.filter(GroupUser::isModerator)
			.map(GroupUser::getGroup)
			.map(Group::getId)
			.collect(Collectors.toCollection(HashSet::new));
		userAdminedGroups.removeAll(curAdminedGroups);
		if (!userAdminedGroups.isEmpty()) {
			// user being edited moderates other groups than the current one
			return false;
		}
		if (u.getRights().stream().allMatch(Right::isGroupAdminAllowed)) {
			// the user has only rights allowed for group admin
			return true;
		}
		return false;
	}

	private static boolean isAdmin(Set<User.Right> rights) {
		return hasAdminLevel(rights) || AuthLevelUtil.hasWebServiceLevel(rights);
	}

	boolean isAdminPassRequired() {
		User u = getModelObject();
		User ou = userDao.get(u.getId());
		return isAdmin(u.getRights()) || (ou != null && isAdmin(ou.getRights()));
	}

	private void purgeUser(AjaxRequestTarget target) {
		userDao.purge(getModelObject(), getUserId());
		updateForm(target);
	}

	private void saveUser(AjaxRequestTarget target, String pass) {
		Object obj = userManager.saveUser(getModelObject(), user -> {
			// double-checking under the lock
			// Below 2 checks might fail for users of non-USER type
			// let's see if there will be errors
			if (!userDao.checkLogin(user.getLogin(), user.getType(), user.getDomainId(), user.getId())) {
				return LOGIN_IN_USE_KEY;
			}
			String email = user.getAddress().getEmail();
			if (!userDao.checkEmail(email, user.getType(), user.getDomainId(), user.getId())) {
				return "error.email.inuse";
			}
			final boolean isNew = user.getId() == null;
			boolean sendEmailAtRegister = isSendRegisterEmail();
			if (isNew && sendEmailAtRegister) {
				user.setActivatehash(randomUUID().toString());
			}
			if (isNew && DISPLAY_NAME_NA.equals(user.getDisplayName())) {
				user.resetDisplayName();
			}
			if (Boolean.FALSE.equals(otpEnabled.getModelObject())) {
				user.setOtpSecret(null);
				user.setOtpRecoveryCodes(null);
			}
			User u = null;
			try {
				u = userDao.update(user, pass, getUserId());
			} catch (Exception e) {
				log.error("[onSaveSubmit]: ", e);
				return UNKNOWN_KEY;
			}
			if (isNew && sendEmailAtRegister) {
				emailManager.queueMail(login.getValue(), email, u.getActivatehash(), false, null);
			}
			updateForm(target);
			if (u.getGroupUsers().isEmpty()) {
				warning.show(target);
			}
			return u;
		}, UNKNOWN_KEY);

		if (obj instanceof String err) {
			error(getString(err));
			target.add(this);
		}
	}

	private void updateForm(AjaxRequestTarget target) {
		setModelObject(userDao.get(getModelObject().getId()));
		setNewRecordVisible(false);
		target.add(this, listContainer);
	}

	@Override
	protected void onNewSubmit(AjaxRequestTarget target, Form<?> form) {
		setModelObject(getNewUserInstance(userDao.get(getUserId())));
		update(target);
	}

	@Override
	protected void onRefreshSubmit(AjaxRequestTarget target, Form<?> form) {
		User user = getModelObject();
		if (user.getId() != null) {
			user = userDao.get(user.getId());
		} else {
			user = getNewUserInstance(null);
		}
		setModelObject(user);
		update(target);
	}

	private void deleteUser(AjaxRequestTarget target) {
		userDao.delete(getModelObject(), getUserId());
		setModelObject(getNewUserInstance(userDao.get(getUserId())));
		update(target);
	}

	@Override
	protected void onDeleteSubmit(AjaxRequestTarget target, Form<?> form) {
		if (isAdminPassRequired()) {
			adminPass.setAction(this::deleteUser);
			adminPass.show(target);
		} else {
			deleteUser(target);
		}
	}

	public void updateDomain(AjaxRequestTarget target) {
		User u = getModelObject();
		final Map<Long, String> values = new HashMap<>();
		List<Long> ids = new ArrayList<>();
		if (u.getType() == Type.LDAP) {
			for (LdapConfig c : ldapDao.getActive()) {
				ids.add(c.getId());
				values.put(c.getId(), c.getName());
			}
		}
		if (u.getType() == Type.OAUTH) {
			for (OAuthServer s : oauthDao.getActive()) {
				ids.add(s.getId());
				values.put(s.getId(), s.getName());
			}
		}
		domainId.setChoices(ids);
		domainId.setChoiceRenderer(new LambdaChoiceRenderer<>(values::get, String::valueOf));
		domain.setVisible(u.getType() == Type.LDAP || u.getType() == Type.OAUTH);
		if (target != null) {
			target.add(domain);
		}
	}

	public void update(AjaxRequestTarget target) {
		updateDomain(target);
		avatar.setUserId(getModelObject().getId());
		avatar.update();
		if (target != null) {
			target.add(this, listContainer);
		}
	}

	@Override
	protected void onValidate() {
		User u = getModelObject();
		if (!userDao.checkLogin(login.getConvertedInput(), u.getType(), u.getDomainId(), u.getId())) {
			error(getString(LOGIN_IN_USE_KEY));
		}
		if (!isAdmin(getRights())) {
			// group admin, let's check rights modifications
			Set<Right> originalRights = u.getId() == null ? Set.of() : userDao.get(u.getId()).getRights();
			Set<Right> currentRights = rightsSelect.getConvertedInput() == null ? Set.of() : Set.copyOf(rightsSelect.getConvertedInput());
			if (Stream.concat(originalRights.stream().filter(Predicate.not(currentRights::contains))
					, currentRights.stream().filter(Predicate.not(originalRights::contains)))
				.anyMatch(Predicate.not(Right::isGroupAdminAllowed)))
			{
				rightsSelect.error(getString("204") + " " + getString("881"));
			}
		}
		super.onValidate();
	}

	@Override
	protected IMarkupSourcingStrategy newMarkupSourcingStrategy() {
		return new PanelMarkupSourcingStrategy(false);
	}
}
