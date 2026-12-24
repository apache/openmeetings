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
package org.apache.openmeetings.web.mediaserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import jakarta.inject.Inject;

import org.apache.openmeetings.db.dao.record.RecordingDao;
import org.apache.openmeetings.db.dao.room.RoomDao;
import org.apache.openmeetings.db.dao.user.UserDao;
import org.apache.openmeetings.db.entity.basic.Client;
import org.apache.openmeetings.db.entity.basic.Client.Activity;
import org.apache.openmeetings.db.entity.basic.Client.StreamType;
import org.apache.openmeetings.db.entity.basic.IWsClient;
import org.apache.openmeetings.db.entity.basic.ScreenStreamDesc;
import org.apache.openmeetings.db.entity.basic.StreamDesc;
import org.apache.openmeetings.db.entity.basic.WebcamStreamDesc;
import org.apache.openmeetings.db.entity.record.Recording;
import org.apache.openmeetings.db.entity.room.Room;
import org.apache.openmeetings.mediaserver.KRoom;
import org.apache.openmeetings.mediaserver.KStream;
import org.apache.openmeetings.mediaserver.KTestStream;
import org.apache.openmeetings.mediaserver.KurentoHandler;
import org.apache.openmeetings.mediaserver.StreamProcessor;
import org.apache.openmeetings.util.OmFileHelper;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.apache.openmeetings.web.app.ClientManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.Timeout;
import org.kurento.client.Continuation;
import org.kurento.client.KurentoClient;
import org.kurento.client.MediaObject;
import org.kurento.client.MediaPipeline;
import org.kurento.client.PlayerEndpoint;
import org.kurento.client.RecorderEndpoint;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.BindMode;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import com.github.openjson.JSONArray;
import com.github.openjson.JSONObject;

@Testcontainers
public class TestKms extends AbstractOmServerTest {
	private static final String KMS_IMAGE = "kurento/kurento-media-server:7.3.0";
	private static final int KMS_PORT = 8888;
	// worst case: one missed kurento.check.timeout cycle
	private static final long CONNECT_TIMEOUT_MS = 60_000;
	private static final long STREAM_TIMEOUT_MS = 30_000;
	// minimal browser-like offer: PCMU + VP8, no m=direction lines (sendrecv by default)
	private static final String OFFER_SDP = """
			v=0
			o=- 10000 2 IN IP4 127.0.0.1
			s=OpenMeetings
			t=0 0
			a=group:BUNDLE 0 1
			m=audio 9 UDP/TLS/RTP/SAVPF 0
			c=IN IP4 127.0.0.1
			a=rtcp:9 IN IP4 127.0.0.1
			a=ice-ufrag:kms-test
			a=ice-pwd:kms-test-pwd-0123456789
			a=fingerprint:sha-256 72:78:41:aa:65:56:97:cf:55:83:92:cc:7e:69:b4:1c:6d:70:82:1d:7e:70:62:7b:7d:6b:86:8a:79:66:7c:6f
			a=setup:actpass
			a=rtpmap:0 PCMU/8000
			a=mid:0
			m=video 9 UDP/TLS/RTP/SAVPF 96
			c=IN IP4 127.0.0.1
			a=rtcp:9 IN IP4 127.0.0.1
			a=ice-ufrag:kms-test
			a=ice-pwd:kms-test-pwd-0123456789
			a=fingerprint:sha-256 72:78:41:aa:65:56:97:cf:55:83:92:cc:7e:69:b4:1c:6d:70:82:1d:7e:70:62:7b:7d:6b:86:8a:79:66:7c:6f
			a=rtpmap:96 VP8/90000
			a=mid:1
			""";
	// screen sharing and video-only offers carry no audio track
	private static final String VIDEO_SDP = """
			v=0
			o=- 10001 2 IN IP4 127.0.0.1
			s=OpenMeetings
			t=0 0
			m=video 9 UDP/TLS/RTP/SAVPF 96
			c=IN IP4 127.0.0.1
			a=rtcp:9 IN IP4 127.0.0.1
			a=ice-ufrag:kms-test
			a=ice-pwd:kms-test-pwd-0123456789
			a=fingerprint:sha-256 72:78:41:aa:65:56:97:cf:55:83:92:cc:7e:69:b4:1c:6d:70:82:1d:7e:70:62:7b:7d:6b:86:8a:79:66:7c:6f
			a=rtpmap:96 VP8/90000
			a=mid:1
			""";
	private static final String AUDIO_SDP = """
			v=0
			o=- 10002 2 IN IP4 127.0.0.1
			s=OpenMeetings
			t=0 0
			m=audio 9 UDP/TLS/RTP/SAVPF 0
			c=IN IP4 127.0.0.1
			a=rtcp:9 IN IP4 127.0.0.1
			a=ice-ufrag:kms-test
			a=ice-pwd:kms-test-pwd-0123456789
			a=fingerprint:sha-256 72:78:41:aa:65:56:97:cf:55:83:92:cc:7e:69:b4:1c:6d:70:82:1d:7e:70:62:7b:7d:6b:86:8a:79:66:7c:6f
			a=rtpmap:0 PCMU/8000
			a=mid:0
			""";
	private static final String ICE_CANDIDATE = "candidate:1 1 UDP 2130706431 192.168.100.10 31337 typ host";
	// KMS writes the test recordings under omHome/data/streams, mounted at the same path
	static final File STREAMS_DIR = new File(System.getProperty("om.home", "."), "data/streams");

