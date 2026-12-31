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
package org.apache.openmeetings.backup;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.openmeetings.util.OmFileHelper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TestBackupUnzip {
	@Test
	void oversizedEntryIsRejected(@TempDir Path home) throws Exception {
		OmFileHelper.setOmHome(home.toFile());
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream zos = new ZipOutputStream(bytes)) {
			zos.putNextEntry(new ZipEntry("big.xml"));
			zos.write(new byte[2048]);
		}
		Method unzip = BackupImport.class.getDeclaredMethod("unzip", InputStream.class);
		unzip.setAccessible(true);
		System.setProperty("openmeetings.backup.max.entry.size", "1024");
		try {
			InvocationTargetException e = assertThrows(InvocationTargetException.class
					, () -> unzip.invoke(null, new ByteArrayInputStream(bytes.toByteArray())));
			assertInstanceOf(IOException.class, e.getCause());
		} finally {
			System.clearProperty("openmeetings.backup.max.entry.size");
		}
	}
}
