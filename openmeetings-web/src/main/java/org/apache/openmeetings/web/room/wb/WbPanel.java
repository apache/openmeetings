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

import static java.util.UUID.randomUUID;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ATTR_COUNT;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ATTR_FILE_ID;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ATTR_FILE_TYPE;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ATTR_HEIGHT;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ATTR_OMTYPE;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ATTR_SLIDE;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ATTR_TYPE;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ATTR_WIDTH;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ATTR_ZOOM;
import static org.apache.openmeetings.db.dto.room.Whiteboard.ITEMS_KEY;
import static org.apache.openmeetings.web.room.wb.WbWebSocketHelper.PARAM_OBJ;
import static org.apache.openmeetings.web.room.wb.WbWebSocketHelper.PARAM_POSTER_UND;
import static org.apache.openmeetings.web.room.wb.WbWebSocketHelper.getObjWbJson;
import static org.apache.openmeetings.web.room.wb.WbWebSocketHelper.getWbJson;
import static org.apache.openmeetings.util.OpenmeetingsVariables.ATTR_CLASS;
import static org.apache.openmeetings.util.OpenmeetingsVariables.PARAM_SRC;
import static org.apache.openmeetings.util.OpenmeetingsVariables.PARAM_SRC_UND;
import static org.apache.openmeetings.util.OpenmeetingsVariables.PARAM_STATUS;
import static org.apache.wicket.AttributeModifier.append;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import org.apache.openmeetings.db.dao.file.FileItemDao;
import org.apache.openmeetings.db.dto.room.Whiteboard;
import org.apache.openmeetings.db.dto.room.Whiteboard.ZoomMode;
import org.apache.openmeetings.db.dto.room.Whiteboards;
import org.apache.openmeetings.db.entity.basic.Client;
import org.apache.openmeetings.db.entity.file.BaseFileItem;
import org.apache.openmeetings.db.entity.file.FileItem;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.db.entity.room.Room.Right;
import org.apache.openmeetings.db.entity.room.Room.RoomElement;
import org.apache.openmeetings.web.app.WhiteboardManager;
import org.apache.openmeetings.web.common.NameDialog;
import org.apache.openmeetings.web.room.RoomPanel;
import org.apache.openmeetings.util.NullStringer;
import org.apache.openmeetings.util.OmFileHelper;
import org.apache.wicket.ajax.AjaxRequestTarget;
import org.apache.wicket.core.request.handler.IPartialPageRequestHandler;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.model.IModel;
import org.apache.wicket.model.ResourceModel;

import org.apache.wicket.util.string.Strings;
import org.danekja.java.util.function.serializable.SerializableBiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.github.openjson.JSONArray;
import com.github.openjson.JSONObject;
import com.github.openjson.JSONTokener;

import jakarta.inject.Inject;

public class WbPanel extends AbstractWbPanel {
	private static final long serialVersionUID = 1L;
	private static final Logger log = LoggerFactory.getLogger(WbPanel.class);
	private static final String PARAM_UPDATED = "updated";
	private static final Set<String> POINTER_KEYS = Set.of("omType", "x", "y", "user", "uid", "slide");
	private static final int UPLOAD_WB_LEFT = 0;
	private static final int UPLOAD_WB_TOP = 0;
	private static final int DEFAULT_WIDTH = 640;
	private static final int DEFAULT_HEIGHT = 480;
	private static final int UNDO_SIZE = 20;
	private final Long roomId;
	private long wb2save = -1;
	private final Map<Long, Deque<UndoObject>> undoList = new HashMap<>();
	private final Map<Long, Deque<UndoObject>> redoList = new HashMap<>();
	private final NameDialog fileName = new NameDialog("filename") {
		private static final long serialVersionUID = 1L;

		@Override
		protected void onSubmit(AjaxRequestTarget target) {
			String res = saveWb(roomId, wb2save, getModelObject());
			if (!Strings.isEmpty(res)) {
				error("Unexpected error while saving WB: " + res);
				target.add(feedback);
			} else {
				super.onSubmit(target);
			}
		}

		@Override
		protected IModel<String> getTitle() {
			return new ResourceModel("199");
		}

		@Override
		protected IModel<String> getLabel() {
			return new ResourceModel("200");
		}

		@Override
		protected IModel<String> getAddBtnLabel() {
			return new ResourceModel("144");
		}
	};
	private final SerializableBiConsumer<Whiteboard, Boolean> addUndo = (wb, redo) -> {
		JSONArray arr = getArray(wb.toJson(), null);
		if (arr.length() != 0) {
			if (Boolean.FALSE.equals(redo)) {
				cleanRedo(wb.getId());
			}
			addUndo(wb.getId(), new UndoObject(WbAction.CLEAR_ALL
					, new JSONObject().put("wbId", wb.getId())
					, UndoObject.Type.REMOVE, arr));
		}
	};

