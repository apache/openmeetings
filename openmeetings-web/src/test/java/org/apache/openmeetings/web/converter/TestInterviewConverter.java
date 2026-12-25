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
package org.apache.openmeetings.web.converter;

import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_PATH_FFMPEG;
import static org.apache.openmeetings.util.OpenmeetingsVariables.CONFIG_PATH_SOX;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.openmeetings.core.converter.InterviewConverter;
import org.apache.openmeetings.db.dao.file.FileItemLogDao;
import org.apache.openmeetings.db.dao.record.RecordingChunkDao;
import org.apache.openmeetings.db.dao.record.RecordingDao;
import org.apache.openmeetings.db.entity.basic.Configuration;
import org.apache.openmeetings.db.entity.file.BaseFileItem;
import org.apache.openmeetings.db.entity.file.FileItemLog;
import org.apache.openmeetings.db.entity.record.Recording;
import org.apache.openmeetings.db.entity.record.RecordingChunk;
import org.apache.openmeetings.util.OmFileHelper;
import org.apache.openmeetings.util.process.ProcessHelper;
import org.apache.openmeetings.util.process.ProcessResult;
import org.apache.openmeetings.web.AbstractOmServerTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.images.builder.ImageFromDockerfile;

import com.github.dockerjava.api.model.Bind;
import com.github.dockerjava.api.model.Volume;
import jakarta.inject.Inject;

/**
 * Runs real ffmpeg/sox from a container: the host JVM only has to provide Docker.
 */
public class TestInterviewConverter extends AbstractOmServerTest {
	private static final long ROOM_ID = 1001L;
	private static final Date T0 = new Date(1_700_000_000_000L);
	private static final long DURATION = 2000L;
	private static String OM_HOME;
	static GenericContainer<?> tools;

	@Inject
	private InterviewConverter converter;
	@Inject
	private RecordingDao recordingDao;
	@Inject
	private RecordingChunkDao chunkDao;
	@Inject
	private FileItemLogDao logDao;

	private final Map<String, String> originalConfig = new HashMap<>();