	static {
		// pre-create so Docker does not own the bind-mounted directory
		STREAMS_DIR.mkdirs();
	}

	@Container
	static final GenericContainer<?> kms = new GenericContainer<>(DockerImageName.parse(KMS_IMAGE))
			.withExposedPorts(KMS_PORT)
			.withFileSystemBind(STREAMS_DIR.getAbsolutePath(), STREAMS_DIR.getAbsolutePath(), BindMode.READ_WRITE);

	@Inject
	private KurentoHandler kHandler;
	@Inject
	private StreamProcessor streamProcessor;
	@Inject
	private ClientManager clientManager;
	@Inject
	private RecordingDao recDao;
	@Inject
	private RoomDao roomDao;
	@Inject
	private UserDao userDao;

	private String origWsUrl;
	private int origFlowoutTimeout;

	@Override
	@BeforeEach
	public void serverSetup(TestInfo testInfo) throws Exception {
		super.serverSetup(testInfo);
		origWsUrl = (String)ReflectionTestUtils.getField(kHandler, "kurentoWsUrl");
		origFlowoutTimeout = (int)ReflectionTestUtils.getField(KurentoHandler.class, "flowoutTimeout");
		ReflectionTestUtils.setField(kHandler, "kurentoWsUrl", "ws://127.0.0.1:" + kms.getMappedPort(KMS_PORT) + "/kurento");
		waitForConnection();
	}

	@AfterEach
	void restoreKurentoUrl() {
		if (origWsUrl != null) {
			ReflectionTestUtils.setField(kHandler, "kurentoWsUrl", origWsUrl);
		}
		ReflectionTestUtils.setField(KurentoHandler.class, "flowoutTimeout", origFlowoutTimeout);
	}

	@Test
	@Timeout(10)
	void kmsIsConnected() {
		assertTrue(isConnected());
	}

	@Test
	@Timeout(60)
	void orphanPipelineIsCreatedAndDropped() throws Exception {
		CompletableFuture<Void> committed = new CompletableFuture<>();
		MediaPipeline pipe = ReflectionTestUtils.invokeMethod(kHandler, "createPipiline",
				Map.of(KurentoHandler.TAG_ROOM, "1", KurentoHandler.TAG_STREAM_UID, "unknown-stream"),
				continuation(committed));
		assertNotNull(pipe, "pipeline should be created in KMS");
		committed.get(30, TimeUnit.SECONDS);

		CompletableFuture<String> destroyed = new CompletableFuture<>();
		KurentoClient client = ReflectionTestUtils.invokeMethod(kHandler, "getClient");
		client.getServerManager().addObjectDestroyedListener(evt -> destroyed.complete(evt.getObjectId()));
		assertTrue(destroyed.get(10, TimeUnit.SECONDS).equals(pipe.getId()),
				"watchdog should drop a pipeline without a registered stream");
	}