	@Inject
	private WhiteboardManager wbm;
	@Inject
	private FileItemDao fileDao;

	public WbPanel(String id, RoomPanel rp) {
		super(id, rp);
		this.roomId = rp.getRoom().getId();
	}

	@Override
	protected void onInitialize() {
		if (rp.getRoom().isHidden(RoomElement.WHITEBOARD)) {
			setVisible(false);
		} else {
			add(new ListView<>("clipart"
					, List.of(OmFileHelper.getPublicClipartsDir().list())
						.stream()
						.sorted()
						.toList())
			{
				private static final long serialVersionUID = 1L;

				@Override
				protected void populateItem(ListItem<String> item) {
					String cls = "clipart-" + item.getIndex();
					item.add(append(ATTR_CLASS, cls), append("data-mode", cls)
							, append("data-image", item.getModelObject()).setSeparator(""));
				}
			}, fileName);
		}
		super.onInitialize();
	}

	@Override
	void internalWbLoad(StringBuilder sb) {
		Long langId = rp.getClient().getUser().getLanguageId();
		wbm.initFiles(rp.getRoom(), langId, (wbs, wbIdx, roomFiles)
				-> roomFiles.forEach(rf -> addFileToWb(wbs, wbIdx, rf.getFile(), false, false))
		);
		Whiteboards wbs = wbm.get(roomId, langId);
		loadWhiteboards(sb, rp.getClient(), wbs, wbm.list(roomId));
		JSONObject wbj = getWbJson(wbs.getActiveWb());
		sb.append("WbArea.activateWb(").append(wbj).append(");");
		Whiteboard wb = wbs.get(wbs.getActiveWb());
		if (wb != null) {
			sb.append("WbArea.setSlide(").append(wbj.put(ATTR_SLIDE, wb.getSlide())).append(");");
		}
		sb.append("WbArea.loadVideos();");
	}

	@Override
	public void reloadWb(IPartialPageRequestHandler handler) {
		StringBuilder sb = new StringBuilder("WbArea.doCleanAll();");
		internalWbLoad(sb);
		handler.appendJavaScript(sb);
	}

	@Override
	public void processWbAction(WbAction a, JSONObject obj, IPartialPageRequestHandler handler) throws IOException {
		Client c = rp.getClient();
		if (c == null) {
			return;
		}
		doAction(c, a, obj, false, handler);
	}

	private void doAction(Client c, WbAction a, JSONObject obj, boolean redo, IPartialPageRequestHandler handler) throws IOException {
		if (doActionGeneral(c, a, obj, handler)) {
			return;
		}
		doActionInternal(c, a, obj, redo, handler);
	}

	private void doActionInternal(Client c, WbAction a, JSONObject obj, boolean redo, IPartialPageRequestHandler handler) throws IOException {
		//presenter-right
		if (c.hasRight(Right.PRESENTER)) {
			doActionPresenter(c, a, obj, redo);
		}
		//wb-right
		if (c.hasRight(Right.PRESENTER) || c.hasRight(Right.WHITEBOARD)) {
			doActionWB(c, a, obj, redo, handler);
		}
	}

	private boolean doActionDownload(Client c, JSONObject obj, IPartialPageRequestHandler handler) {
		Room r = rp.getRoom();
		if (c.hasRight(Room.Right.MODERATOR) && !r.isHidden(RoomElement.ACTION_MENU)) {
			File f = c.takeDownload();
			if (f != null && f.isFile()) {
				rp.startDownload(handler, obj.getString("type"), f);
			}
		}
		return true;
	}

	private boolean doActionGeneral(Client c, WbAction a, JSONObject obj, IPartialPageRequestHandler handler) {
		switch (a) {
			case CREATE_OBJ, MODIFY_OBJ:
			{
				JSONObject o = obj.optJSONObject("obj");
				if (o != null && "pointer".equals(o.optString(ATTR_OMTYPE))) {
					if (!validPointerObj(o)) {
						// unexpected, warn and no-op
						log.warn("Got CREATE_OBJ message with invalid pointer, ignoring");
					} else {
						sendWbOthers(a, obj);
					}
					return true;
				}
			}
				break;
			case DOWNLOAD:
				return doActionDownload(c, obj, handler);
			case LOAD_VIDEOS:
				loadVideos(handler);
				return true;
			default:
				break;
		}
		return false;
	}

