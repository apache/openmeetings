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
package org.apache.openmeetings.web.pages.auth;

import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.util.OmException;
import org.apache.openmeetings.web.app.OtpManager;
import org.apache.openmeetings.web.common.OmModalCloseButton;
import org.apache.wicket.ajax.AjaxRequestTarget;
import org.apache.wicket.ajax.markup.html.form.AjaxButton;
import org.apache.wicket.core.request.handler.IPartialPageRequestHandler;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.RequiredTextField;
import org.apache.wicket.model.IModel;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.ResourceModel;
import org.apache.wicket.request.cycle.RequestCycle;

import de.agilecoders.wicket.core.markup.html.bootstrap.button.Buttons;
import de.agilecoders.wicket.core.markup.html.bootstrap.common.NotificationPanel;
import de.agilecoders.wicket.core.markup.html.bootstrap.dialog.Modal;
import de.agilecoders.wicket.extensions.markup.html.bootstrap.spinner.SpinnerAjaxButton;
import jakarta.inject.Inject;

public class OtpDialog extends Modal<User> {
	private static final long serialVersionUID = 1L;
	private final NotificationPanel feedback = new NotificationPanel("feedback");
	private final OtpForm form = new OtpForm("form");

	@Inject
	private OtpManager otpManager;

	public OtpDialog(String id, IModel<User> model) {
		super(id, model);
	}

	public boolean isShow() {
		return showImmediately();
	}

	@Override
	protected void onInitialize() {
		header(new ResourceModel("otp.label"));
		setUseCloseHandler(true);

		addButton(new SpinnerAjaxButton(BUTTON_MARKUP_ID, new ResourceModel("54"), form, Buttons.Type.Outline_Primary)); // OK
		addButton(OmModalCloseButton.of());

		add(form);
		super.onInitialize();
	}

	@Override
	public Modal<User> show(IPartialPageRequestHandler handler) {
		form.reset(handler);
		return super.show(handler);
	}

	@Override
	public void onClose(IPartialPageRequestHandler handler) {
		((SignInDialog)getPage().get("signin")).show(handler);
	}

	private class OtpForm extends Form<String> {
		private static final long serialVersionUID = 1L;
		private final RequiredTextField<String> otpField = new RequiredTextField<>("otp", Model.of(""));

		public OtpForm(String id) {
			super(id);
		}

		@Override
		protected void onInitialize() {
			super.onInitialize();
			add(feedback.setOutputMarkupId(true));
			add(otpField.setModelObject("")
					.setLabel(Model.of(getString("otp.label") + "/" + getString("otp.fallback.label")))
					.setOutputMarkupId(true)
			);
			add(new AjaxButton("submit") { //FAKE button so "submit-on-enter" works as expected
				private static final long serialVersionUID = 1L;

				@Override
				protected void onSubmit(AjaxRequestTarget target) {
					OtpForm.this.onSubmit(target);
				}

				@Override
				protected void onError(AjaxRequestTarget target) {
					OtpForm.this.onError(target);
				}
			});
		}

		@Override
		protected void onError() {
			RequestCycle.get().find(AjaxRequestTarget.class).ifPresent(this::onError);
		}

		private void onError(AjaxRequestTarget target) {
			target.add(feedback);
		}

		@Override
		protected void onSubmit() {
			RequestCycle.get().find(AjaxRequestTarget.class).ifPresent(this::onSubmit);
		}

		@Override
		protected void onValidate() {
			try {
				otpManager.verify(OtpDialog.this.getModelObject(), otpField.getConvertedInput());
			} catch (OmException e) {
				UserDao.badPwdPenalty();
				error(getString(e.getKey()));
			}
		}

		private void onSubmit(AjaxRequestTarget target) {
			((SignInPage)getPage()).finalStep(OtpDialog.this.getModelObject());
		}

		private void updateForm(IPartialPageRequestHandler handler) {
			handler.add(otpField);
		}

		private void reset(IPartialPageRequestHandler handler) {
			otpField.setModelObject("");
			updateForm(handler);
		}
	}
}
