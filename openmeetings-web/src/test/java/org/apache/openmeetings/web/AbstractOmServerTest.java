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
package org.apache.openmeetings.web;

import static java.util.UUID.randomUUID;
import static org.apache.openmeetings.db.util.ApplicationHelper.ensureApplication;
import static org.apache.openmeetings.test.Utils.getTestCoordinates;
import static org.apache.openmeetings.util.ImportHelper.getPrivateValue;
import static org.apache.openmeetings.util.OpenmeetingsVariables.DEFAULT_CONTEXT_NAME;
import static org.apache.openmeetings.util.OpenmeetingsVariables.getCryptClassName;
import static org.apache.openmeetings.util.OpenmeetingsVariables.getWicketApplicationName;
import static org.apache.openmeetings.util.OpenmeetingsVariables.setWicketApplicationName;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.spy;

import java.io.Serializable;
import java.lang.reflect.Field;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;

import org.apache.openmeetings.db.dao.basic.ConfigurationDao;
import org.apache.openmeetings.db.dao.calendar.AppointmentDao;
import org.apache.openmeetings.db.dao.label.LabelDao;
import org.apache.openmeetings.db.dao.user.GroupDao;
import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.user.Address;
import org.apache.openmeetings.db.entity.user.Group;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.installation.ImportInitvalues;
import org.apache.openmeetings.installation.InstallationConfig;
import org.apache.openmeetings.web.app.Application;
import org.apache.openmeetings.web.app.OtpManager;
import org.apache.openmeetings.util.CalendarHelper;
import org.apache.openmeetings.util.OmFileHelper;
import org.apache.tomcat.util.scan.Constants;
import org.apache.wicket.application.IComponentInstantiationListener;
import org.apache.wicket.injection.IFieldValueFactory;
import org.apache.wicket.spring.injection.annot.AnnotProxyFieldValueFactory;
import org.apache.wicket.spring.injection.annot.SpringComponentInjector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;

import jakarta.inject.Inject;

@SpringJUnitWebConfig(locations={"classpath:applicationContext.xml"})
@RegularTest
public abstract class AbstractOmServerTest {
	private static final Logger log = LoggerFactory.getLogger(AbstractOmServerTest.class);
	private static final String TIME_ZONE = "Europe/Berlin";
	public static final String ADMIN_USERNAME = "admin";
	public static final String REGULAR_USERNAME = "user";
	public static final String SOAP_USERNAME = "soap";
	protected static final String GROUP_ADMIN_USERNAME = "groupAdmin";
	public static final String USER_PASS = "Q!w2e3r4t5";
	public static final String GROUP = "smoketest";
	public static final String EMAIL = "junit@openmeetings.apache.org";
	public static final String UNIT_TEST_ARAB_EXT_TYPE = "النُّجُومُ الخَمْسَةِ";
	public static final Random RND = new Random();
	public static final String OTP_USER_UUID = randomUUID().toString();

	@Inject
	protected ApplicationContext ctx;
	@Inject
	protected AppointmentDao appointmentDao;
	@Inject
	protected UserDao userDao;
	@Inject
	protected GroupDao groupDao;
	@Inject
	private ImportInitvalues importInitvalues;
	@Inject
	protected ConfigurationDao cfgDao;
	@Inject
	protected Application app;

	@BeforeAll
	public static void init() {
		setOmHome();
		System.setProperty(Constants.SKIP_JARS_PROPERTY, "*");
		LabelDao.initLanguageMap();
		if (LabelDao.getLanguages().isEmpty()) {
			fail("Failed to set languages");
		}
	}

	@BeforeEach
	public void serverSetup(TestInfo testInfo) throws Exception {
		if (app.getName() == null) {
			app.setName(DEFAULT_CONTEXT_NAME);
		}
		if (getWicketApplicationName() == null) {
			setWicketApplicationName(app.getName());
		}
		ensureApplication();
		ensureSchema(userDao, importInitvalues);
		log.info("Test started: {} ---", getTestCoordinates(testInfo));
	}