	private void doActionPresenter(Client c, WbAction a, JSONObject obj, boolean redo) {
		switch (a) {
			case CREATE_WB:
			{
				Whiteboard wb = wbm.add(roomId, c.getUser().getLanguageId());
				sendWbAll(WbAction.CREATE_WB, wb.getAddJson());
			}
				break;
			case REMOVE_WB:
			{
				long id = obj.optLong("wbId", -1);
				if (id > -1) {
					long prevId = obj.optLong("prevWbId", -1);
					wbm.remove(roomId, id, prevId);
					sendWbAll(WbAction.REMOVE_WB, obj);
				}
			}
				break;
			case ACTIVATE_WB:
			{
				long wbId = obj.optLong("wbId", -1);
				if (wbId > -1) {
					wbm.activate(roomId, wbId);
					sendWbAll(WbAction.ACTIVATE_WB, obj);
				}
			}
				break;
			case RENAME_WB:
			{
				Whiteboard wb = wbm.get(roomId).get(obj.optLong("wbId", -1));
				if (wb != null) {
					wbm.update(roomId, wb.setName(obj.getString("name")));
					sendWbAll(WbAction.RENAME_WB, obj);
				}
			}
				break;
			case SET_SLIDE:
			{
				Whiteboard wb = wbm.get(roomId).get(obj.optLong("wbId", -1));
				if (wb != null) {
					wb.setSlide(obj.optInt(ATTR_SLIDE, 0));
					wbm.update(roomId, wb);
					sendWbOthers(WbAction.SET_SLIDE, obj);
				}
			}
				break;
			case CLEAR_ALL:
			{
				wbm.clearAll(roomId, obj.getLong("wbId"), redo, addUndo);
			}
				break;
			case SET_SIZE:
			{
				Whiteboard wb = wbm.get(roomId).get(obj.getLong("wbId"));
				wb.setWidth(obj.getInt(ATTR_WIDTH));
				wb.setHeight(obj.getInt(ATTR_HEIGHT));
				wb.setZoom(obj.getDouble(ATTR_ZOOM));
				wb.setZoomMode(ZoomMode.valueOf(obj.getString("zoomMode")));
				wbm.update(roomId, wb);
				sendWbOthers(WbAction.SET_SIZE, wb.getAddJson());
			}
				break;
			default:
				break;
		}
	}

	private static boolean validClipartSrc(String src) {
		if (src == null) {
			return false;
		}
		URI uri = URI.create(src).normalize();
		return uri.getScheme() == null && uri.getPath().startsWith("public/cliparts/");
	}

	private static boolean validPointerObj(JSONObject o) {
		for (String key : o.keySet()) {
			if (!POINTER_KEYS.contains(key)) {
				return false;
			}
		}
		return true;
	}

	private static boolean validCreateObj(JSONObject o) {
		if (o.has(ATTR_FILE_ID) || o.has(ATTR_FILE_TYPE)) {
			return false;
		}
		if ("image".equalsIgnoreCase(o.getString(ATTR_TYPE))) {
			String src = o.optString(PARAM_SRC);
			String _src = o.optString(PARAM_SRC_UND);
			if (!validClipartSrc(src) || !validClipartSrc(_src)) {
				return false;
			}
		}
		return true;
	}

	private void doActionWBCreate(WbAction a, JSONObject obj, boolean redo) {
		Whiteboard wb = wbm.get(roomId).get(obj.getLong("wbId"));
		JSONObject o = obj.getJSONObject(PARAM_OBJ);
		if (!redo && !validCreateObj(o)) {
			// unexpected, warn and no-op
			log.warn("Got CREATE_OBJ message with file, ignoring");
			return;
		}
		wb.put(o.getString("uid"), o);
		wbm.update(roomId, wb);
		addUndo(wb.getId(), new UndoObject(a, obj, UndoObject.Type.ADD, o));
		if (redo) {
			sendWbAll(WbAction.CREATE_OBJ, obj);
		} else {
			cleanRedo(wb.getId());
			sendWbOthers(WbAction.CREATE_OBJ, obj);
		}
	}

