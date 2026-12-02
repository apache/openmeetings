/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * 'License') +  you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * 'AS IS' BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.openmeetings.db.dto.file;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.apache.openmeetings.db.dto.room.RoomFileDTO;
import org.apache.openmeetings.db.entity.file.FileItem;
import org.apache.openmeetings.db.entity.room.RoomFile;
import org.junit.jupiter.api.Test;

class TestRoomFileDTO {
	@Test
	void listNull() {
		List<RoomFileDTO> list = RoomFileDTO.get((List<RoomFile>)null);
		assertNotNull(list);
		assertTrue(list.isEmpty(), "Must be empty");
	}

	@Test
	void list() {
		FileItem fi = new FileItem();
		fi.setId(22L);
		List<RoomFileDTO> list = RoomFileDTO.get(List.of(new RoomFile(1L, fi, 666)));
		assertNotNull(list);
		assertEquals(1, list.size(), "Size");
		RoomFileDTO rf = list.getFirst();
		assertEquals(22L, rf.getFileId(), "File ID");
		assertEquals(666, rf.getWbIdx(), "WB IDX");
	}
}
