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
package org.apache.openmeetings.service.mail.template;

import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.link.ExternalLink;

public class ResetPasswordTemplate extends AbstractTemplatePage {
	private static final long serialVersionUID = 1L;
	private final String link;

	private ResetPasswordTemplate(String link) {
		super(getOmSession().getLocale());
		this.link = link;
	}

	@Override
	protected void onInitialize() {
		add(new Label("reset-header", getString("513", locale)));
		add(new ExternalLink("reset_link1", link));
		add(new Label("reset_link2", link));
		super.onInitialize();
	}

	public static String getEmail(String link) {
		return new ResetPasswordTemplate(link).renderEmail();
	}
}