	private void cleanWbObj(JSONObject oi, JSONObject po) {
		// perform object clean-up
		oi.remove(ATTR_FILE_ID);
		oi.remove(ATTR_FILE_TYPE);
		oi.remove(ATTR_COUNT);
		oi.remove(PARAM_SRC);
		oi.remove(PARAM_SRC_UND);
		oi.remove(PARAM_POSTER_UND);
		// restore immutable props
		oi.put(ATTR_TYPE, po.getString(ATTR_TYPE));
		if (po.has(ATTR_FILE_ID) || po.has(ATTR_FILE_TYPE)) {
			oi.put(ATTR_FILE_ID, po.getLong(ATTR_FILE_ID));
			oi.put(ATTR_FILE_TYPE, po.getString(ATTR_FILE_TYPE));
			oi.put(ATTR_COUNT, po.getInt(ATTR_COUNT));
		}
		if (po.has(ATTR_OMTYPE)) {
			oi.put(ATTR_OMTYPE, po.getString(ATTR_OMTYPE));
		}
		if (po.has(PARAM_SRC)) {
			oi.put(PARAM_SRC, po.getString(PARAM_SRC));
		}
		if (po.has(PARAM_SRC_UND)) {
			oi.put(PARAM_SRC_UND, po.getString(PARAM_SRC_UND));
		}
		if (po.has(PARAM_POSTER_UND)) {
			oi.put(PARAM_POSTER_UND, po.getString(PARAM_POSTER_UND));
		}
	}

	private void doActionWBModify(WbAction a, JSONObject obj, boolean redo) {
		Whiteboard wb = wbm.get(roomId).get(obj.getLong("wbId"));
		JSONArray arr = obj.getJSONArray(PARAM_OBJ);
		JSONArray undo = new JSONArray();
		// reverse order to be able to remove
		for (int i = arr.length() - 1; i > -1; --i) {
			JSONObject oi = arr.getJSONObject(i);
			String uid = oi.getString("uid");
			JSONObject po = wb.get(uid);
			if (po == null || BaseFileItem.Type.PRESENTATION.name().equals(po.optString(ATTR_FILE_TYPE))) {
				// update of non-existing or inapropriate object
				arr.remove(i);
				continue;
			}
			cleanWbObj(oi, po);
			undo.put(po);
			wb.put(uid, oi);
		}
		if (arr.length() != 0) {
			wbm.update(roomId, wb);
			addUndo(wb.getId(), new UndoObject(a, obj, UndoObject.Type.MODIFY, undo));
			if (redo) {
				sendWbAll(WbAction.MODIFY_OBJ, obj);
			} else {
				cleanRedo(wb.getId());
				sendWbOthers(WbAction.MODIFY_OBJ, obj);
			}
		}
	}

	private void doActionWBDelete(WbAction a, JSONObject obj, boolean redo) {
		Whiteboard wb = wbm.get(roomId).get(obj.getLong("wbId"));
		JSONArray arr = obj.getJSONArray("obj");
		JSONArray undo = new JSONArray();
		for (int i = 0; i < arr.length(); ++i) {
			JSONObject oi = arr.getJSONObject(i);
			JSONObject u = wb.remove(oi.getString("uid"));
			if (u != null) {
				undo.put(u);
			}
		}
		if (undo.length() != 0) {
			wbm.update(roomId, wb);
			addUndo(wb.getId(), new UndoObject(a, obj, UndoObject.Type.REMOVE, undo));
		}
		if (!redo) {
			cleanRedo(wb.getId());
		}
		sendWbAll(WbAction.DELETE_OBJ, obj);
	}

	private void doActionWBUndo(JSONObject obj) {
		Long wbId = obj.getLong("wbId");
		UndoObject uo = getUndo(wbId);
		if (uo != null) {
			Whiteboard wb = wbm.get(roomId).get(wbId);
			switch (uo.getType()) {
				case ADD:
				{
					JSONObject o = new JSONObject(uo.getObject());
					wb.remove(o.getString("uid"));
					wbm.update(roomId, wb);
					sendWbAll(WbAction.DELETE_OBJ, obj.put("obj", new JSONArray().put(o)));
				}
					break;
				case REMOVE:
				{
					JSONArray arr = new JSONArray(uo.getObject());
					for (int i  = 0; i < arr.length(); ++i) {
						JSONObject o = arr.getJSONObject(i);
						wb.put(o.getString("uid"), o);
					}
					wbm.update(roomId, wb);
					sendWbAll(WbAction.CREATE_OBJ, obj.put("obj", new JSONArray(uo.getObject())));
				}
					break;
				case MODIFY:
				{
					JSONArray arr = new JSONArray(uo.getObject());
					for (int i  = 0; i < arr.length(); ++i) {
						JSONObject o = arr.getJSONObject(i);
						wb.put(o.getString("uid"), o);
					}
					wbm.update(roomId, wb);
					sendWbAll(WbAction.MODIFY_OBJ, obj.put("obj", arr));
				}
					break;
			}
		}
	}