	@Test
	@Timeout(90)
	void validPipelineSurvivesWatchdogAndListenerJoins() {
		// no real media flows, so the 5 s flowout timeout would race with the assertions
		ReflectionTestUtils.setField(KurentoHandler.class, "flowoutTimeout", 300);
		Room room = newRoom();
		Client sender = newClient(room);
		Client listener = newClient(room);
		StreamDesc sd = sender.addStream(StreamType.WEBCAM, Activity.AUDIO_VIDEO);
		Set<String> destroyed = destroyedObjects();
		try {
			kHandler.onMessage(sender, kurentoMsg("broadcastStarted", sd.getUid(), OFFER_SDP));
			KStream stream = waitForStream(sd.getUid());
			waitForOutgoingMedia(stream);
			MediaPipeline pipe = ReflectionTestUtils.invokeMethod(stream, "getPipeline");
			assertNotNull(pipe);

			// KWatchDogCreate re-checks a pipeline kurento.object.check.timeout (200 ms) after its creation
			sleep(1500);
			assertFalse(destroyed.contains(pipe.getId()), "watchdog must not drop a pipeline with a registered stream");

			// real SDP negotiation against KMS for a receiving participant
			kHandler.onMessage(listener, kurentoMsg("addListener", null, OFFER_SDP).put("sender", sd.getUid()));
			assertTrue(stream.contains(listener.getUid()));
		} finally {
			clientManager.exit(listener);
			clientManager.exit(sender);
			roomDao.delete(room, null);
		}
	}

	@Test
	@Timeout(120)
	void testStreamIsRecordedAndReleasedOnRemove() {
		cleanStreamsDir();
		TestWsClient c = new TestWsClient();
		Set<String> destroyed = destroyedObjects();
		MediaPipeline pipe;
		File recorded;
		try {
			kHandler.onMessage(c, testMsg("wannaRecord"));
			kHandler.onMessage(c, testMsg("record")
					.put("sdpOffer", OFFER_SDP).put("audio", true).put("video", true));
			KTestStream stream = waitForTestStream(c);
			RecorderEndpoint recorder = waitForField(stream, "recorder");
			waitForKmsObject(recorder);
			recorded = waitForRecordedFile();
			pipe = (MediaPipeline)ReflectionTestUtils.getField(stream, "pipeline");

			// without a WebRTC peer no media flows, so KMS never emits the recording-state
			// event and the 5 s auto-stop scheduled from that listener is not even armed
			assertFalse(destroyed.contains(pipe.getId()), "watchdog must not drop a recording pipeline");
		} finally {
			kHandler.remove(c);
		}

		// kHandler.remove releases the stream and its KMS objects
		long deadline = System.currentTimeMillis() + 20_000;
		while (!destroyed.contains(pipe.getId())) {
			nap(deadline, "kHandler.remove to release the test pipeline");
		}
		assertTrue(recorded.exists(), "KMS should leave the recorded file behind");
	}

	@Test
	@Timeout(120)
	void testStreamPlaysRecordedFile() throws IOException {
		cleanStreamsDir();
		File fixture = copyFixture();
		TestWsClient c = new TestWsClient();
		Set<String> destroyed = destroyedObjects();
		try {
			kHandler.onMessage(c, testMsg("wannaPlay"));
			kHandler.onMessage(c, testMsg("record")
					.put("sdpOffer", OFFER_SDP).put("audio", true).put("video", true));
			KTestStream stream = waitForTestStream(c);
			waitForField(stream, "webRtcEndpoint");
			MediaPipeline recPipe = (MediaPipeline)ReflectionTestUtils.getField(stream, "pipeline");

			// nothing is recorded without a WebRTC peer, so point the player at a real file
			ReflectionTestUtils.setField(stream, "recPath", OmFileHelper.getRecUri(fixture));
			kHandler.onMessage(c, testMsg("play").put("sdpOffer", OFFER_SDP));
			PlayerEndpoint player = waitForField(stream, "player");
			waitForKmsObject(player);

			MediaPipeline playPipe = (MediaPipeline)ReflectionTestUtils.getField(stream, "pipeline");
			assertNotEquals(recPipe.getId(), playPipe.getId());
			assertTrue(destroyed.contains(recPipe.getId()), "play must release the recording pipeline");
			// KWatchDogCreate re-checks a pipeline kurento.object.check.timeout (200 ms) after its creation
			sleep(1500);
			assertFalse(destroyed.contains(playPipe.getId()), "watchdog must not drop a test pipeline");
		} finally {
			kHandler.remove(c);
		}
	}

