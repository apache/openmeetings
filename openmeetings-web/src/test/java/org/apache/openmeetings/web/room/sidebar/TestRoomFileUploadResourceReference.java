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
package org.apache.openmeetings.web.room.sidebar;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import org.apache.commons.fileupload2.core.FileItem;
import org.apache.openmeetings.core.data.file.FileProcessor;
import org.apache.openmeetings.core.util.WebSocketHelper;
import org.apache.openmeetings.db.dao.file.FileItemDao;
import org.apache.openmeetings.db.dao.file.FileItemLogDao;
import org.apache.openmeetings.db.entity.basic.Client;
import org.apache.openmeetings.db.entity.user.User;
import org.apache.openmeetings.util.process.ProcessResultList;
import org.apache.openmeetings.web.RegularTest;
import org.apache.openmeetings.web.app.WebSession;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.github.openjson.JSONObject;

@RegularTest
class TestRoomFileUploadResourceReference {
	private static void inject(Object target, String name, Object value) throws ReflectiveOperationException {
		Field field = RoomFileUploadResourceReference.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}

	@Test
	void testConvertEmptyFile() throws Exception {
		RoomFileUploadResourceReference ref = mock(RoomFileUploadResourceReference.class, CALLS_REAL_METHODS);
		FileProcessor processor = mock(FileProcessor.class);
		when(processor.processFile(any(), any(), any())).thenReturn(new ProcessResultList());
		inject(ref, "processor", processor);
		inject(ref, "fileDao", mock(FileItemDao.class));
		inject(ref, "fileLogDao", mock(FileItemLogDao.class));
		Method convertAll = RoomFileUploadResourceReference.class.getDeclaredMethod("convertAll"
				, Client.class, List.class, String.class, boolean.class, boolean.class);
		convertAll.setAccessible(true);
		Client client = mock(Client.class);
		when(client.getUser()).thenReturn(new User());
		FileItem<?> file = mock(FileItem.class);

		try (MockedStatic<WebSession> session = mockStatic(WebSession.class);
				MockedStatic<WebSocketHelper> ws = mockStatic(WebSocketHelper.class))
		{
			assertDoesNotThrow(() -> convertAll.invoke(ref, client, List.of(file), "uuid", false, false));

			ws.verify(() -> WebSocketHelper.sendClient(eq(client)
					, argThat((JSONObject msg) -> msg.optInt("progress") == 100)));
		}
	}
}
