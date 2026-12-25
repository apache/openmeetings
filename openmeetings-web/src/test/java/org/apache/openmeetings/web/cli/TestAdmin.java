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
package org.apache.openmeetings.web.cli;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.apache.commons.io.FileUtils.deleteQuietly;
import static org.apache.directory.server.constants.ServerDNConstants.ADMIN_SYSTEM_DN;
import static org.apache.directory.server.core.api.partition.PartitionNexus.ADMIN_PASSWORD_BYTES;
import static org.apache.openmeetings.cli.Admin.OM_HOME;
import static org.apache.openmeetings.core.ldap.LdapOptions.CONFIGKEY_LDAP_ADMIN_DN;
import static org.apache.openmeetings.core.ldap.LdapOptions.CONFIGKEY_LDAP_ADMIN_PASSWD;
import static org.apache.openmeetings.core.ldap.LdapOptions.CONFIGKEY_LDAP_AUTH_TYPE;
import static org.apache.openmeetings.core.ldap.LdapOptions.CONFIGKEY_LDAP_HOST;
import static org.apache.openmeetings.core.ldap.LdapOptions.CONFIGKEY_LDAP_IMPORT_QUERY;
import static org.apache.openmeetings.core.ldap.LdapOptions.CONFIGKEY_LDAP_PORT;
import static org.apache.openmeetings.core.ldap.LdapOptions.CONFIGKEY_LDAP_SEARCH_BASE;
import static org.apache.openmeetings.core.ldap.LdapOptions.CONFIGKEY_LDAP_SEARCH_SCOPE;
import static org.apache.openmeetings.db.util.ApplicationHelper.destroyApplication;
import static org.apache.openmeetings.util.OmFileHelper.getLdapConf;
import static org.apache.openmeetings.util.OmFileHelper.getOmHome;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_DEFAULT_LANG;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_REGISTER_FRONTEND;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_SMTP_PASS;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_SMTP_PORT;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_SMTP_SERVER;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_SMTP_SYSTEM_EMAIL;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_SMTP_TLS;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_SMTP_USER;
import static org.apache.openmeetings.util.OpenmeetingsVariables.DEFAULT_CONTEXT_NAME;
import static org.apache.openmeetings.util.OpenmeetingsVariables.getWicketApplicationName;
import static org.apache.openmeetings.util.OpenmeetingsVariables.setWicketApplicationName;
import static org.apache.openmeetings.web.AbstractOmServerTest.ADMIN_USERNAME;
import static org.apache.openmeetings.web.AbstractOmServerTest.EMAIL;
import static org.apache.openmeetings.web.AbstractOmServerTest.GROUP;
import static org.apache.openmeetings.web.AbstractOmServerTest.setOmHome;
import static org.apache.openmeetings.web.AbstractOmServerTest.USER_PASS;
import static org.apache.openmeetings.web.pages.install.TestInstall.resetH2Home;
import static org.apache.openmeetings.web.pages.install.TestInstall.setH2Home;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.zip.ZipFile;

import org.apache.directory.api.ldap.model.message.SearchScope;
import org.apache.directory.server.annotations.CreateLdapServer;
import org.apache.directory.server.annotations.CreateTransport;
import org.apache.directory.server.core.annotations.ApplyLdifFiles;
import org.apache.directory.server.core.annotations.CreateDS;
import org.apache.directory.server.core.annotations.CreatePartition;
import org.apache.directory.server.core.api.DirectoryService;
import org.apache.directory.server.core.integ.ApacheDSTestExtension;
import org.apache.directory.server.ldap.LdapServer;
import org.apache.directory.server.protocol.shared.transport.Transport;
import org.apache.openmeetings.cli.Admin;
import org.apache.openmeetings.cli.ExitException;
import org.apache.openmeetings.core.ldap.LdapLoginManager;
import org.apache.openmeetings.db.dao.basic.ConfigurationDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.dao.server.LdapConfigDao;
import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.entity.server.LdapConfig;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.db.util.ApplicationHelper;
import org.apache.openmeetings.util.OmFileHelper;
import org.apache.openmeetings.web.IsolatedTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