	@Test
	@Timeout(120)
	void screenShareIsStartedListenedAndStopped() {
		// no real media flows, so the 5 s flowout timeout would race with the assertions
		ReflectionTestUtils.setField(KurentoHandler.class, "flowoutTimeout", 300);
		Room room = newRoom();
		Client sender = newClient(room);
		sender.allow(Room.Right.SHARE);
		Client listener = newClient(room);
		Set<String> destroyed = destroyedObjects();
		try {
			kHandler.onMessage(sender, new JSONObject()
					.put("id", "wannaShare")
					.put("shareType", "window")
					.put("fps", "10"));
			assertTrue(streamProcessor.isSharing(room.getId()));
			ScreenStreamDesc sd = sender.getScreenStream().get();
			kHandler.onMessage(sender, kurentoMsg("broadcastStarted", sd.getUid(), VIDEO_SDP));
			KStream stream = waitForStream(sd.getUid());
			waitForOutgoingMedia(stream);
			MediaPipeline pipe = ReflectionTestUtils.invokeMethod(stream, "getPipeline");
			assertNotNull(pipe);

			// KWatchDogCreate re-checks a pipeline kurento.object.check.timeout (200 ms) after its creation
			sleep(1500);
			assertFalse(destroyed.contains(pipe.getId()), "watchdog must not drop a screen sharing pipeline");

			// real SDP negotiation against KMS for a receiving participant
			kHandler.onMessage(listener, kurentoMsg("addListener", null, VIDEO_SDP).put("sender", sd.getUid()));
			assertTrue(stream.contains(listener.getUid()));
			kHandler.onMessage(sender, iceMsg(sd.getUid(), sd.getUid()));
			kHandler.onMessage(sender, iceMsg(sd.getUid(), listener.getUid()));
			kHandler.onMessage(sender, new JSONObject().put("id", "broadcastRestarted").put("uid", sd.getUid()));
			kHandler.onMessage(sender, new JSONObject().put("id", "pauseSharing").put("uid", sd.getUid()));

			assertFalse(streamProcessor.isSharing(room.getId()));
			assertTrue(sender.getScreenStream().isEmpty());
			waitForNoStream(sd.getUid());
			waitForDestroyed(destroyed, pipe.getId());
			// sharing has already ended, the message must be ignored
			kHandler.onMessage(sender, new JSONObject().put("id", "errorSharing"));
		} finally {
			clientManager.exit(listener);
			clientManager.exit(sender);
			roomDao.delete(room, null);
		}
	}

	@Test
	@Timeout(120)
	void screenRecordingIsStartedPausedAndStopped() {
		ReflectionTestUtils.setField(KurentoHandler.class, "flowoutTimeout", 300);
		Room room = newRoom();
		room.setAllowRecording(true);
		roomDao.update(room, null);
		Client sender = newClient(room);
		sender.allow(Room.Right.SHARE, Room.Right.MODERATOR);
		Client listener = newClient(room);
		File roomDir = new File(STREAMS_DIR, String.valueOf(room.getId()));
		deleteRecursively(roomDir);
		try {
			kHandler.onMessage(sender, new JSONObject()
					.put("id", "wannaShare")
					.put("shareType", "window")
					.put("fps", "10"));
			assertTrue(streamProcessor.isSharing(room.getId()));
			kHandler.onMessage(sender, new JSONObject()
					.put("id", "wannaRecord")
					.put("shareType", "window")
					.put("fps", "10"));
			assertTrue(streamProcessor.isRecording(room.getId()));

			ScreenStreamDesc sd = sender.getScreenStream().get();
			kHandler.onMessage(sender, kurentoMsg("broadcastStarted", sd.getUid(), VIDEO_SDP));
			KStream stream = waitForStream(sd.getUid());
			waitForOutgoingMedia(stream);
			RecorderEndpoint recorder = waitForField(stream, "recorder");
			waitForKmsObject(recorder);
			File chunk = waitForChunkFile(roomDir);
			assertTrue(chunk.getName().startsWith("rec_"), "expected a recording chunk, got " + chunk.getName());

			KRoom kRoom = kRoom(room.getId());
			Long recId = kRoom.getRecordingId();
			assertNotNull(recId);
			List<Recording> recs = recDao.getByRoomId(room.getId());
			assertEquals(1, recs.size());
			assertEquals(recId, recs.get(0).getId());
			assertEquals(Recording.Status.RECORDING, recs.get(0).getStatus());

			kHandler.onMessage(listener, kurentoMsg("addListener", null, VIDEO_SDP).put("sender", sd.getUid()));
			assertTrue(stream.contains(listener.getUid()));
			// pausing while recording releases only the listeners, the stream keeps recording
			kHandler.onMessage(sender, new JSONObject().put("id", "pauseSharing").put("uid", sd.getUid()));
			assertFalse(stream.contains(listener.getUid()));
			assertTrue(streamProcessor.hasStream(sd.getUid()));

			kHandler.onMessage(sender, new JSONObject().put("id", "stopRecord"));
			// KMS never completes the stop of a recorder that received no media,
			// so the pipeline teardown chained behind that stop is not observable
			waitForNoStream(sd.getUid());

			Recording rec = recDao.get(recId);
			assertNotNull(rec.getRecordEnd());
			// without real media no chunk event reached the DAO, so the conversion errors out
			long deadline = System.currentTimeMillis() + STREAM_TIMEOUT_MS;
			while (recDao.get(recId).getStatus() == Recording.Status.RECORDING) {
				nap(deadline, "recording " + recId + " to leave the RECORDING status");
			}
			assertNull(kRoom.getRecordingId());
		} finally {
			clientManager.exit(listener);
			clientManager.exit(sender);
			roomDao.delete(room, null);
		}
	}

