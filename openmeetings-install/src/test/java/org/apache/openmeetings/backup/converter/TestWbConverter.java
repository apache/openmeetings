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
package org.apache.openmeetings.backup.converter;

import static java.nio.file.Files.copy;
import static java.nio.file.Files.writeString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;

import org.apache.openmeetings.db.dto.room.Whiteboard;
import org.apache.openmeetings.db.entity.file.FileItem;
import org.apache.openmeetings.util.OmFileHelper;
import org.apache.openmeetings.util.OpenmeetingsVariables;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.openjson.JSONArray;
import com.github.openjson.JSONObject;

class TestWbConverter {
	private static final String HASH = "hash1";
	private static final String WML = "/wb.wml";

	@TempDir
	Path tmp;

	@BeforeEach
	void setUp() throws IOException {
		OmFileHelper.setOmHome(tmp.toFile());
		Path target = OmFileHelper.getUploadWmlDir().toPath().resolve(HASH + "." + OmFileHelper.EXTENSION_WML);
		try (InputStream is = TestWbConverter.class.getResourceAsStream(WML)) {
			copy(is, target);
		}
	}

	@Test
	void testConvert1() {
		Whiteboard wb = WbConverter.convert(item(HASH));
		assertEquals(140, wb.getWidth(), "max of left+width");
		assertEquals(110, wb.getHeight(), "max of top+height");
		List<JSONObject> items = wb.list();
		assertEquals(9, items.size(), "dup uid, empty entry and unknown type are skipped");

		JSONObject text = byType(items, "i-text");
		assertEquals("Hello", text.getString("text"), "dup with same uid is not added");
		assertEquals(14, text.getLong("fontSize"));
		assertEquals("#FF0000", text.getString("stroke"));
		assertEquals("#FF0000", text.getString("fill"));
		assertEquals("bold", text.getString("fontWeight"));
		assertEquals(10, text.getDouble("left"), 0);
		assertEquals(20, text.getDouble("top"), 0);
		assertEquals(0, text.getLong(Whiteboard.ATTR_SLIDE));

		JSONObject path = byType(items, "path");
		assertEquals("#333333", path.getString("stroke"));
		assertEquals(2, path.getLong("strokeWidth"));
		assertEquals(100, path.getLong("opacity"));
		JSONArray pathArr = path.getJSONArray("path");
		assertEquals(3, pathArr.length());
		assertEquals("M", pathArr.getJSONArray(0).getString(0));
		assertEquals("Q", pathArr.getJSONArray(1).getString(0));
		assertEquals("L", pathArr.getJSONArray(2).getString(0));
	}

	@Test
	void testConvert2() {
		Whiteboard wb = WbConverter.convert(item(HASH));
		List<JSONObject> items = wb.list();
		JSONObject line = byType(items, "line");
		assertEquals("#0000FF", line.getString("stroke"));
		assertEquals(50, line.getDouble("x2"), 0);
		assertEquals(50, line.getDouble("y2"), 0);

		JSONObject rect = byType(items, "rect");
		assertEquals("#00FF00", rect.getString("stroke"));
		assertEquals("#FFFF00", rect.getString("fill"));
		assertEquals(120, rect.getDouble(Whiteboard.ATTR_WIDTH), 0);
		assertEquals(80, rect.getDouble(Whiteboard.ATTR_HEIGHT), 0);

		JSONObject ellipse = byType(items, "ellipse");
		assertEquals(20, ellipse.getDouble("rx"), 0);
		assertEquals(10, ellipse.getDouble("ry"), 0);

		JSONObject clip = byType(items, "image");
		assertEquals("Clipart", clip.getString(Whiteboard.ATTR_OMTYPE));
		assertEquals("./public/cliparts/smile.gif", clip.getString(OpenmeetingsVariables.PARAM_SRC_UND));

		assertEquals("IMAGE", byFileId(items, 42).getString(Whiteboard.ATTR_FILE_TYPE));
		JSONObject doc = byFileId(items, 77);
		assertEquals("PRESENTATION", doc.getString(Whiteboard.ATTR_FILE_TYPE));
		assertFalse(doc.has(Whiteboard.ATTR_WIDTH), "swf has no dimensions");
		assertEquals("VIDEO", byFileId(items, 555).getString(Whiteboard.ATTR_FILE_TYPE));
	}

	@Test
	void testConvertMissingFile() {
		assertTrue(WbConverter.loadWmlFile("missing").isEmpty());
		assertTrue(WbConverter.convert(item("missing")).isEmpty());
	}

	@Test
	void testConvertMalformed() throws IOException {
		writeString(OmFileHelper.getUploadWmlDir().toPath().resolve("bad." + OmFileHelper.EXTENSION_WML), "<list><string>unclosed");
		assertTrue(WbConverter.convert(item("bad")).isEmpty());
	}

	private static FileItem item(String hash) {
		FileItem fi = new FileItem();
		fi.setHash(hash);
		return fi;
	}

	private static JSONObject byType(List<JSONObject> items, String type) {
		return items.stream()
				.filter(o -> type.equals(o.getString(Whiteboard.ATTR_TYPE)))
				.findFirst()
				.orElseThrow();
	}

	private static JSONObject byFileId(List<JSONObject> items, long fileId) {
		return items.stream()
				.filter(o -> fileId == o.optLong(Whiteboard.ATTR_FILE_ID, -1))
				.findFirst()
				.orElseThrow();
	}
}