	@SuppressWarnings("resource")
	@BeforeAll
	static void startTools() throws IOException {
		OM_HOME = new File(System.getProperty("om.home", ".")).getCanonicalPath();
		tools = new GenericContainer<>(
				new ImageFromDockerfile().withDockerfileFromBuilder(builder -> builder
						.from("ubuntu:24.04")
						.run("apt-get update && apt-get install -y ffmpeg sox && rm -rf /var/lib/apt/lists/*")))
				.withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withBinds(new Bind(OM_HOME, new Volume(OM_HOME))))
				.withCommand("sleep", "infinity");
		tools.start();
		waitFfmpegReady();
		generatePod("pod1", true, true);
		generatePod("pod2", true, true);
		generatePod("pod3", true, false);
		generatePod("pod4", false, true);
	}

	@AfterAll
	static void stopTools() {
		if (tools != null) {
			tools.stop();
		}
	}

	private static void waitFfmpegReady() {
		long deadline = System.currentTimeMillis() + 30_000L;
		IOException lastError = null;
		while (System.currentTimeMillis() < deadline) {
			try {
				if (tools.execInContainer("/usr/bin/ffmpeg", "-version").getExitCode() == 0) {
					return;
				}
			} catch (IOException e) {
				lastError = e;
				try {
					Thread.sleep(500L);
				} catch (InterruptedException e2) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException(e2);
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException(e);
			}
		}
		throw new IllegalStateException("ffmpeg is not available in the tools container", lastError);
	}

	private static void generatePod(String streamName, boolean withVideo, boolean withAudio) throws IOException {
		File file = new File(OmFileHelper.getStreamsSubDir(ROOM_ID), streamName + ".webm");
		file.getParentFile().mkdirs();
		List<String> argv = new ArrayList<>(List.of("/usr/bin/ffmpeg", "-y"));
		if (withVideo) {
			argv.addAll(List.of("-f", "lavfi", "-i", "testsrc=duration=2:size=320x260:rate=10"));
		}
		if (withAudio) {
			argv.addAll(List.of("-f", "lavfi", "-i", "sine=frequency=440:duration=2"));
		}
		if (withVideo) {
			argv.addAll(List.of("-c:v", "libvpx", "-b:v", "100k"));
		}
		if (withAudio) {
			argv.addAll(List.of("-c:a", "libopus"));
		}
		if (withVideo && withAudio) {
			argv.add("-shortest");
		}
		argv.add(toContainerPath(file.getCanonicalPath()));
		ExecResult res = runInContainer(argv);
		assertEquals(0, res.getExitCode(), "cmd: " + argv + "\n" + res.getStdout() + res.getStderr());
		assertTrue(file.exists());
	}

	@BeforeEach
	void setUp() {
		// the converter is a singleton and caches the images after the first init
		ReflectionTestUtils.setField(converter, "interviewCam", null);
		ReflectionTestUtils.setField(converter, "interviewBlank", null);
		originalConfig.clear();
		for (String key : List.of(CONFIG_PATH_FFMPEG, CONFIG_PATH_SOX)) {
			Configuration c = cfgDao.forceGet(key);
			originalConfig.put(key, c == null ? null : c.getValue());
			if (c == null) {
				c = new Configuration();
				c.setKey(key);
			}
			c.setValue("/usr/bin");
			cfgDao.update(c, null);
		}
	}

	@AfterEach
	void restoreConfig() {
		originalConfig.forEach((key, value) -> {
			Configuration c = cfgDao.forceGet(key);
			if (c == null) {
				return;
			}
			if (value == null) {
				cfgDao.delete(c, null);
			} else {
				c.setValue(value);
				cfgDao.update(c, null);
			}
		});
	}

	@Test
	void testStartConversionNull() {
		assertDoesNotThrow(() -> converter.startConversion(null));
	}

	@Test
	void testSinglePod() {
		Recording r = newRecording();
		newChunk(r, "pod1", "s1", RecordingChunk.Type.AUDIO_VIDEO, T0, at(DURATION));
		convert(r);
		assertConversionLogsOk(r);
		r = recordingDao.get(r.getId());
		assertEquals(Recording.Status.PROCESSED, r.getStatus());
		assertNotNull(r.getHash());
		assertEquals(320, r.getWidth());
		assertEquals(260, r.getHeight());
		assertTrue(r.getFile().exists());
		assertTrue(r.getFile("png").exists());
		assertFalse(new File(OmFileHelper.getStreamsSubDir(ROOM_ID), "pod1_FULL_WAVE.wav").exists());
	}

	@Test
	void testTwoPodsGrid() {
		Recording r = newRecording();
		newChunk(r, "pod1", "s1", RecordingChunk.Type.AUDIO_VIDEO, T0, at(DURATION));
		newChunk(r, "pod2", "s2", RecordingChunk.Type.AUDIO_VIDEO, T0, at(DURATION));
		convert(r);
		assertConversionLogsOk(r);
		r = recordingDao.get(r.getId());
		assertEquals(Recording.Status.PROCESSED, r.getStatus());
		assertEquals(640, r.getWidth());
		assertEquals(260, r.getHeight());
		assertTrue(r.getFile().exists());
	}

	@Test
	void testAudioOnlyChunk() {
		Recording r = newRecording();
		newChunk(r, "pod4", "s1", RecordingChunk.Type.AUDIO_ONLY, T0, at(1000L));
		newChunk(r, "pod1", "s1", RecordingChunk.Type.AUDIO_VIDEO, at(1000L), at(DURATION));
		convert(r);
		assertConversionLogsOk(r);
		r = recordingDao.get(r.getId());
		assertEquals(Recording.Status.PROCESSED, r.getStatus());
		assertEquals(320, r.getWidth());
		assertEquals(260, r.getHeight());
		assertTrue(r.getFile().exists());
	}

	@Test
	void testVideoOnlyChunk() {
		Recording r = newRecording();
		newChunk(r, "pod3", "s1", RecordingChunk.Type.VIDEO_ONLY, T0, at(DURATION));
		convert(r);
		assertConversionLogsOk(r);
		r = recordingDao.get(r.getId());
		assertEquals(Recording.Status.PROCESSED, r.getStatus());
		assertEquals(320, r.getWidth());
		assertEquals(260, r.getHeight());
		assertTrue(r.getFile().exists());
	}

	@Test
	void testNoValidPods() {
		Recording r = newRecording();
		newChunk(r, "missing", "s1", RecordingChunk.Type.AUDIO_VIDEO, T0, at(DURATION));
		convert(r);
		assertEquals(Recording.Status.ERROR, recordingDao.get(r.getId()).getStatus());
	}

	@Test
	void testMissingImages(@TempDir Path tempHome) {
		File previous = OmFileHelper.getOmHome();
		OmFileHelper.setOmHome(tempHome.toFile());
		try {
			Recording r = newRecording();
			newChunk(r, "pod1", "s1", RecordingChunk.Type.AUDIO_VIDEO, T0, at(DURATION));
			converter.startConversion(r);
			assertEquals(Recording.Status.ERROR, recordingDao.get(r.getId()).getStatus());
		} finally {
			OmFileHelper.setOmHome(previous);
		}
	}

	// fails the test with the ffmpeg/sox output of every job that did not complete OK
	private void assertConversionLogsOk(Recording r) {
		List<FileItemLog> failed = logDao.get(r).stream().filter(l -> !l.isOk()).toList();
		assertTrue(failed.isEmpty(), String.join("\n", failed.stream().map(FileItemLog::getMessage).toList()));
	}

	private void convert(Recording r) {
		try (MockedStatic<ProcessHelper> mocked = mockStatic(ProcessHelper.class, CALLS_REAL_METHODS)) {
			mocked.when(() -> ProcessHelper.exec(anyString(), anyList()))
				.thenAnswer(inv -> execInContainer(inv.getArgument(0), inv.getArgument(1), false));
			mocked.when(() -> ProcessHelper.exec(anyString(), anyList(), anyBoolean()))
				.thenAnswer(inv -> execInContainer(inv.getArgument(0), inv.getArgument(1), inv.getArgument(2)));
			converter.startConversion(r);
		}
	}

	private ProcessResult execInContainer(String process, List<String> argv, boolean optional) {
		List<String> args = argv.stream().map(TestInterviewConverter::toContainerPath).toList();
		ExecResult res = runInContainer(args);
		return new ProcessResult()
			.setProcess(process)
			.setCommand(String.join(" ", args))
			.setExitCode(res.getExitCode())
			.setOut(res.getStdout())
			.setError(res.getStderr())
			.setOptional(optional);
	}

	private static ExecResult runInContainer(List<String> args) {
		try {
			return tools.execInContainer(args.toArray(String[]::new));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	// Windows canonical paths (C:\...) are mounted in the container as /c/...
	private static String toContainerPath(String arg) {
		String path = arg.replace('\\', '/');
		if (path.length() > 2 && Character.isLetter(path.charAt(0)) && path.charAt(1) == ':') {
			path = "/" + Character.toLowerCase(path.charAt(0)) + path.substring(2);
		}
		return path;
	}

	private static Date at(long offset) {
		return new Date(T0.getTime() + offset);
	}

	private Recording newRecording() {
		Recording r = new Recording();
		r.setRoomId(ROOM_ID);
		r.setType(BaseFileItem.Type.RECORDING);
		r.setRecordStart(T0);
		r.setRecordEnd(at(DURATION));
		r.setStatus(Recording.Status.NONE);
		return recordingDao.update(r);
	}

	private void newChunk(Recording r, String streamName, String sid, RecordingChunk.Type type, Date start, Date end) {
		RecordingChunk c = new RecordingChunk();
		c.setRecording(r);
		c.setStreamName(streamName);
		c.setSid(sid);
		c.setType(type);
		c.setStart(start);
		c.setEnd(end);
		c.setStreamStatus(RecordingChunk.Status.STOPPED);
		chunkDao.update(c);
	}
}