	@Test
	@Timeout(90)
	void webcamActivityIsToggledAndDevicesAreAltered() {
		Room room = newRoom();
		Client c = newClient(room);
		c.setMic(0).setCam(0);
		Client micOff = newClient(room);
		Client noAudioRight = newClient(room);
		noAudioRight.deny(Room.Right.AUDIO);
		Set<String> destroyed = destroyedObjects();
		try {
			kHandler.onMessage(c, new JSONObject().put("id", "toggleActivity").put("activity", Activity.AUDIO.name()));
			WebcamStreamDesc cam = c.getCamStreams().findFirst().get();
			assertFalse(streamProcessor.hasStream(cam.getUid()), "no stream before the broadcast is started");

			kHandler.onMessage(c, kurentoMsg("broadcastStarted", cam.getUid(), OFFER_SDP));
			KStream stream = waitForStream(cam.getUid());
			waitForOutgoingMedia(stream);
			MediaPipeline pipe = ReflectionTestUtils.invokeMethod(stream, "getPipeline");
			assertNotNull(pipe);

			kHandler.onMessage(c, new JSONObject()
					.put("id", "devicesAltered")
					.put("uid", cam.getUid())
					.put("audio", false)
					.put("video", false));

			// toggling the mic back on must not drop the running broadcast
			kHandler.onMessage(c, new JSONObject().put("id", "toggleActivity").put("activity", Activity.AUDIO.name()));
			assertTrue(streamProcessor.hasStream(cam.getUid()));

			// toggling the mic off again stops the broadcast entirely
			kHandler.onMessage(c, new JSONObject().put("id", "toggleActivity").put("activity", Activity.AUDIO.name()));
			assertTrue(c.getCamStreams().findFirst().isEmpty());
			waitForNoStream(cam.getUid());
			waitForDestroyed(destroyed, pipe.getId());

			// the mic is off / no audio right: both toggles must be ignored
			kHandler.onMessage(micOff, new JSONObject().put("id", "toggleActivity").put("activity", Activity.AUDIO.name()));
			assertTrue(micOff.getCamStreams().findFirst().isEmpty());
			kHandler.onMessage(noAudioRight, new JSONObject().put("id", "toggleActivity").put("activity", Activity.AUDIO.name()));
			assertTrue(noAudioRight.getCamStreams().findFirst().isEmpty());
		} finally {
			clientManager.exit(c);
			clientManager.exit(micOff);
			clientManager.exit(noAudioRight);
			roomDao.delete(room, null);
		}
	}