	private void doActionWBRedo(Client c, JSONObject obj, IPartialPageRequestHandler handler) throws IOException {
		Long wbId = obj.getLong("wbId");
		UndoObject uo = getRedo(wbId);
		if (uo != null) {
			doActionInternal(c, uo.getAction(), uo.getOrigObject(), true, handler);
		}
	}

	private void doActionWBVideoStatus(JSONObject obj) {
		Whiteboard wb = wbm.get(roomId).get(obj.getLong("wbId"));
		String uid = obj.getString("uid");
		JSONObject po = wb.get(uid);
		if (po != null && "Video".equals(po.getString(ATTR_OMTYPE))) {
			JSONObject ns = obj.getJSONObject(PARAM_STATUS);
			po.put(PARAM_STATUS, ns.put(PARAM_UPDATED, System.currentTimeMillis()));
			wbm.update(roomId, wb.put(uid, po));
			obj.put(ATTR_SLIDE, po.getInt(ATTR_SLIDE));
			sendWbAll(WbAction.VIDEO_STATUS, obj);
		}
	}

	private void doActionWB(Client c, WbAction a, JSONObject obj, boolean redo, IPartialPageRequestHandler handler) throws IOException {
		switch (a) {
			case CREATE_OBJ:
				doActionWBCreate(a, obj, redo);
				break;
			case MODIFY_OBJ:
				doActionWBModify(a, obj, redo);
				break;
			case DELETE_OBJ:
				doActionWBDelete(a, obj, redo);
				break;
			case CLEAR_SLIDE:
				wbm.cleanSlide(roomId, obj.getLong("wbId"), obj.getInt(ATTR_SLIDE)
						, (wb, arr) -> {
							if (!redo) {
								cleanRedo(wb.getId());
							}
							addUndo(wb.getId(), new UndoObject(a, obj, UndoObject.Type.REMOVE, arr));
						});
				break;
			case SAVE:
				wb2save = obj.getLong("wbId");
				fileName.show(handler);
				break;
			case UNDO:
				doActionWBUndo(obj);
				break;
			case REDO:
				doActionWBRedo(c, obj, handler);
				break;
			case VIDEO_STATUS:
				doActionWBVideoStatus(obj);
				break;
			default:
				break;
		}
	}

	private void loadVideos(IPartialPageRequestHandler handler) {
		StringBuilder sb = new StringBuilder("WbArea.initVideos(");
		JSONArray arr = new JSONArray();
		for (Entry<Long, Whiteboard> entry : wbm.list(roomId)) {
			Whiteboard wb = entry.getValue();
			for (JSONObject o : wb.list()) {
				String ft = o.optString(ATTR_FILE_TYPE);
				if (BaseFileItem.Type.RECORDING.name().equals(ft) || BaseFileItem.Type.VIDEO.name().equals(ft)) {
					JSONObject status = o.optJSONObject(PARAM_STATUS);
					if (status == null) {
						continue;
					}
					JSONObject sts = new JSONObject(status.toString()); //copy
					sts.put("pos", sts.getDouble("pos") + (System.currentTimeMillis() - sts.getLong(PARAM_UPDATED)) * 1. / 1000);
					arr.put(new JSONObject()
							.put("wbId", wb.getId())
							.put("uid", o.getString("uid"))
							.put(ATTR_SLIDE, o.getString(ATTR_SLIDE))
							.put(PARAM_STATUS, sts));
				}
			}
		}
		sb.append(arr.toString()).append(");");
		handler.appendJavaScript(sb);
	}

	@Override
	protected String getRole() {
		String role = ROLE_NONE;
		if (rp.getClient().hasRight(Right.PRESENTER)) {
			role = Right.PRESENTER.name();
		} else if (rp.getClient().hasRight(Right.WHITEBOARD)) {
			role = Right.WHITEBOARD.name();
		}
		return role;
	}

