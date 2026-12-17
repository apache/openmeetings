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
package org.apache.openmeetings.web.cli;

import static org.apache.openmeetings.cli.ConnectionPropertiesPatcher.updateUrl;
import static org.apache.openmeetings.web.AbstractOmServerTest.setOmHome;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TimeZone;

import org.apache.openmeetings.cli.ConnectionPropertiesPatcher;
import org.apache.openmeetings.web.IsolatedTest;
import org.apache.openmeetings.util.ConnectionProperties;
import org.apache.openmeetings.util.OmFileHelper;
import org.apache.openmeetings.util.ConnectionProperties.DbType;
import org.apache.wicket.request.Url;
import org.apache.wicket.request.mapper.parameter.PageParameters;
import org.apache.wicket.request.mapper.parameter.PageParametersEncoder;
import org.apache.wicket.util.string.StringValue;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

@IsolatedTest
class TestPatcher {
	private static final String HOST = "myhost";
	private static final String PORT = "6666";
	private static final String DB = "mydb";
	private static final String USER = "myuser";
	private static final String PASS = "mypass";
	private static String ORIG_DIR;

	@BeforeAll
	static void setUp(@TempDir Path tempDir) throws Exception {
		ORIG_DIR = System.getProperty("om.home", ".");
		setOmHome();
		Path metaDir = tempDir.resolve("WEB-INF/classes/META-INF");
		Files.createDirectories(metaDir);
		for (DbType dbType : DbType.values()) {
			File source = OmFileHelper.getPersistence(dbType);
			Files.copy(source.toPath(), metaDir.resolve(source.getName()));
		}
		System.setProperty("om.home", tempDir.toString());
		setOmHome();
	}

	private static DbType[] listDbTypes() {
		return DbType.values();
	}

	@ParameterizedTest
	@MethodSource("listDbTypes")
	void test(DbType dbType) throws Exception {
		ConnectionProperties props = ConnectionPropertiesPatcher.patch(dbType, HOST, PORT, DB, USER, PASS);
		assertEquals(dbType, props.getDbType(), "DB type should match");
		assertTrue(props.getURL().startsWith("jdbc:"), "Proper prefix: " + props.getURL());
		if (DbType.MYSQL == dbType) {
			Url url = Url.parse(props.getURL());
			PageParameters pp = new PageParametersEncoder().decodePageParameters(url);
			StringValue tz = pp.get("serverTimezone");
			assertEquals(TimeZone.getDefault().getID(), tz.toString(), "serverTimezone parameter is mandatory for MySql");
			assertTrue(props.getURL().startsWith("jdbc:mysql://" + HOST + ":" + PORT + "/" + DB), "Proper Mysql prefix");
		}
	}

	@ParameterizedTest
	@MethodSource("listDbTypes")
	void testPatchWritesDefaultPersistence(DbType dbType) throws Exception {
		ConnectionPropertiesPatcher.patch(dbType, HOST, PORT, DB, USER, PASS);
		ConnectionProperties patched = ConnectionPropertiesPatcher.getConnectionProperties(OmFileHelper.getPersistence());
		assertEquals(dbType, patched.getDbType(), "DB type should survive round-trip");
		assertEquals(USER, patched.getLogin(), "Login should be persisted");
		assertEquals(PASS, patched.getPassword(), "Password should be persisted");
		switch (dbType) {
			case MYSQL ->
				assertTrue(patched.getURL().startsWith("jdbc:mysql://" + HOST + ":" + PORT + "/" + DB), "Proper Mysql prefix: " + patched.getURL());
			case H2 -> assertEquals("jdbc:h2:" + DB, patched.getURL());
			case DB2 -> assertEquals("jdbc:db2://" + HOST + ":" + PORT + "/" + DB, patched.getURL());
			case MSSQL -> assertEquals("jdbc:sqlserver://" + HOST + ":" + PORT + ";databaseName=" + DB, patched.getURL());
			case ORACLE -> assertEquals("jdbc:oracle:thin:@" + HOST + ":" + PORT + ":" + DB, patched.getURL());
			case POSTGRESQL -> assertEquals("jdbc:postgresql://" + HOST + ":" + PORT + "/" + DB, patched.getURL());
		}
	}

	@ParameterizedTest
	@MethodSource("listDbTypes")
	void testDefaultPortAndDb(DbType dbType) {
		ConnectionProperties props = new ConnectionProperties();
		props.setDbType(dbType);
		props.setURL("jdbc:" + dbType.dbName() + "://localhost/old");
		updateUrl(props, HOST, null, null);
		switch (dbType) {
			case MYSQL -> {
				assertTrue(props.getURL().startsWith("jdbc:mysql://" + HOST + ":3306/openmeetings"), "Proper Mysql prefix: " + props.getURL());
				assertTrue(props.getURL().contains("serverTimezone="), "serverTimezone attr");
			}
			case H2 -> assertEquals("jdbc:h2:./openmeetings", props.getURL());
			case DB2 -> assertEquals("jdbc:db2://" + HOST + ":50000/openmeet", props.getURL());
			case MSSQL -> assertEquals("jdbc:sqlserver://" + HOST + ":1433;databaseName=openmeetings", props.getURL());
			case ORACLE -> assertEquals("jdbc:oracle:thin:@" + HOST + ":1521:openmeetings", props.getURL());
			case POSTGRESQL -> assertEquals("jdbc:postgresql://" + HOST + ":5432/openmeetings", props.getURL());
		}
	}

	@Test
	void testOracleSid() {
		ConnectionProperties props = new ConnectionProperties();
		props.setDbType(DbType.ORACLE);
		props.setURL("jdbc:oracle:thin:@localhost:1521:old");
		updateUrl(props, HOST, PORT, "/sid123");
		assertEquals("jdbc:oracle:thin:@" + HOST + ":" + PORT + "/sid123", props.getURL());
	}

	@Test
	void testH2Suffix() {
		ConnectionProperties props = new ConnectionProperties();
		props.setDbType(DbType.H2);
		props.setURL("jdbc:h2:./old;DB_CLOSE_DELAY=-1");
		updateUrl(props, HOST, PORT, DB);
		assertEquals("jdbc:h2:" + DB + ";DB_CLOSE_DELAY=-1", props.getURL());
	}

	@Test
	void testMysqlKeepsExistingTimezone() {
		ConnectionProperties props = new ConnectionProperties();
		props.setDbType(DbType.MYSQL);
		props.setURL("jdbc:mysql://localhost:3306/old?serverTimezone=UTC");
		updateUrl(props, HOST, PORT, DB);
		assertTrue(props.getURL().startsWith("jdbc:mysql://" + HOST + ":" + PORT + "/" + DB), "Proper Mysql prefix: " + props.getURL());
		assertTrue(props.getURL().contains("serverTimezone=UTC"), "existing serverTimezone should be kept: " + props.getURL());
	}

	@Test
	void testMysqlWithoutJdbcPrefix() {
		ConnectionProperties props = new ConnectionProperties();
		props.setDbType(DbType.MYSQL);
		props.setURL("mysql://localhost:3306/old");
		updateUrl(props, HOST, PORT, DB);
		assertTrue(props.getURL().startsWith("jdbc:mysql://" + HOST + ":" + PORT + "/" + DB), "Proper Mysql prefix: " + props.getURL());
	}

	@AfterAll
	static void cleanup() throws IOException {
		System.setProperty("om.home", ORIG_DIR);
		setOmHome();
	}
}