	@Test
	@Timeout(90)
	void mediaProfilesFollowTheAllowedActivities() {
		Room room = newRoom();
		Client videoOnly = newClient(room);
		videoOnly.deny(Room.Right.AUDIO);
		videoOnly.setCam(0);
		Client audioOnly = newClient(room);
		audioOnly.deny(Room.Right.VIDEO);
		audioOnly.setMic(0);
		Client noVideoRight = newClient(room);
		noVideoRight.deny(Room.Right.VIDEO);
		noVideoRight.setMic(0);
		Client listener = newClient(room);
		try {
			kHandler.onMessage(videoOnly, new JSONObject().put("id", "toggleActivity").put("activity", Activity.VIDEO.name()));
			StreamDesc videoDesc = videoOnly.getCamStreams().findFirst().get();
			kHandler.onMessage(videoOnly, kurentoMsg("broadcastStarted", videoDesc.getUid(), VIDEO_SDP));
			KStream videoStream = waitForStream(videoDesc.getUid());
			waitForOutgoingMedia(videoStream);
			assertEquals("VIDEO_ONLY", videoStream.getType().name());
			assertEquals("WEBM_VIDEO_ONLY", videoStream.getProfile());

			kHandler.onMessage(audioOnly, new JSONObject().put("id", "toggleActivity").put("activity", Activity.AUDIO.name()));
			StreamDesc audioDesc = audioOnly.getCamStreams().findFirst().get();
			kHandler.onMessage(audioOnly, kurentoMsg("broadcastStarted", audioDesc.getUid(), AUDIO_SDP));
			KStream audioStream = waitForStream(audioDesc.getUid());
			waitForOutgoingMedia(audioStream);
			assertEquals("AUDIO_ONLY", audioStream.getType().name());
			assertEquals("WEBM_AUDIO_ONLY", audioStream.getProfile());

			// the offer asks for video the client has no right for, the broadcast must not start
			kHandler.onMessage(noVideoRight, new JSONObject().put("id", "toggleActivity").put("activity", Activity.AUDIO.name()));
			StreamDesc deniedDesc = noVideoRight.getCamStreams().findFirst().get();
			kHandler.onMessage(noVideoRight, kurentoMsg("broadcastStarted", deniedDesc.getUid(), OFFER_SDP));
			KStream deniedStream = waitForStream(deniedDesc.getUid());
			assertNull(ReflectionTestUtils.getField(deniedStream, "outgoingMedia"), "the rights gate must refuse the outgoing endpoint");

			// a stream without media must not accept listeners
			kHandler.onMessage(listener, kurentoMsg("addListener", null, AUDIO_SDP).put("sender", deniedDesc.getUid()));
			assertFalse(deniedStream.contains(listener.getUid()));
		} finally {
			clientManager.exit(videoOnly);
			clientManager.exit(audioOnly);
			clientManager.exit(noVideoRight);
			clientManager.exit(listener);
			roomDao.delete(room, null);
		}
	}

	@Test
	@Timeout(30)
	void turnServersAreBuiltFromConfig() {
		Room room = newRoom();
		Client c = newClient(room);
		try {
			// no url configured -> nothing to serve
			ReflectionTestUtils.setField(kHandler, "turnUrl", null);
			assertEquals(0, kHandler.getTurnServers(c).length());

			// static credentials: the stun url is kept, a bare host gets a turn: prefix
			ReflectionTestUtils.setField(kHandler, "turnMode", "static");
			ReflectionTestUtils.setField(kHandler, "turnUser", "omuser");
			ReflectionTestUtils.setField(kHandler, "turnSecret", "omsecret");
			ReflectionTestUtils.setField(kHandler, "turnUrl", "stun:stun.example.org:3478,turn.example.org:5060");
			JSONObject staticTurn = kHandler.getTurnServers(c).getJSONObject(0);
			assertEquals("omuser", staticTurn.getString("username"));
			assertEquals("omsecret", staticTurn.getString("credential"));
			assertEquals(List.of("stun:stun.example.org:3478", "turn:turn.example.org:5060"), turnUrls(staticTurn));

			// rest credentials: a time-limited username keyed by the client uid + an HMAC-SHA1 credential
			ReflectionTestUtils.setField(kHandler, "turnMode", "rest");
			JSONObject restTurn = kHandler.getTurnServers(c).getJSONObject(0);
			assertTrue(restTurn.getString("username").endsWith(":" + c.getUid()),
					"rest username should end with the client uid, got " + restTurn.getString("username"));
			assertEquals(20, Base64.getDecoder().decode(restTurn.getString("credential")).length,
					"rest credential should be a SHA-1 HMAC");
		} finally {
			clientManager.exit(c);
			roomDao.delete(room, null);
		}
	}