	@AfterEach
	void tearDown(TestInfo testInfo) {
		log.info(" --- test finished: {}", getTestCoordinates(testInfo));
	}

	public static void setOmHome() {
		String webappsDir = System.getProperty("om.home", ".");
		OmFileHelper.setOmHome(webappsDir);
		if (!OmFileHelper.getOmHome().exists() || !OmFileHelper.getOmHome().isDirectory()) {
			fail("Invalid directory is specified as OM HOME: " + webappsDir);
		}
	}

	public static void ensureSchema(UserDao userDao, ImportInitvalues importInitvalues) throws Exception {
		if (userDao.count() < 1) {
			makeDefaultScheme(importInitvalues);
			log.info("Default scheme created successfully");
		} else {
			log.info("Default scheme already created");
		}
		assertNotNull(getCryptClassName(), "Crypt class name should not be null");
	}

	public Appointment getAppointment() {
		Date start = new Date();
		Date end = new Date();
		end.setTime(start.getTime() + CalendarHelper.ONE_HOUR);
		return getAppointment(start, end);
	}

	public Appointment getAppointment(Date start, Date end) {
		return getAppointment(userDao.get(1L), start, end);
	}

	public Appointment getAppointment(User owner, Date start, Date end) {
		return getAppointment(owner, null, start, end);
	}

	public static Appointment getAppointment(User owner, Room r, Date start, Date end) {
		// add new appointment
		Appointment ap = new Appointment();

		ap.setTitle("appointmentName");
		ap.setLocation("appointmentLocation");

		ap.setStart(start);
		ap.setEnd(end);
		ap.setDescription("appointmentDescription");
		ap.setInserted(new Date());
		ap.setDeleted(false);
		ap.setIsDaily(false);
		ap.setIsWeekly(false);
		ap.setIsMonthly(false);
		ap.setIsYearly(false);
		ap.setPasswordProtected(false);

		ap.setOwner(owner);
		ap.setConnectedEvent(false);

		if (ap.getReminder() == null) {
			ap.setReminder(Appointment.Reminder.NONE);
		}

		if (r == null) {
			r = new Room();
			r.setType(Room.Type.CONFERENCE);
			r.setAppointment(true);
		}
		ap.setRoom(r);
		return ap;
	}

	public static Appointment createAppointment(AppointmentDao appointmentDao, Appointment ap) {
		assertNotNull(appointmentDao, "Can't access to appointment dao implimentation");
		// add new appointment
		ap = appointmentDao.update(ap, null, false);
		assertNotNull(ap.getId(), "Can't add appointment");
		return ap;
	}

	public Appointment createAppointment(Appointment ap) {
		return createAppointment(appointmentDao, ap);
	}

	public User getUser() {
		return getUser(randomUUID().toString());
	}

	public static String getLogin(String uid) {
		return "login" + uid;
	}

	protected static String getEmail(String uid) {
		return String.format("email%s@local", uid);
	}

	protected static String getFirstname(String uid) {
		return "firstname" + uid;
	}

	protected static String getLastname(String uid) {
		return "lastname" + uid;
	}

	public static String createPass() {
		return "pass1_!@#$%_A";
	}

	public static User getUser(String uuid) {
		User u = new User();
		// add user
		u.setFirstname(getFirstname(uuid));
		u.setLastname(getLastname(uuid));
		u.setLogin(getLogin(uuid));
		u.setAddress(new Address());
		u.getAddress().setEmail(getEmail(uuid));
		u.setRights(UserDao.getDefaultRights());
		u.setTimeZoneId("Asia/Bangkok");
		u.updatePassword(createPass());
		u.setLanguageId(1L);
		return u;
	}

	public User createUser() {
		return createUser(randomUUID().toString());
	}

	public User createUser(String uuid) {
		return createUser(getUser(uuid));
	}

	public static User createUser(UserDao userDao, User u) {
		u = userDao.update(u, null);
		assertNotNull(u, "Can't add user");
		return u;
	}

	public User createUser(User u) {
		return createUser(userDao, u);
	}

