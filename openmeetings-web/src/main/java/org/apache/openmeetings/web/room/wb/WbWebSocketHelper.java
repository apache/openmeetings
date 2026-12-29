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
package org.apache.openmeetings.web.room.wb;

import static org.apache.openmeetings.core.util.WebSocketHelper.alwaysTrue;
import static org.apache.openmeetings.core.util.WebSocketHelper.publish;
import static org.apache.openmeetings.core.util.WebSocketHelper.sendRoom;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ATTR_FILE_TYPE;
import static org.apache.openmeetings.util.OpenmeetingsVariables.PARAM_SRC;
import static org.apache.openmeetings.util.OpenmeetingsVariables.PARAM_SRC_UND;

import java.util.function.Predicate;

import org.apache.openmeetings.db.dto.room.Whiteboards;
import org.apache.openmeetings.db.entity.basic.Client;
import org.apache.openmeetings.db.entity.file.BaseFileItem;
import org.apache.openmeetings.web.room.RoomPreviewResourceReference;
import org.apache.openmeetings.web.room.RoomResourceReference;
import org.apache.openmeetings.web.user.record.Mp4RecordingResourceReference;
import org.apache.openmeetings.web.user.record.PngRecordingResourceReference;
import org.apache.openmeetings.util.NullStringer;
import org.apache.wicket.request.cycle.RequestCycle;
import org.apache.wicket.request.handler.resource.ResourceReferenceRequestHandler;
import org.apache.wicket.request.mapper.parameter.PageParameters;
import org.apache.wicket.request.resource.ResourceReference;
import org.apache.wicket.resource.FileSystemResourceReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.github.openjson.JSONArray;
import com.github.openjson.JSONObject;

public class WbWebSocketHelper {
	private static final Logger log = LoggerFactory.getLogger(WbWebSocketHelper.class);
	public static final String PARAM_OBJ = "obj";
	public static final String PARAM_POSTER_UND = "_poster";

	private WbWebSocketHelper() {
		// denied
	}

	public static void sendWb(Whiteboards wbs, WbAction meth, JSONObject obj, final String uid) {
		sendWb(wbs, meth, obj, uid, true);
	}

	public static void sendWb(Whiteboards wbs, WbAction meth, JSONObject obj, final String uid, boolean publish) {
		if (publish) {
			publish(new WsMessageWb(wbs.getRoomId(), meth, obj, uid));
		}
		sendWb(wbs, meth, obj, uid == null ? alwaysTrue() : c -> !uid.equals(c.getUid()));
	}

	public static JSONObject getWbJson(Long wbId) {
		return new JSONObject().put("wbId", wbId);
	}

	public static JSONObject getObjWbJson(Long wbId, Object o) {
		return getWbJson(wbId).put(PARAM_OBJ, o);
	}

	private static CharSequence urlFor(final ResourceReference ref, PageParameters params) {
		RequestCycle rc = RequestCycle.get();
		ResourceReferenceRequestHandler handler = new ResourceReferenceRequestHandler(ref, params);
		return rc.getUrlRenderer().renderContextRelativeUrl(rc.mapUrlFor(handler).toString());
	}

	public static JSONObject addFileUrl(String ruid, JSONObject inFile, BaseFileItem fi, Client c) {
		JSONObject file = new JSONObject(inFile.toString(new NullStringer()));
		final FileSystemResourceReference ref;
		final PageParameters pp = new PageParameters()
				.add("id", fi.getId())
				.add("ruid", ruid)
				.add("wuid", inFile.optString("uid"));
		if (c != null) {
			pp.add("sid", c.getSid());
		}
		file.put("deleted", !fi.exists());
		switch (fi.getType()) {
			case VIDEO:
				ref = new RoomResourceReference();
				file.put(PARAM_SRC_UND, urlFor(ref, pp));
				file.put(PARAM_POSTER_UND, urlFor(new RoomPreviewResourceReference(), pp));
				break;
			case RECORDING:
				ref = new Mp4RecordingResourceReference();
				file.put(PARAM_SRC_UND, urlFor(ref, pp));
				file.put(PARAM_POSTER_UND, urlFor(new PngRecordingResourceReference(), pp));
				break;
			case PRESENTATION:
				ref = new RoomResourceReference();
				file.put(PARAM_SRC_UND, urlFor(ref, pp));
				break;
			default:
				ref = new RoomResourceReference();
				file.put(PARAM_SRC, urlFor(ref, pp));
				break;
		}
		return file;
	}

	//This is required cause WebSocketHelper will send message async
	private static String patchUrl(String url, Client c) {
		return url + "&sid=" + c.getSid();
	}

	private static void patchUrls(Client c, JSONObject f) {
		String typeStr = f.optString(ATTR_FILE_TYPE, null);
		if (typeStr == null) {
			return;
		}
		BaseFileItem.Type type = BaseFileItem.Type.valueOf(typeStr);
		switch (type) {
			case VIDEO, RECORDING:
				f.put(PARAM_SRC_UND, patchUrl(f.getString(PARAM_SRC_UND), c));
				f.put(PARAM_POSTER_UND, patchUrl(f.getString(PARAM_POSTER_UND), c));
				break;
			case PRESENTATION:
				f.put(PARAM_SRC_UND, patchUrl(f.getString(PARAM_SRC_UND), c));
				break;
			default:
				f.put(PARAM_SRC, patchUrl(f.getString(PARAM_SRC), c));
				break;
		}
	}

	private static void sendWb(Whiteboards wbs, WbAction meth, JSONObject obj, Predicate<Client> check) {
		sendRoom(
				wbs.getRoomId()
				, new JSONObject().put("type", "wb")
				, check
				, (o, c) -> {
					log.trace("Ready to send: {}", obj);
					Object inner = obj.opt(PARAM_OBJ);
					JSONObject send = obj;
					if (inner instanceof JSONObject) {
						send = new JSONObject(obj.toString(new NullStringer())); // deep copy
						patchUrls(c, send.getJSONObject(PARAM_OBJ));
					} else if (inner instanceof JSONArray) {
						send = new JSONObject(obj.toString(new NullStringer())); // deep copy
						JSONArray arr = send.getJSONArray(PARAM_OBJ);
						for (int i = 0; i < arr.length(); ++i) {
							patchUrls(c, arr.getJSONObject(i));
						}
					}
					return o
						.put("func", meth.jsName())
						.put("param", send);
				}
			);
	}
}