	@Test
	@Timeout(60)
	void rightsUpdatedStopsTheRevokedShare() {
		Room room = newRoom();
		Client c = newClient(room);
		c.allow(Room.Right.SHARE);
		try {
			kHandler.onMessage(c, new JSONObject()
					.put("id", "wannaShare")
					.put("shareType", "window")
					.put("fps", "10"));
			assertTrue(c.getScreenStream().isPresent());

			// the share right is revoked while the client still holds a screen stream
			c.deny(Room.Right.SHARE);
			streamProcessor.rightsUpdated(c);

			// the screen stream is removed and the room stops sharing
			assertTrue(c.getScreenStream().isEmpty());
			assertFalse(streamProcessor.isSharing(room.getId()));
		} finally {
			clientManager.exit(c);
			roomDao.delete(room, null);
		}
	}

	private Room newRoom() {
		Room room = new Room();
		room.setName("KMS-ROOM-" + UUID.randomUUID());
		room.setType(Room.Type.CONFERENCE);
		return roomDao.update(room, null);
	}

	private Client newClient(Room room) {
		Client c = new Client(UUID.randomUUID().toString(), 0, userDao.get(1L), null);
		c.setRoom(room);
		c.allow(Room.Right.AUDIO, Room.Right.VIDEO);
		c.setRemoteAddress("127.0.0.1");
		clientManager.add(c);
		return c;
	}

	private static JSONObject kurentoMsg(String id, String uid, String sdpOffer) {
		JSONObject msg = new JSONObject()
				.put("id", id)
				.put("sdpOffer", sdpOffer);
		if (uid != null) {
			msg.put("uid", uid);
		}
		return msg;
	}

	private static JSONObject testMsg(String id) {
		return new JSONObject().put(KurentoHandler.TAG_MODE, KurentoHandler.MODE_TEST).put("id", id);
	}

	private KTestStream waitForTestStream(IWsClient c) {
		long deadline = System.currentTimeMillis() + STREAM_TIMEOUT_MS;
		Object processor = ReflectionTestUtils.getField(kHandler, "testProcessor");
		while (true) {
			@SuppressWarnings("unchecked")
			Map<String, KTestStream> streams = (Map<String, KTestStream>)ReflectionTestUtils.getField(processor, "streamByUid");
			KTestStream stream = streams.get(c.getUid());
			if (stream != null) {
				return stream;
			}
			nap(deadline, "test stream " + c.getUid() + " to be registered");
		}
	}

	private <T> T waitForField(Object target, String name) {
		long deadline = System.currentTimeMillis() + STREAM_TIMEOUT_MS;
		while (true) {
			@SuppressWarnings("unchecked")
			T value = (T)ReflectionTestUtils.getField(target, name);
			if (value != null) {
				return value;
			}
			nap(deadline, target.getClass().getSimpleName() + "." + name + " to be set");
		}
	}

	private void waitForKmsObject(MediaObject obj) {
		long deadline = System.currentTimeMillis() + STREAM_TIMEOUT_MS;
		while (true) {
			String name = null;
			try {
				name = obj.getName();
			} catch (Exception e) {
				// object is not in KMS yet
			}
			if (name != null) {
				return;
			}
			nap(deadline, "object " + obj.getId() + " to be created in KMS");
		}
	}

	private File waitForRecordedFile() {
		long deadline = System.currentTimeMillis() + STREAM_TIMEOUT_MS;
		while (true) {
			File[] files = OmFileHelper.getStreamsDir().listFiles((d, n) -> n.startsWith(OmFileHelper.TEST_SETUP_PREFIX));
			if (files != null && files.length > 0) {
				return files[0];
			}
			nap(deadline, "KMS to create the recorded file");
		}
	}

	private static void cleanStreamsDir() {
		File[] files = OmFileHelper.getStreamsDir().listFiles((d, n) -> n.startsWith(OmFileHelper.TEST_SETUP_PREFIX));
		if (files != null) {
			for (File f : files) {
				f.delete();
			}
		}
	}