	private JSONObject addFileUrl(Client cl, String ruid, JSONObject file, Consumer<BaseFileItem> consumer) {
		try {
			file.remove(ATTR_FILE_TYPE);
			file.remove(PARAM_SRC);
			file.remove(PARAM_SRC_UND);
			file.remove(PARAM_POSTER_UND);
			final long fid = file.optLong(ATTR_FILE_ID, -1);
			if (fid > 0) {
				BaseFileItem fi = fileDao.getAny(fid);
				if (fi != null) {
					file.put(ATTR_FILE_TYPE, fi.getType().name());
					if (consumer != null) {
						consumer.accept(fi);
					}
					return WbWebSocketHelper.addFileUrl(ruid, file, fi, cl);
				}
			}
		} catch (Exception e) {
			//no-op, non-file object
		}
		return file;
	}

	private static JSONArray getArray(JSONObject wb, UnaryOperator<JSONObject> postprocess) {
		JSONObject items = wb.getJSONObject(ITEMS_KEY);
		JSONArray arr = new JSONArray();
		for (String uid : items.keySet()) {
			JSONObject o = items.getJSONObject(uid);
			if (postprocess != null) {
				o = postprocess.apply(o);
			}
			arr.put(o);
		}
		return arr;
	}

	private static void updateWbSize(Whiteboard wb, final BaseFileItem fi) {
		int w = fi.getWidth() == null ? DEFAULT_WIDTH : fi.getWidth();
		int h = fi.getHeight() == null ? DEFAULT_HEIGHT : fi.getHeight();
		double scale = 1. * wb.getWidth() / w;
		scale = scale < 1 ? 1 : scale;
		wb.setWidth(Math.max(wb.getWidth(), (int)(w * scale)));
		wb.setHeight(Math.max(wb.getHeight(), (int)(h * scale)));
	}

	private void addFileToWb(Whiteboards wbs, Whiteboard wb, final BaseFileItem fi, boolean clean, boolean sendAndUpdate) {
		if (fi.getId() == null || wb == null) {
			return;
		}
		switch (fi.getType()) {
			case FOLDER:
				//do nothing
				break;
			case WML_FILE:
				addWmlFileToWb(wbs, wb, fi, sendAndUpdate);
				break;
			case POLL_CHART:
				break;
			default:
			{
				String wuid = randomUUID().toString();
				int width = fi.getWidth() == null ? DEFAULT_WIDTH : fi.getWidth();
				int height = fi.getHeight() == null ? DEFAULT_HEIGHT : fi.getHeight();
				JSONObject file = new JSONObject()
						.put(ATTR_FILE_ID, fi.getId())
						.put(ATTR_FILE_TYPE, fi.getType().name())
						.put(ATTR_COUNT, fi.getCount())
						.put(ATTR_TYPE, "image")
						.put("left", UPLOAD_WB_LEFT + width / 2)
						.put("top", UPLOAD_WB_TOP + height / 2)
						.put(ATTR_WIDTH, width)
						.put(ATTR_HEIGHT, height)
						.put("uid", wuid)
						.put(ATTR_SLIDE, wb.getSlide())
						;
				if (BaseFileItem.Type.VIDEO == fi.getType() || BaseFileItem.Type.RECORDING == fi.getType()) {
					file.put(ATTR_OMTYPE, "Video");
					file.put(PARAM_STATUS, new JSONObject()
							.put("paused", true)
							.put("pos", 0.0)
							.put(PARAM_UPDATED, System.currentTimeMillis()));
				}
				if (clean) {
					wbm.clearAll(roomId, wb.getId(), false, addUndo);
				}
				file = WbWebSocketHelper.addFileUrl(wbs.getUid(), file, fi, null);
				wb.put(wuid, file);
				updateWbSize(wb, fi);
				JSONObject wbFileObj = getObjWbJson(wb.getId(), file);
				addUndo(wb.getId(), new UndoObject(WbAction.CREATE_OBJ, wbFileObj, UndoObject.Type.ADD, file));
				if (sendAndUpdate) {
					wbm.update(roomId, wb);
					sendWbAll(WbAction.SET_SIZE, wb.getAddJson());
					sendWbAll(WbAction.CREATE_OBJ, wbFileObj);
				}
			}
				break;
		}
	}

