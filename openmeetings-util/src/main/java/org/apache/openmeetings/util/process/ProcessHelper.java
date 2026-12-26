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
package org.apache.openmeetings.util.process;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.apache.openmeetings.util.CalendarHelper.format;
import static org.apache.openmeetings.util.OpenmeetingsVariables.getExtProcessTtl;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.CodingErrorAction;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ProcessHelper {
	public static final int MAX_LOG_SIZE = 1 * 1024 * 1024; // 1MB
	private static final String TRUNK_TAIL = "\n...[truncated]";
	private static final int TRUNK_TAIL_SIZE = TRUNK_TAIL.length();
	private static final Logger log = LoggerFactory.getLogger(ProcessHelper.class);
	private final ProcessResult res;
	private final Instant start = Instant.now();
	private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
	private final ProcessBuilder pb;
	private boolean onTime = true;
	private List<ProcessHandle> tree = List.of();
	private final StringBuilder err = new StringBuilder(64 * 1024);

	private ProcessHelper(String process, List<String> argv, Map<String, String> env, boolean optional) {
		res = new ProcessResult()
			.setProcess(process)
			.setOptional(optional);
		debugCommandStart(process, argv);
		res.setCommand(getCommand(argv)).setOut("");

		// By using the process Builder we have access to modify the
		// environment variables
		// that is handy to set variables to run it inside eclipse
		pb = new ProcessBuilder(argv);
		pb.environment().putAll(env);
	}

	private void logException(Future<LogReader> task, boolean isErr, Exception e) {
		task.cancel(true);
		if (!err.isEmpty()) {
			err.append('\n');
		}
		err.append(getException("Error while reading process [%s]".formatted(isErr ? "err" : "out"), e));
	}

	private static class LogReader {
		private final StringBuilder sb = new StringBuilder(64 * 1024);
		final char[] buf = new char[8 * 1024];
		boolean truncated = false;

		LogReader(InputStream stream) throws IOException {
			InputStreamReader reader = new InputStreamReader(stream, UTF_8.newDecoder()
					.onMalformedInput(CodingErrorAction.REPLACE)
					.onUnmappableCharacter(CodingErrorAction.REPLACE));
			int n;
			while ((n = reader.read(buf, 0, buf.length)) != -1) {
				int remain = MAX_LOG_SIZE - sb.length();
				sb.append(buf, 0, Math.min(n, remain));
				if (n > remain) {
					truncated = true;
					break;
				}
			}
			stream.transferTo(OutputStream.nullOutputStream());
		}
	}

	private void getLog(boolean isErr, Future<LogReader> task) {
		boolean truncated = false;
		StringBuilder sb = isErr ? err : new StringBuilder(0);
		try {
			LogReader reader = task.get(5, TimeUnit.SECONDS);
			if (isErr) {
				err.append(reader.sb);
			} else {
				sb = reader.sb;
			}
			truncated = reader.truncated;
		} catch (InterruptedException e) {
			logException(task, isErr, e);
			Thread.currentThread().interrupt();
		} catch (Exception e) {
			logException(task, isErr, e);
		}
		if (isErr) {
			res.setError(trunc(onTime ? null : "Process timed out after %s of waiting".formatted(getTime(start))
				, err, truncated));
		} else {
			res.setOut(trunc(null, sb, truncated));
		}
	}

	private String getException(String prefix, Exception ex) {
		log.error(prefix, ex);
		return "%s after %s of work; %s".formatted(prefix, getTime(start), ex);
	}

	private ProcessResult process() {
		try {
			Process proc = pb.start();
			Future<LogReader> outTask = pool.submit(() -> new LogReader(proc.getInputStream()));
			Future<LogReader> errTask = pool.submit(() -> new LogReader(proc.getErrorStream()));
			try {
				onTime = proc.waitFor(getExtProcessTtl(), TimeUnit.MINUTES);
				if (onTime) {
					res.setExitCode(proc.exitValue());
				}
			} finally {
				// snapshot before destroying: descendants() finds nothing once proc is dead
				tree = proc.descendants().toList();
				if (proc.isAlive()) {
					tree.forEach(ProcessHandle::destroyForcibly);
					proc.destroyForcibly();
				}
			}
			getLog(false, outTask);
			getLog(true, errTask);
			if (!onTime) {
				res.setExitCode(-1);
			}
		} catch (InterruptedException e) {
			onException(e, start, res);
			Thread.currentThread().interrupt();
		} catch (Exception t) {
			onException(t, start, res);
		} finally {
			tree.stream()
				.filter(ProcessHandle::isAlive)
				.forEach(ProcessHandle::destroyForcibly);
			pool.shutdownNow();
		}
		debugCommandEnd(res.getProcess());
		return res;
	}

	private static String getCommand(List<String> argv) {
		return String.join(" ", argv);
	}

	private static void debugCommandStart(String desc, List<String> argv) {
		if (log.isDebugEnabled()) {
			log.debug("START {} ################# ", desc);
			log.debug(getCommand(argv));
		}
	}

	private static void debugCommandEnd(String desc) {
		if (log.isDebugEnabled()) {
			log.debug("END {} ################# ", desc);
		}
	}

	public static ProcessResult exec(String process, List<String> argv) {
		return exec(process, argv, false);
	}

	public static ProcessResult exec(String process, List<String> argv, boolean optional) {
		return exec(process, argv, Map.of(), optional);
	}

	public static CharSequence trunc(CharSequence msg) {
		return trunc(null, msg == null ? null : new StringBuilder(msg), false);
	}

	private static CharSequence trunc(String prefix, StringBuilder sb, boolean truncated) {
		StringBuilder res;
		if (prefix == null) {
			res = sb == null ? new StringBuilder(0) : sb;
		} else {
			res = new StringBuilder(prefix.length() + 1 + sb.length() + TRUNK_TAIL_SIZE);
			res.append(prefix);
			if (!sb.isEmpty()) {
				res.append('\n').append(sb);
			}
		}
		if (truncated || res.length() > MAX_LOG_SIZE) {
			int len = Math.min(res.length(), MAX_LOG_SIZE - TRUNK_TAIL_SIZE);
			res.setLength(len);
			res.append(TRUNK_TAIL);
		}
		return res;
	}

	private static ProcessResult exec(String process, List<String> argv, Map<String, String> env, boolean optional) {
		return new ProcessHelper(process, argv, env, optional).process();
	}

	private static String getTime(Instant start) {
		return format(Duration.between(start, Instant.now()));
	}

	private static void onException(Exception ex, Instant start, ProcessResult res) {
		log.error("executeScript", ex);
		res.setExitCode(-1)
			.setError("Exception after %s of work; %s".formatted(getTime(start), ex.getMessage()))
			.setException(ex.toString());
	}
}