	private File copyFixture() throws IOException {
		File target = new File(OmFileHelper.getStreamsDir(), "kms-play-fixture.webm");
		try (InputStream in = Objects.requireNonNull(getClass().getResourceAsStream("test-setup.webm"))) {
			Files.copy(in, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
		}
		return target;
	}

	private Set<String> destroyedObjects() {
		Set<String> destroyed = ConcurrentHashMap.newKeySet();
		KurentoClient client = ReflectionTestUtils.invokeMethod(kHandler, "getClient");
		client.getServerManager().addObjectDestroyedListener(evt -> destroyed.add(evt.getObjectId()));
		return destroyed;
	}

	private KStream waitForStream(String uid) {
		long deadline = System.currentTimeMillis() + STREAM_TIMEOUT_MS;
		while (true) {
			KStream stream = streamProcessor.getStreams().stream()
					.filter(s -> s.getUid().equals(uid))
					.findFirst()
					.orElse(null);
			if (stream != null) {
				return stream;
			}
			nap(deadline, "stream " + uid + " to be registered");
		}
	}

	private void waitForOutgoingMedia(KStream stream) {
		long deadline = System.currentTimeMillis() + STREAM_TIMEOUT_MS;
		while (ReflectionTestUtils.getField(stream, "outgoingMedia") == null) {
			nap(deadline, "KStream " + stream.getUid() + " to create its outgoing endpoint");
		}
	}

	private static JSONObject iceMsg(String uid, String luid) {
		return new JSONObject()
				.put("id", "onIceCandidate")
				.put("uid", uid)
				.put("luid", luid)
				.put(KurentoHandler.PARAM_CANDIDATE, new JSONObject()
						.put(KurentoHandler.PARAM_CANDIDATE, ICE_CANDIDATE)
						.put("sdpMid", "1")
						.put("sdpMLineIndex", 0));
	}

	private static List<String> turnUrls(JSONObject turn) {
		JSONArray urls = turn.getJSONArray("urls");
		List<String> list = new ArrayList<>();
		for (int i = 0; i < urls.length(); i++) {
			list.add(urls.getString(i));
		}
		return list;
	}

	private void waitForNoStream(String uid) {
		long deadline = System.currentTimeMillis() + STREAM_TIMEOUT_MS;
		while (streamProcessor.hasStream(uid)) {
			nap(deadline, "stream " + uid + " to be released");
		}
	}

	private void waitForDestroyed(Set<String> destroyed, String objectId) {
		long deadline = System.currentTimeMillis() + STREAM_TIMEOUT_MS;
		while (!destroyed.contains(objectId)) {
			nap(deadline, "KMS object " + objectId + " to be destroyed");
		}
	}

	private File waitForChunkFile(File dir) {
		long deadline = System.currentTimeMillis() + STREAM_TIMEOUT_MS;
		while (true) {
			File[] files = dir.listFiles((d, n) -> n.startsWith("rec_"));
			if (files != null && files.length > 0) {
				return files[0];
			}
			nap(deadline, "KMS to create the recording chunk in " + dir);
		}
	}

	private KRoom kRoom(Long roomId) {
		return ReflectionTestUtils.invokeMethod(kHandler, "getRoom", roomId);
	}

	private static void deleteRecursively(File dir) {
		File[] files = dir.listFiles();
		if (files == null) {
			return;
		}
		for (File f : files) {
			if (f.isDirectory()) {
				deleteRecursively(f);
			} else {
				f.delete();
			}
		}
		dir.delete();
	}

	private void nap(long deadline, String what) {
		if (System.currentTimeMillis() > deadline) {
			fail("Timed out waiting for " + what);
		}
		sleep(500);
	}

	private void waitForConnection() {
		long deadline = System.currentTimeMillis() + CONNECT_TIMEOUT_MS;
		while (!isConnected()) {
			if (System.currentTimeMillis() > deadline) {
				fail("KMS did not connect within " + CONNECT_TIMEOUT_MS + " ms");
			}
			sleep(500);
		}
	}

	private boolean isConnected() {
		return (boolean)ReflectionTestUtils.invokeMethod(kHandler, "isConnected");
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			fail("Interrupted while waiting for KMS");
		}
	}

	private static Continuation<Void> continuation(CompletableFuture<Void> future) {
		return new Continuation<>() {
			@Override
			public void onSuccess(Void v) {
				future.complete(v);
			}

			@Override
			public void onError(Throwable t) {
				future.completeExceptionally(t);
			}
		};
	}

	private static final class TestWsClient implements IWsClient {
		private final String uid = UUID.randomUUID().toString();
		private final String sessionId = UUID.randomUUID().toString();

		@Override
		public String getUid() {
			return uid;
		}

		@Override
		public int getPageId() {
			return 0;
		}

		@Override
		public String getSessionId() {
			return sessionId;
		}
	}
}
