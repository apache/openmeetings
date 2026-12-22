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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.apache.openmeetings.util.ImportHelper.getPrivateValue;
import static org.apache.openmeetings.util.ImportHelper.setPrivateValue;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_OTP_ENABLED;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_REGISTER_OAUTH;
import static org.apache.openmeetings.web.app.TestLoginUIOAUTH.GCLIENT_ID;
import static org.apache.openmeetings.web.app.TestLoginUIOAUTH.GCLIENT_SECRET;
import static org.apache.openmeetings.web.app.TestLoginUIOAUTH.GSERVER_ID;
import static org.apache.openmeetings.web.app.TestLoginUIOAUTH.OAUTH_CODE_GOOD;
import static org.apache.openmeetings.web.app.TestLoginUIOAUTH.clickOauth;
import static org.apache.openmeetings.web.app.TestLoginUIOAUTH.infoJson;
import static org.apache.openmeetings.web.app.TestLoginUIOAUTH.mockDoRequest;
import static org.apache.openmeetings.web.app.TestLoginUIOAUTH.oauthCallback;
import static org.apache.openmeetings.web.app.TestLoginUIOAUTH.tokenJson;

import java.util.Arrays;
import java.util.List;

import org.apache.openmeetings.db.dao.basic.ConfigurationDao;
import org.apache.openmeetings.db.dao.server.OAuth2Dao;
import org.apache.openmeetings.db.entity.basic.Configuration;
import org.apache.openmeetings.db.entity.server.OAuthServer;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.web.AbstractWicketTesterTest;
import org.apache.openmeetings.web.pages.MainPage;
import org.apache.openmeetings.web.pages.auth.SignInPage;
import org.apache.wicket.request.mapper.parameter.PageParameters;
import org.apache.wicket.util.tester.FormTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.samstevens.totp.code.CodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.exceptions.CodeGenerationException;
import dev.samstevens.totp.time.SystemTimeProvider;
import dev.samstevens.totp.time.TimeProvider;
import jakarta.inject.Inject;

class TestLoginUIOTP extends AbstractWicketTesterTest {
	private static final String OAUTH_USER_UUID = randomUUID().toString();
	private static final String BAD_OTP_CODE = "666";
	private static final String BAD_OTP_FALLBACK = "abracadabra";

	@Inject
	private ConfigurationDao cfgDao;
	@Inject
	private OtpManager otpManager;
	@Inject
	private OAuth2Dao oAuth2Dao;
	private transient SpyPatcher spyPatcher;

	@BeforeEach
	void setup() {
		spyPatcher = new SpyPatcher(userManager);
		createOtpUser(userDao, groupDao, otpManager);

		if (userDao.getByLogin(getLogin(OAUTH_USER_UUID), User.Type.OAUTH, GSERVER_ID) == null) {
			DefaultCodeVerifier verifier = getPrivateValue(otpManager, "codeVerifier", DefaultCodeVerifier.class);
			setPrivateValue(verifier, "timeProvider", new SystemTimeProvider());
			Group grp = groupDao.get(GROUP);

			User oauth = getUser(OAUTH_USER_UUID);
			oauth.setLogin(getEmail(OAUTH_USER_UUID));
			oauth.setType(User.Type.OAUTH);
			oauth.setDomainId(GSERVER_ID);
			oauth.setOtpSecret(otpManager.generateSecret());
			oauth.setOtpRecoveryCodes(String.join(" ", otpManager.getRecoveryCodes()));
			oauth.addGroup(grp);
			createUser(oauth);
		}
		oAuth2Dao.update(oAuth2Dao.get(GSERVER_ID)
				.setClientId(GCLIENT_ID)
				.setClientSecret(GCLIENT_SECRET)
				.setEnabled(true)
			, null);
		Configuration cfg = cfgDao.get(CONFIG_OTP_ENABLED);
		cfg.setValueB(true);
		cfgDao.update(cfg, null);
		Configuration confOauth = cfgDao.forceGet(CONFIG_REGISTER_OAUTH);
		confOauth.setValueB(true);
		cfgDao.update(confOauth, null);
	}

	@AfterEach
	void teardown() {
		oAuth2Dao.update(oAuth2Dao.get(2L).setEnabled(false), null);
		Configuration cfg = cfgDao.get(CONFIG_OTP_ENABLED);
		cfg.setValueB(false);
		cfgDao.update(cfg, null);
		spyPatcher.destroy();
		spyPatcher = null;
	}

	private void doTestOtp(String otp, Runnable continuation) {
		assertTrue(tester.getComponentFromLastRenderedPage("otpDialog").isVisible(), "OTP is displayed");
		FormTester otpTester = tester.newFormTester("otpDialog:form");
		otpTester.setValue("otp", otp);
		otpTester.submit("submit");

		continuation.run();
	}

	private void doTestUserOtp(String otp, Runnable continuation) {
		tester.startPage(MainPage.class);
		tester.assertRenderedPage(SignInPage.class);

		FormTester formTester = tester.newFormTester("signin:signin");
		formTester.setValue("credentials:login", getLogin(OTP_USER_UUID));
		formTester.setValue("credentials:pass", createPass());
		formTester.submit("submit");

		doTestOtp(otp, continuation);
	}

	@Test
	void otpPageSignin() {
		tester.startPage(MainPage.class, new PageParameters()
				.add("login", getLogin(OTP_USER_UUID))
				.add("password", createPass())
		);
		assertFalse(((WebSession)tester.getSession()).isSignedIn(), "OTP user shouldn't signIn without OTP");
		tester.assertRenderedPage(SignInPage.class);
	}