	private void addWmlFileToWb(Whiteboards wbs, Whiteboard wb, final BaseFileItem fi, boolean sendAndUpdate) {
		File f = fi.getFile();
		if (f.exists() && f.isFile()) {
			try (BufferedReader br = Files.newBufferedReader(f.toPath())) {
				final boolean[] updated = {false};
				JSONArray arr = getArray(new JSONObject(new JSONTokener(br)), o -> {
						JSONObject obj = addFileUrl(null, wbs.getUid(), o, bf -> updateWbSize(wb, bf));
						wb.put(o.getString("uid"), obj);
						updated[0] = true;
						return obj;
					});
				if (sendAndUpdate) {
					if (updated[0]) {
						wbm.update(roomId, wb);
					}
					sendWbAll(WbAction.SET_SIZE, wb.getAddJson());
					sendWbAll(WbAction.LOAD, getObjWbJson(wb.getId(), arr));
				}
			} catch (Exception e) {
				log.error("Unexpected error while loading WB", e);
			}
		}
	}

	private void sendFileToWb(Long wbId, final BaseFileItem fi, boolean clean) {
		if (isVisible()) {
			Whiteboards wbs = wbm.get(roomId);
			Whiteboard wb = wbs.get(wbId == null ? wbs.getActiveWb() : wbId);
			addFileToWb(wbs, wb, fi, clean, true);
		}
	}

	@Override
	public void sendFileToWb(final BaseFileItem fi, boolean clean) {
		sendFileToWb(null, fi, clean);
	}

	private void sendWbOthers(WbAction a, JSONObject obj) {
		WbWebSocketHelper.sendWb(wbm.get(roomId), a, obj, rp.getClient().getUid());
	}

	private void sendWbAll(WbAction a, JSONObject obj) {
		WbWebSocketHelper.sendWb(wbm.get(roomId), a, obj, null);
	}

	private void addUndo(Long wbId, UndoObject u) {
		if (wbId == null) {
			return;
		}
		undoList
			.computeIfAbsent(wbId, id -> new LimitedLinkedList<>())
			.push(u);
	}

	private UndoObject getUndo(Long wbId) {
		if (wbId == null) {
			return null;
		}
		Deque<UndoObject> deq = undoList.get(wbId);
		if (deq == null || deq.isEmpty()) {
			return null;
		}
		UndoObject undoObj = deq.pop();
		redoList
			.computeIfAbsent(wbId, id -> new LimitedLinkedList<>())
			.push(undoObj);
		return undoObj;
	}

	private void cleanRedo(Long wbId) {
		if (wbId == null) {
			return;
		}
		Deque<UndoObject> redoDeq = redoList.get(wbId);
		if (redoDeq != null) {
			redoDeq.clear();
		}
	}

	private UndoObject getRedo(Long wbId) {
		if (wbId == null) {
			return null;
		}
		Deque<UndoObject> deq = redoList.get(wbId);
		if (deq == null || deq.isEmpty()) {
			return null;
		}
		return deq.pop();
	}

	private static class LimitedLinkedList<T> extends LinkedList<T> {
		private static final long serialVersionUID = 1L;

		@Override
		public void push(T e) {
			super.push(e);
			while (size() > UNDO_SIZE) {
				removeLast();
			}
		}
	}

	public String saveWb(Long roomId, Long wbId, String name) {
		Whiteboard wb = wbm.get(roomId).get(wbId);
		FileItem f = new FileItem();
		f.setType(BaseFileItem.Type.WML_FILE);
		f.setRoomId(roomId);
		f.setHash(randomUUID().toString());
		f.setName(name);
		f = fileDao.update(f);
		return wb.save(f.getFile().toPath());
	}

	private StringBuilder loadWhiteboards(StringBuilder sb, Client cl, Whiteboards wbs, Set<Entry<Long, Whiteboard>> boardSet) {
		for (Entry<Long, Whiteboard> entry : boardSet) {
			Whiteboard wb = entry.getValue();
			sb.append(new StringBuilder("WbArea.create(").append(wb.getAddJson()).append(");"));
			JSONArray arr = new JSONArray();
			for (JSONObject o : wb.list()) {
				arr.put(addFileUrl(cl, wbs.getUid(), o, null));
			}
			sb.append("WbArea.load(").append(getObjWbJson(entry.getKey(), arr).toString(new NullStringer())).append(");");
		}
		return sb;
	}
}
