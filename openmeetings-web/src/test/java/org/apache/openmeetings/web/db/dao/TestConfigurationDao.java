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
package org.apache.openmeetings.web.db.dao;

import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_CHAT_SEND_ON_ENTER;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_CRYPT;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_MYROOMS_ENABLED;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_REGISTER_FRONTEND;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_SIP_ENABLED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.util.List;
import java.util.stream.Stream;

import jakarta.inject.Inject;
import jakarta.persistence.NoResultException;

import org.apache.openmeetings.db.dao.basic.ConfigurationDao;
import org.apache.openmeetings.db.entity.basic.Configuration;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.apache.wicket.extensions.markup.html.repeater.util.SortParam;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class TestConfigurationDao extends AbstractOmServerTest {
	@Inject
	private ConfigurationDao cfgDao;

	@Test
	void getStringTest() {
		String key = "tcfg-str-" + RND.nextInt();
		String val = "val-" + RND.nextInt();
		Configuration c = new Configuration();
		c.setKey(key);
		c.setValue(val);
		c = cfgDao.update(c, 1L);
		assertNotNull(c.getId());

		assertEquals(key, cfgDao.get(key).getKey());
		assertEquals(val, cfgDao.getString(key, "def"));
		assertNull(cfgDao.get("tcfg-no-such"));
		assertEquals("def", cfgDao.getString("tcfg-no-such", "def"));
		List<Configuration> list = cfgDao.get(key, "tcfg-no-such");
		assertEquals(c.getId(), list.get(0).getId());
		assertNull(list.get(1));
		assertEquals(c.getId(), cfgDao.get(c.getId()).getId());
		assertEquals(val, cfgDao.forceGet(key).getValue());
		assertNull(cfgDao.forceGet("tcfg-no-such"));
	}

	@Test
	void typedGettersTest() {
		String numKey = "tcfg-num-" + RND.nextInt();
		Configuration num = new Configuration();
		num.setKey(numKey);
		num.setValue("42");
		cfgDao.update(num, 1L);
		assertEquals(42L, cfgDao.getLong(numKey, 0L));
		assertEquals(42, cfgDao.getInt(numKey, 0));

		String boolKey = "tcfg-bool-" + RND.nextInt();
		Configuration b = new Configuration();
		b.setKey(boolKey);
		b.setValueB(true);
		cfgDao.update(b, 1L);
		assertTrue(cfgDao.getBool(boolKey, false));

		// unparseable values fall back to the default
		String badKey = "tcfg-bad-" + RND.nextInt();
		Configuration bad = new Configuration();
		bad.setKey(badKey);
		bad.setValue("no-number");
		cfgDao.update(bad, 1L);
		assertEquals(0L, cfgDao.getLong(badKey, 0L));
		assertEquals(0, cfgDao.getInt(badKey, 0));
		assertFalse(cfgDao.getBool(badKey, false));
		assertEquals(7L, cfgDao.getLong("tcfg-no-such", 7L));
	}

	@Test
	void updateAndDeleteTest() {
		String key = "tcfg-del-" + RND.nextInt();
		Configuration c = new Configuration();
		c.setKey(key);
		c.setValue("v1");
		c = cfgDao.update(c, 1L);
		// merge path sets the acting user
		c.setValue("v2");
		Configuration merged = cfgDao.update(c, 1L);
		assertEquals("v2", merged.getValue());
		assertEquals(1L, merged.getUser().getId());
		assertEquals("v2", cfgDao.getString(key, null));

		long before = cfgDao.count();
		cfgDao.delete(c, 1L);
		assertEquals(before - 1, cfgDao.count());
		assertNull(cfgDao.get(key));
		final long id = c.getId();
		assertThrows(NoResultException.class, () -> cfgDao.get(id));
		// forceGet ignores the deleted flag
		assertNotNull(cfgDao.forceGet(key));
	}

	@Test
	void cryptGuardTest() {
		Configuration c = new Configuration();
		c.setKey(CONFIG_CRYPT);
		// not a known crypt class: neither delete nor save is allowed
		cfgDao.delete(c, 1L);
		assertNull(c.getId());
		cfgDao.update(c, 1L);
		assertNull(c.getId());
	}

	static Stream<Arguments> provideConfigPairs() {
		return Stream.of(
			arguments(CONFIG_CHAT_SEND_ON_ENTER, false)
			, arguments(CONFIG_MYROOMS_ENABLED, true)
			, arguments(CONFIG_REGISTER_FRONTEND, true)
			, arguments(CONFIG_SIP_ENABLED, false)
		);
	}

	@ParameterizedTest
	@MethodSource("provideConfigPairs")
	void reloadNoopTest(String cfgKey, boolean value) {
		// re-save seeded keys with their defaults to exercise the reload branches
		Configuration c = cfgDao.forceGet(cfgKey);
		c.setValueB(value);
		cfgDao.update(c, 1L);
		assertEquals(value, cfgDao.getBool(cfgKey, false));
	}

	@Test
	void searchAndCountTest() {
		String key = "tcfg-search-" + RND.nextInt();
		Configuration c = new Configuration();
		c.setKey(key);
		c.setValue("val-" + RND.nextInt());
		c = cfgDao.update(c, 1L);
		final long id = c.getId();

		assertTrue(cfgDao.count() >= 1);
		assertTrue(cfgDao.count(key) >= 1);
		assertTrue(cfgDao.get(key, 0L, 100L, null).stream()
				.anyMatch(x -> x.getId().equals(id)));
		assertTrue(cfgDao.get(null, 0L, 100L, new SortParam<>("key", true)).stream()
				.anyMatch(x -> x.getId().equals(id)));
		// get(search, ...) includes deleted rows, so count() underestimates the scan size
		assertTrue(cfgDao.get(null, 0L, cfgDao.count() + 1000L, null).stream()
				.anyMatch(x -> x.getId().equals(id)));
	}
}