	@Test
	void otpQr() {
		String qr = otpManager.getQr("email@local", GCLIENT_SECRET);
		assertTrue(qr.startsWith("data:image/png;base64,"), "Valid PNG should be generated: " + qr);
	}

	@Test
	void otpFallbackPositive() {
		User otp = userDao.getByLogin(getLogin(OTP_USER_UUID), User.Type.USER, null);
		assertNotNull(otp, "User must exist");
		doTestUserOtp(otp.getOtpRecoveryCodes().split(" ")[0], () -> {
			tester.assertNoErrorMessage();
			tester.assertRenderedPage(MainPage.class);
			WebSession ws = (WebSession)tester.getSession();
			assertTrue(ws.isSignedIn(), "Login should be successful");
		});
	}

	@Test
	void otpNegative() {
		doTestUserOtp(BAD_OTP_CODE, () -> {
			tester.assertRenderedPage(SignInPage.class);
			checkErrors(1);
			WebSession ws = (WebSession)tester.getSession();
			assertFalse(ws.isSignedIn(), "Login should be failed");
		});
	}

	@Test
	void otpFallbackNegative() {
		// non-numeric input that matches no recovery code goes through the fallback path
		doTestUserOtp(BAD_OTP_FALLBACK, () -> {
			tester.assertRenderedPage(SignInPage.class);
			checkErrors(1);
			WebSession ws = (WebSession)tester.getSession();
			assertFalse(ws.isSignedIn(), "Login should be failed");
		});
	}

	@Test
	void otpFallbackUsedOnce() {
		User otp = userDao.getByLogin(getLogin(OTP_USER_UUID), User.Type.USER, null);
		assertNotNull(otp, "User must exist");
		final String code = otp.getOtpRecoveryCodes().split(" ")[0];
		final int initial = otp.getOtpRecoveryCodes().split(" ").length;
		doTestUserOtp(code, () -> {
			tester.assertNoErrorMessage();
			tester.assertRenderedPage(MainPage.class);

			// recovery code is single-use
			User updated = userDao.getByLogin(getLogin(OTP_USER_UUID), User.Type.USER, null);
			List<String> remaining = Arrays.asList(updated.getOtpRecoveryCodes().split(" "));
			assertFalse(remaining.contains(code), "Recovery code must be removed after use");
			assertEquals(initial - 1, remaining.size(), "All other recovery codes must remain");
		});
	}

	private String getValidCode(User otp) throws CodeGenerationException {
		DefaultCodeVerifier verifier = getPrivateValue(otpManager, "codeVerifier", DefaultCodeVerifier.class);
		CodeGenerator codeGenerator = getPrivateValue(verifier, "codeGenerator", CodeGenerator.class);
		TimeProvider timeProvider = getPrivateValue(verifier, "timeProvider", TimeProvider.class);
		int timePeriod = getPrivateValue(verifier, "timePeriod", Integer.class);

		long currentBucket = Math.floorDiv(timeProvider.getTime(), timePeriod);
		return codeGenerator.generate(otp.getOtpSecret(), currentBucket);
	}

	@Test
	void otpPositive() throws Exception {
		User otp = userDao.getByLogin(getLogin(OTP_USER_UUID), User.Type.USER, null);
		doTestUserOtp(getValidCode(otp), () -> {
			tester.assertNoErrorMessage();
			tester.assertRenderedPage(MainPage.class);
			WebSession ws = (WebSession)tester.getSession();
			assertTrue(ws.isSignedIn(), "Login should be successful");
		});
	}

	private User doTestOauth() throws Exception {
		final OAuthServer s = oAuth2Dao.get(GSERVER_ID);
		mockDoRequest(s, spyPatcher.getSpy(UserManager.class), tokenJson(), infoJson(OAUTH_USER_UUID));
		oauthCallback(tester, clickOauth(tester, s), OAUTH_CODE_GOOD);

		assertNull(((WebSession)tester.getSession()).getOauthState(), "State must be dropped");
		User otp = userDao.getByLogin(getEmail(OAUTH_USER_UUID), User.Type.OAUTH, GSERVER_ID);
		assertNotNull(otp, "User must exist");
		return otp;
	}

	@Test
	void otpOauthPositive() throws Exception {
		User otp = doTestOauth();
		doTestOtp(getValidCode(otp), () -> {
			tester.assertNoErrorMessage();
			tester.assertRenderedPage(MainPage.class);
			WebSession ws = (WebSession)tester.getSession();
			assertTrue(ws.isSignedIn(), "Login should be successful");
		});
	}

	@Test
	void otpOauthFallbackPositive() throws Exception {
		User otp = doTestOauth();
		doTestOtp(otp.getOtpRecoveryCodes().split(" ")[0], () -> {
			tester.assertNoErrorMessage();
			tester.assertRenderedPage(MainPage.class);
			WebSession ws = (WebSession)tester.getSession();
			assertTrue(ws.isSignedIn(), "Login should be successful");
		});
	}

	@Test
	void otpOauthNegative() throws Exception {
		doTestOauth();
		doTestOtp(BAD_OTP_CODE, () -> {
			tester.assertRenderedPage(SignInPage.class);
			checkErrors(1);
			WebSession ws = (WebSession)tester.getSession();
			assertFalse(ws.isSignedIn(), "Login should be failed");
		});
	}

	@Test
	void otpOauthFallbackNegative() throws Exception {
		// non-numeric input that matches no recovery code goes through the fallback path
		doTestOauth();
		doTestOtp(BAD_OTP_FALLBACK, () -> {
			tester.assertRenderedPage(SignInPage.class);
			checkErrors(1);
			WebSession ws = (WebSession)tester.getSession();
			assertFalse(ws.isSignedIn(), "Login should be failed");
		});
	}
}