@IsolatedTest
@ExtendWith(ApacheDSTestExtension.class)
@CreateDS(name = "omDS",
	partitions = {
		@CreatePartition(name = "test", suffix = "dc=test,dc=openmeetings,dc=apache,dc=org")
	})
@CreateLdapServer(transports = { @CreateTransport(protocol = "LDAP", address = "localhost") })
@ApplyLdifFiles({"schema/users.ldif"})
public class TestAdmin {
	private static final String USER1 = "ldaptest1";
	private static final String USER2 = "ldaptest2";
	private static final String USER3 = "ldaptest3";
	private static final String LDAP_BASE = "dc=test,dc=openmeetings,dc=apache,dc=org";
	private static final String UPLOAD_REPORT = "Upload totally allocates";
	private static final String STREAM_REPORT = "Recordings allocates";
	private static final String LDAP_CFG = UUID.randomUUID().toString();
	private static final Properties LDAP_PROPS = new Properties();
	/** The class DirectoryService instance */
	public static DirectoryService classDirectoryService;
	/** The test DirectoryService instance */
	public static DirectoryService methodDirectoryService;
	/** The current DirectoryService instance */
	public static DirectoryService directoryService;
	/** The class LdapServer instance */
	public static LdapServer classLdapServer;
	/** The test LdapServer instance */
	public static LdapServer methodLdapServer;
	/** The current LdapServer instance */
	public static LdapServer ldapServer;
	/** The current revision */
	public static long revision = 0L;

	private File tempFolder;

	@BeforeAll
	static void prepare() {
		Transport t = classLdapServer.getTransports()[0];
		LDAP_PROPS.put(CONFIGKEY_LDAP_HOST, t.getAddress());
		LDAP_PROPS.put(CONFIGKEY_LDAP_PORT, String.valueOf(t.getPort()));
		LDAP_PROPS.put(CONFIGKEY_LDAP_ADMIN_DN, ADMIN_SYSTEM_DN);
		LDAP_PROPS.put(CONFIGKEY_LDAP_ADMIN_PASSWD, new String(ADMIN_PASSWORD_BYTES));
		LDAP_PROPS.put(CONFIGKEY_LDAP_SEARCH_BASE, LDAP_BASE);
		LDAP_PROPS.put(CONFIGKEY_LDAP_SEARCH_SCOPE, SearchScope.SUBTREE.name());
		LDAP_PROPS.put(CONFIGKEY_LDAP_AUTH_TYPE, LdapLoginManager.AuthType.SEARCHANDBIND.name());
		LDAP_PROPS.put(CONFIGKEY_LDAP_IMPORT_QUERY, "(objectClass=inetOrgPerson)");
	}

	@BeforeEach
	void setUp() throws Exception {
		setOmHome();
		tempFolder = Files.createTempDirectory("omtempdb").toFile();
		System.setProperty("user.dir", tempFolder.getCanonicalPath());
		System.setProperty(OM_HOME, getOmHome().getCanonicalPath());
		setH2Home(tempFolder);
		System.setProperty("context", UUID.randomUUID().toString());
	}

	@AfterEach
	void tearDown() throws Exception {
		resetH2Home();
		System.getProperties().remove(OM_HOME);
		destroyApplication();
		System.setProperty("context", DEFAULT_CONTEXT_NAME);
		setWicketApplicationName(DEFAULT_CONTEXT_NAME);
		deleteQuietly(tempFolder);
	}

	@FunctionalInterface
	private interface OutAction {
		void run() throws Exception;
	}

