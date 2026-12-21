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
package org.apache.openmeetings.web.app;

import static java.util.UUID.randomUUID;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_REGISTER_OAUTH;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;

import org.apache.openmeetings.db.dao.server.OAuth2Dao;
import org.apache.openmeetings.db.entity.basic.Configuration;
import org.apache.openmeetings.db.entity.server.OAuthServer;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.web.AbstractWicketTesterTest;
import org.apache.openmeetings.web.pages.MainPage;
import org.apache.openmeetings.web.pages.auth.SignInPage;
import org.apache.wicket.request.mapper.parameter.PageParameters;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.openjson.JSONObject;

import jakarta.inject.Inject;

class TestLoginUIOAUTH extends AbstractWicketTesterTest {
	static final String OAUTH_CODE_GOOD = "good";
	static final String OAUTH_CODE_BAD = "bad";
	static final long GSERVER_ID = 2;
	static final String GCLIENT_ID = "my_secret_gclient_id";
	static final String GCLIENT_SECRET = "my_secret_gclient_secret";
	static final String OAUTH_TOKEN_GOOD = "abracadabra_good_access_token";

	@Inject
	private OAuth2Dao oAuth2Dao;

	private transient SpyPatcher spyPatcher;

	@BeforeEach
	void setup() {
		Configuration confOauth = cfgDao.forceGet(CONFIG_REGISTER_OAUTH);
		confOauth.setValueB(true);
		cfgDao.update(confOauth, null);
		spyPatcher = new SpyPatcher(userManager);
		oAuth2Dao.update(oAuth2Dao.get(GSERVER_ID)
				.setClientId(GCLIENT_ID)
				.setClientSecret(GCLIENT_SECRET)
				.setEnabled(true)
			, null);
	}

	@AfterEach
	void teardown() {
		oAuth2Dao.update(oAuth2Dao.get(GSERVER_ID).setEnabled(false), null);
		spyPatcher.destroy();
		spyPatcher = null;
	}

	static String clickOauth(WicketTester tester, OAuthServer s) {
		tester.startPage(MainPage.class);
		tester.assertRenderedPage(SignInPage.class);

		tester.clickLink("signin:signin:oauth:oauthList:0:oauthBtn", true);
		final String state = ((WebSession)tester.getSession()).getOauthState();
		String authUrl = UserManager.prepareUrl(s.getRequestKeyUrl(), UserManager.getInitParams(s)) + "&state=" + state;
		tester.assertRedirectUrl(authUrl);
		return state;
	}

	static void oauthCallback(WicketTester tester, String state, String code) {
		tester.startPage(SignInPage.class
			, new PageParameters()
				.add("oauthid", GSERVER_ID)
				.add("state", state)
				.add("code", code));
	}

	static void mockDoRequest(OAuthServer s, UserManager spyManager, String tokenJson, String infoJson)
			throws IOException, InterruptedException
	{
		final URI token = URI.create(s.getRequestTokenUrl());
		doAnswer(invocation -> {
			HttpRequest request = invocation.getArgument(0);
			return request.uri().equals(token) && request.method().equals(s.getRequestTokenMethod().name())
				? tokenJson : infoJson;
		}).when(spyManager).doRequest(any(HttpRequest.class));
	}

	static String tokenJson() {
		return new JSONObject()
			.put("access_token", OAUTH_TOKEN_GOOD)
			.put("expires_in", 3599)
			.put("refresh_token", "1//0gExample_refresh_token")
			.put("scope", "https://googleapis.com https://googleapis.com openid")
			.put("token_type", "Bearer")
			.put("id_token", "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...")
			.toString();
	}

	static String infoJson(String uuid) {
		return new JSONObject()
			.put("family_name", getLastname(uuid))
			.put("name", getFirstname(uuid) + " " + getLastname(uuid))
			.put("picture", "https://lh3.googleusercontent.com/a/666_666")
			.put("email", getEmail(uuid))
			.put("given_name", getFirstname(uuid))
			.put("id", "666_666")
			.put("verified_email", true)
			.toString();
	}

	@Test
	void oauthPositive() throws Exception {
		final String uuid = randomUUID().toString();
		final OAuthServer s = oAuth2Dao.get(GSERVER_ID);
		mockDoRequest(s, spyPatcher.getSpy(UserManager.class), tokenJson(), infoJson(uuid));
		oauthCallback(tester, clickOauth(tester, s), OAUTH_CODE_GOOD);

		assertNull(((WebSession)tester.getSession()).getOauthState(), "State must be dropped");
		User oauth = userDao.getByLogin(getEmail(uuid), User.Type.OAUTH, GSERVER_ID);
		assertNotNull(oauth, "User must be created");

		tester.assertNoErrorMessage();
		tester.assertRenderedPage(MainPage.class);
		WebSession ws = (WebSession)tester.getSession();
		assertTrue(ws.isSignedIn(), "Login should be successful");
	}

	@Test
	void oauthNegative() throws Exception {
		// token response without access_token must fail the login
		final OAuthServer s = oAuth2Dao.get(GSERVER_ID);
		mockDoRequest(s, spyPatcher.getSpy(UserManager.class), new JSONObject().put("token_type", "Bearer").toString(), "");
		oauthCallback(tester, clickOauth(tester, s), OAUTH_CODE_BAD);

		assertNull(((WebSession)tester.getSession()).getOauthState(), "State must be dropped");
		tester.assertRenderedPage(SignInPage.class);
		WebSession ws = (WebSession)tester.getSession();
		assertFalse(ws.isSignedIn(), "Login should be failed");
	}

	@Test
	void oauthWrongState() {
		final OAuthServer s = oAuth2Dao.get(GSERVER_ID);
		// a state issued by another flow must not be accepted
		clickOauth(tester, s);
		oauthCallback(tester, randomUUID().toString(), OAUTH_CODE_GOOD);

		tester.assertRenderedPage(SignInPage.class);
		WebSession ws = (WebSession)tester.getSession();
		assertFalse(ws.isSignedIn(), "Login should be failed");
	}
}
