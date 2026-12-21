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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

import org.apache.openmeetings.db.dao.label.LabelDao;
import org.apache.openmeetings.db.entity.label.OmLanguage;
import org.apache.openmeetings.db.entity.label.StringLabel;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.apache.wicket.extensions.markup.html.repeater.util.SortParam;
import org.junit.jupiter.api.Test;

class TestLabelDao extends AbstractOmServerTest {
	private static final Locale GERMAN = Locale.GERMAN;

	private static final String UPLOAD_XML = """
			<?xml version="1.0" encoding="UTF-8"?>
			<!DOCTYPE properties SYSTEM "http://java.sun.com/dtd/properties.dtd">
			<properties>
				<entry key="tld-uploaded">value</entry>
			</properties>
			""";

	@Test
	void languagesTest() {
		OmLanguage en = LabelDao.getLanguage(null);
		assertEquals(1L, en.getId());
		assertEquals(Locale.ENGLISH, LabelDao.getLocale(1L));
		assertEquals(Locale.GERMAN, LabelDao.getLanguage(2L).getLocale());
		assertTrue(LabelDao.getLanguages().size() > 2);
		assertEquals(2L, LabelDao.getLanguage(Locale.GERMAN, 1L).longValue());
		assertEquals(1L, LabelDao.getLanguage(Locale.forLanguageTag("un"), 1L).longValue());
		assertNotNull(LabelDao.getString("4", 1L));
	}

	@Test
	void fileNameTest() {
		assertEquals("Application.properties.xml", LabelDao.getLabelFileName(Locale.ENGLISH));
		assertEquals("Application_de.properties.xml", LabelDao.getLabelFileName(GERMAN));
		assertEquals("Application_pt_BR.properties.xml", LabelDao.getLabelFileName(Locale.forLanguageTag("pt-BR")));
	}

	@Test
	void labelCrudTest() throws Exception {
		long count = LabelDao.count(GERMAN, null);
		assertTrue(count > 0);
		assertTrue(LabelDao.count(GERMAN, "Einstellungen") >= 1);
		assertEquals(10, LabelDao.get(GERMAN, null, 0L, 10L, null).size());
		assertTrue(LabelDao.get(GERMAN, "Einstellungen", 0L, 100L, null).stream()
				.anyMatch(l -> l.getKey().equals("4")));

		// key sort: numeric and non-numeric keys compare inconsistently, so only check paging and that ascending/descending differ
		List<StringLabel> byKeyAsc = LabelDao.get(GERMAN, null, 0L, 10L, new SortParam<>(LabelDao.KEY_ATTR, true));
		List<StringLabel> byKeyDesc = LabelDao.get(GERMAN, null, 0L, 10L, new SortParam<>(LabelDao.KEY_ATTR, false));
		assertEquals(10, byKeyAsc.size());
		assertNotEquals(byKeyAsc, byKeyDesc);
		List<StringLabel> byValue = LabelDao.get(GERMAN, null, 0L, 20L, new SortParam<>("value", true));
		for (int i = 1; i < byValue.size(); i++) {
			assertTrue(byValue.get(i - 1).getValue().compareTo(byValue.get(i).getValue()) <= 0);
		}

		// persist a label then remove it again
		StringLabel l = new StringLabel("tld-" + RND.nextInt(), "tld-value-" + RND.nextInt());
		LabelDao.update(GERMAN, l);
		assertTrue(LabelDao.get(GERMAN, l.getValue(), 0L, 100L, null).stream()
				.anyMatch(x -> x.getKey().equals(l.getKey())));
		LabelDao.delete(GERMAN, l);
		assertFalse(LabelDao.get(GERMAN, l.getValue(), 0L, 100L, null).stream()
				.anyMatch(x -> x.getKey().equals(l.getKey())));
	}

	@Test
	void uploadAndDeleteLocaleTest() throws Exception {
		Locale l = Locale.forLanguageTag("tt");
		LabelDao.upload(l, new ByteArrayInputStream(UPLOAD_XML.getBytes(StandardCharsets.UTF_8)));
		assertEquals(1, LabelDao.count(l, "tld-uploaded"));
		assertTrue(LabelDao.get(l, "tld-uploaded", 0L, 10L, null).stream()
				.anyMatch(x -> x.getKey().equals("tld-uploaded")));
		LabelDao.delete(l);
		assertEquals(0, LabelDao.count(l, null));
	}

	@Test
	void unsupportedTest() {
		LabelDao dao = new LabelDao();
		StringLabel e = new StringLabel("k", "v");
		assertThrows(UnsupportedOperationException.class, () -> dao.get(1L));
		assertThrows(UnsupportedOperationException.class, () -> dao.get((Long)1L));
		assertThrows(UnsupportedOperationException.class, () -> dao.get(0L, 10L));
		assertThrows(UnsupportedOperationException.class, () -> dao.get("s", 0L, 10L, null));
		assertThrows(UnsupportedOperationException.class, dao::count);
		assertThrows(UnsupportedOperationException.class, () -> dao.count("s"));
		assertThrows(UnsupportedOperationException.class, () -> dao.update(e, 1L));
		assertThrows(UnsupportedOperationException.class, () -> dao.delete(e, 1L));
	}
}