	private static void makeDefaultScheme(ImportInitvalues importInitvalues) throws Exception {
		InstallationConfig cfg = new InstallationConfig();
		cfg.setUsername(ADMIN_USERNAME);
		cfg.setPassword(USER_PASS);
		cfg.setEmail(EMAIL);
		cfg.setGroup(GROUP);
		cfg.setTimeZone(TIME_ZONE);
		importInitvalues.loadAll(cfg, false);
		// regular user
		importInitvalues.createSystemUser(getUser(randomUUID().toString()), GROUP, REGULAR_USERNAME, USER_PASS, false, null);

		// soap user
		importInitvalues.createSystemUser(getUser(randomUUID().toString()), GROUP, SOAP_USERNAME, USER_PASS, false, u -> {
			u.getRights().remove(User.Right.ROOM);
			u.getRights().remove(User.Right.DASHBOARD);
			u.getRights().add(User.Right.SOAP);
		});

		// group admin
		importInitvalues.createSystemUser(getUser(randomUUID().toString()), GROUP, GROUP_ADMIN_USERNAME, USER_PASS, true, null);
	}

	public User getContact(String uuid, Long ownerId) {
		return userDao.getContact("email" + uuid, "firstname" + uuid, "lastname" + uuid, ownerId);
	}

	public User createUserContact(Long ownerId) {
		return createUserContact(getContact(randomUUID().toString(), ownerId), ownerId);
	}

	public User createUserContact(User user, Long ownerId) {
		user = userDao.update(user, ownerId);
		assertNotNull(user, "Cann't add user");
		return user;
	}

	public static void createOtpUser(UserDao userDao, GroupDao groupDao, OtpManager otpManager) {
		if (userDao.getByLogin(getLogin(OTP_USER_UUID), User.Type.USER, null) == null) {
			Group grp = groupDao.get(GROUP);
			User otp = createUser(userDao, getUser(OTP_USER_UUID));
			otp.setOtpSecret(otpManager.generateSecret());
			otp.setOtpRecoveryCodes(String.join(" ", otpManager.getRecoveryCodes()));
			otp.addGroup(grp);
			userDao.update(otp, otp.getId());
		}
	}

	protected class SpyPatcher implements Serializable {
		private transient Map<Class<?>, Object> spies = new HashMap<>();
		private transient SpringComponentInjector appSpringInjector = null;
		private transient SpringComponentInjector patchedSpringInjector = null;
		private transient IFieldValueFactory appValueFactory;
		private transient IFieldValueFactory patchedValueFactory = new AnnotProxyFieldValueFactory(() ->  ctx, true) {
			@Override
			public Object getFieldValue(final Field field, final Object fieldOwner) {
				Object spy = getSpy(field.getType());
				if (spy != null) {
					return spy;
				} else {
					return appValueFactory.getFieldValue(field, fieldOwner);
				}
			}
		};

		public SpyPatcher(Object ...objects) {
			if (objects != null) {
				for (Object o : objects) {
					spies.put(o.getClass(), spy(o));
				}
			}
			patchedSpringInjector = new SpringComponentInjector(app, ctx, true) {
				@Override
				protected void inject(final Object object, final IFieldValueFactory factory) {
					super.inject(object, patchedValueFactory);
				}
			};
			for (Iterator<IComponentInstantiationListener> it = app.getComponentInstantiationListeners().iterator(); it.hasNext();) {
				IComponentInstantiationListener item = it.next();
				if (item instanceof SpringComponentInjector s) {
					appSpringInjector = s;
					break;
				}
			}
			appValueFactory = getPrivateValue(appSpringInjector, "fieldValueFactory", IFieldValueFactory.class);
			app.getComponentInstantiationListeners().remove(appSpringInjector);
			app.getComponentInstantiationListeners().add(patchedSpringInjector);
		}

		@SuppressWarnings("unchecked")
		public <T> T getSpy(Class<T> clazz) {
			return (T)spies.get(clazz);
		}

		public void destroy() {
			app.getComponentInstantiationListeners().remove(patchedSpringInjector);
			app.getComponentInstantiationListeners().add(appSpringInjector);
			spies.clear();
		}
	}
}