	private static String captureOut(OutAction action) throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		PrintStream orig = System.out;
		System.setOut(new PrintStream(out, true, UTF_8));
		try {
			action.run();
		} finally {
			System.setOut(orig);
		}
		return out.toString(UTF_8);
	}

	private static void checkError(String... args) throws Exception {
		Admin a = new Admin();
		assertThrows(ExitException.class, () -> a.process(args));
	}

	private static <T> T bean(Class<T> type) {
		return ApplicationHelper.getApplicationContext(1L).getBean(type);
	}

	private static String tempDb() throws IOException {
		return Files.createTempFile("omtempdb", null).toFile().getCanonicalPath();
	}

	private static File tempFile(String prefix) throws IOException {
		return Files.createTempFile(prefix, null).toFile();
	}

	private void shutdownJvm() {
		destroyApplication();
		//the next command runs in a new JVM, so the application name should be new too
		System.setProperty("context", UUID.randomUUID().toString());
	}

	private static long countDefaultBackups() {
		File[] files = getOmHome().listFiles((dir, name) -> name.startsWith("backup_") && name.endsWith(".zip"));
		return files == null ? 0 : files.length;
	}

	private static void performInstall(Admin admin, String... args) throws Exception {
		List<String> params = new ArrayList<>(List.of("-i"
				, "-tz", "Europe/Berlin"
				, "-email", EMAIL
				, "-group", GROUP
				, "-user", ADMIN_USERNAME
				, "--password", USER_PASS));
		for (String a : args) {
			params.add(a);
		}
		admin.process(params.toArray(new String[] {}));
	}

	@Test
	void testNoArgs() throws Exception {
		checkError();
	}

	@Test
	void testBadArgs() throws Exception {
		checkError("aaaa");
	}

	@Test
	void testUsage() throws Exception {
		String out = captureOut(() -> new Admin().process("-h"));
		assertTrue(out.contains("install"), "usage should describe the install command");
	}

	@Test
	void testInstallParamConflict() throws Exception {
		checkError("-v", "-i", "-file", "aaa", "-user", "bbb");
		checkError("-i", "-file", "aaa", "-email", "bbb");
		checkError("-i", "-file", "aaa", "-group", "bbb");
	}

	@Test
	void testNoContext() throws Exception {
		String ctx = System.getProperty("context");
		System.clearProperty("context");
		try {
			new Admin();
			assertEquals(DEFAULT_CONTEXT_NAME, getWicketApplicationName(), "missing 'context' property should fall back to the default name");
		} finally {
			System.setProperty("context", ctx);
		}
	}

	@Test
	void testNoOmHome() throws Exception {
		File orig = OmFileHelper.getOmHome();
		OmFileHelper.setOmHome((File) null);
		try {
			new Admin();
			File expected = new File(new File(System.getProperty(OM_HOME), "webapps"), getWicketApplicationName());
			assertEquals(expected, OmFileHelper.getOmHome(), "Admin should point OmFileHelper to the webapps directory");
		} finally {
			OmFileHelper.setOmHome(orig);
		}
	}

	@Test
	void testShortUser() throws Exception {
		checkError("-i", "-user", "ab", "-email", EMAIL, "-group", GROUP, "--password", USER_PASS, "-tz", "Europe/Berlin");
	}

	@Test
	void testBadEmail() throws Exception {
		checkError("-i", "-user", ADMIN_USERNAME, "-email", "not-an-email", "-group", GROUP, "--password", USER_PASS, "-tz", "Europe/Berlin");
	}

	@Test
	void testEmptyGroup() throws Exception {
		checkError("-i", "-user", ADMIN_USERNAME, "-email", EMAIL, "-group", "", "--password", USER_PASS, "-tz", "Europe/Berlin");
	}

	@Test
	void testMissingTz() throws Exception {
		checkError("-i", "-user", ADMIN_USERNAME, "-email", EMAIL, "-group", GROUP, "--password", USER_PASS);
	}

	@Test
	void testPasswordPrompt() throws Exception {
		InputStream origIn = System.in;
		try (ByteArrayInputStream bais = new ByteArrayInputStream((USER_PASS + "\n").getBytes(UTF_8))) {
			System.setIn(bais);
			new Admin().process("-i", "-tz", "Europe/Berlin", "-email", EMAIL, "-group", GROUP
					, "-user", ADMIN_USERNAME, "--db-name", tempDb());
		} finally {
			System.setIn(origIn);
		}
		assertTrue(bean(UserDao.class).count(ADMIN_USERNAME) > 0, "install should accept the password read from stdin");
	}

	@Test
	void testInstall() throws Exception {
		performInstall(new Admin(), "--db-name", tempDb());
		assertTrue(bean(UserDao.class).count(ADMIN_USERNAME) > 0, "default user should be created");
		ConfigurationDao cfgDao = bean(ConfigurationDao.class);
		assertTrue(cfgDao.getBool(CONFIG_REGISTER_FRONTEND, false), "frontend register should be allowed by default");
		assertTrue(bean(RoomDao.class).count() > 0, "default rooms should be created");
	}

	@Test
	void testInstallOptions() throws Exception {
		performInstall(new Admin(), "--db-name", tempDb()
				, "--system-email-address", "sys@test.org"
				, "--smtp-server", "smtp.test.org"
				, "--smtp-port", "2525"
				, "--email-auth-user", "authuser"
				, "--email-auth-pass", "authpass"
				, "--email-use-tls"
				, "--default-language", "2"
				, "--skip-default-objects"
				, "--disable-frontend-register");
		ConfigurationDao cfgDao = bean(ConfigurationDao.class);
		assertEquals("sys@test.org", cfgDao.getString(CONFIG_SMTP_SYSTEM_EMAIL, null));
		assertEquals("smtp.test.org", cfgDao.getString(CONFIG_SMTP_SERVER, null));
		assertEquals(2525, cfgDao.getInt(CONFIG_SMTP_PORT, -1));
		assertEquals("authuser", cfgDao.getString(CONFIG_SMTP_USER, null));
		assertEquals("authpass", cfgDao.getString(CONFIG_SMTP_PASS, null));
		assertTrue(cfgDao.getBool(CONFIG_SMTP_TLS, false), "email-use-tls should be persisted");
		assertEquals(2, cfgDao.getInt(CONFIG_DEFAULT_LANG, -1));
		assertFalse(cfgDao.getBool(CONFIG_REGISTER_FRONTEND, true), "frontend register should be disabled");
		assertEquals(0, bean(RoomDao.class).count(), "skip-default-objects should not create rooms");
	}

	@Test
	void testDropInstall() throws Exception {
		performInstall(new Admin(), "--db-name", tempDb(), "--drop");
		assertTrue(bean(UserDao.class).count(ADMIN_USERNAME) > 0, "install with drop should create the default user");
	}

	@Test
	void testInstallFromBackup() throws Exception {
		String db = tempDb();
		performInstall(new Admin(), "--db-name", db);
		File backup = tempFile("omtempbackup");
		shutdownJvm();
		new Admin().process("-b", "-file", backup.getCanonicalPath());
		shutdownJvm();
		new Admin().process("-i", "--db-name", db, "--force", "--drop", "-file", backup.getCanonicalPath());
		assertTrue(bean(UserDao.class).count(ADMIN_USERNAME) > 0, "install from backup should restore the default user");
		assertTrue(bean(RoomDao.class).count() > 0, "install from backup should restore the default rooms");
	}

	@Test
	void testInstallBackup() throws Exception {
		performInstall(new Admin(), "--db-name", tempDb());
		assertTrue(bean(UserDao.class).count(ADMIN_USERNAME) > 0, "install should create the default user");
		shutdownJvm();
		//backup with the default name
		long backups = countDefaultBackups();
		new Admin().process("-b");
		assertTrue(countDefaultBackups() > backups, "default backup should be created in the home directory");
		shutdownJvm();
		//backup to file
		File backup = tempFile("omtempbackup");
		new Admin().process("-b", "-file", backup.getCanonicalPath());
		assertTrue(backup.exists(), "backup Should be created");
		assertTrue(Files.size(backup.toPath()) > 0, "backup shouldn't be empty");
		try (ZipFile zf = new ZipFile(backup)) {
			assertNotNull(zf.getEntry("version.xml"), "backup should contain the version entry");
		}
	}

	@Test
	void testRestore() throws Exception {
		performInstall(new Admin(), "--db-name", tempDb());
		File backup = tempFile("omtempbackup");
		shutdownJvm();
		new Admin().process("-b", "-file", backup.getCanonicalPath());
		shutdownJvm();
		new Admin().dropDB();
		UserDao userDao = bean(UserDao.class);
		assertEquals(0, userDao.count(), "dropDB should leave an empty database");
		new Admin().process("-r", "-file", backup.getCanonicalPath());
		assertTrue(userDao.count(ADMIN_USERNAME) > 0, "restore should bring the default user back");
	}

	@Test
	void testFiles() throws Exception {
		performInstall(new Admin(), "--db-name", tempDb());
		File profile = new File(OmFileHelper.getUploadProfilesUserDir(99999L), "profile.png");
		assertTrue(profile.createNewFile());
		File importFile = new File(OmFileHelper.getUploadImportDir(), "orphan.txt");
		assertTrue(importFile.createNewFile());
		File fileItem = new File(OmFileHelper.getUploadFilesDir(), "orphan.bin");
		assertTrue(fileItem.createNewFile());
		File streamDir = new File(OmFileHelper.getStreamsDir(), "999");
		assertTrue(streamDir.mkdirs());
		assertTrue(new File(streamDir, "orphan.webm").createNewFile());

		String report = captureOut(() -> new Admin().process("-f"));
		assertTrue(report.contains(UPLOAD_REPORT), report);
		assertTrue(report.contains(STREAM_REPORT), report);

		new Admin().process("-f", "--cleanup");
		assertFalse(profile.getParentFile().exists(), "orphan profile should be cleaned up");
		assertFalse(importFile.exists(), "orphan import file should be cleaned up");
		assertFalse(fileItem.exists(), "orphan file item should be cleaned up");
		assertFalse(streamDir.exists(), "orphan stream should be cleaned up");
	}

	@Test
	void testFilesNoDb() throws Exception {
		String report = captureOut(() -> new Admin().process("-f"));
		assertTrue(report.contains(UPLOAD_REPORT), report);
		assertTrue(report.contains(STREAM_REPORT), report);
	}

	@Test
	void testLdapNoDomain() throws Exception {
		checkError("-l");
	}

	@Test
	void testLdapImport() throws Exception {
		performInstall(new Admin(), "--db-name", tempDb());
		LdapConfigDao ldapDao = bean(LdapConfigDao.class);
		File conf = getLdapConf(LDAP_CFG);
		Files.createDirectories(conf.getParentFile().toPath());
		Properties pp = new Properties();
		pp.putAll(LDAP_PROPS);
		try (OutputStream out = new FileOutputStream(conf)) {
			pp.store(out, "");
		}
		LdapConfig cfg = new LdapConfig();
		cfg.setName(LDAP_CFG);
		cfg.setActive(true);
		cfg.setConfigFileName(LDAP_CFG);
		cfg.setAddDomainToUserName(false);
		ldapDao.update(cfg, null);

		shutdownJvm();
		//print only should not create anything in the DB
		new Admin().process("-l", "-d", String.valueOf(cfg.getId()), "--print-only");
		assertEquals(0, bean(UserDao.class).count(USER1), "print-only should not import users");

		shutdownJvm();
		new Admin().process("-l", "-d", String.valueOf(cfg.getId()));
		UserDao userDao = bean(UserDao.class);
		assertEquals(1, userDao.count(USER1), "user 1 should be imported");
		assertEquals(1, userDao.count(USER2), "user 2 should be imported");
		assertEquals(1, userDao.count(USER3), "user 3 should be imported");
		User u = userDao.getByLogin(USER1, User.Type.LDAP, cfg.getId());
		assertNotNull(u, "imported user should be found by login");
		assertEquals("Ldap", u.getLastname(), "surname should be taken from the LDAP entry");
	}
}
