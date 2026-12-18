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
package org.apache.openmeetings.ws;

import static java.util.UUID.randomUUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.params.provider.Arguments.arguments;

import java.io.IOException;
import java.io.InputStream;
import java.util.stream.Stream;

import org.apache.cxf.jaxrs.client.WebClient;
import org.apache.cxf.transports.http.configuration.HTTPClientPolicy;
import org.apache.openmeetings.webservice.NetTestWebService;
import org.apache.openmeetings.webservice.NetTestWebService.TestType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

class TestNetTestService extends AbstractWebServiceTest {
	// seconds between calls to pass the rate limit
	private static final long RATE_LIMIT_MS = 3100;
	private static final int PING_PACKET_SIZE = 64;
	private static final int JITTER_PACKET_SIZE = 1024;
	private static final int MAX_DOWNLOAD_SIZE = 5 * 1024 * 1024;
	private static final int MAX_UPLOAD_SIZE = 5 * 512 * 1024;

	static Stream<Arguments> provideTestTypePairs() {
		return Stream.of(
			arguments("null", TestType.UNKNOWN)
			, arguments(" ping ", TestType.PING)
			, arguments("jitter", TestType.JITTER)
			, arguments("download_speed", TestType.DOWNLOAD_SPEED)
			, arguments("upload_speed", TestType.UPLOAD_SPEED)
			, arguments("bogus", TestType.UNKNOWN)
		);
	}

	@ParameterizedTest
	@MethodSource("provideTestTypePairs")
	void getTypeByStringTest(String in, TestType expected) {
		assertEquals(expected, NetTestWebService.getTypeByString(in));
	}

	@Test
	void maxClientsTest() {
		assertTrue(NetTestWebService.getMaxClients() > 0, "Max clients should be configured");
	}

	@Test
	void noSessionDeniedTest() {
		Response resp = netTestGet(null, "ping", "0");
		assertEquals(Response.Status.FORBIDDEN.getStatusCode(), resp.getStatus(), "Call without session should NOT be successful");
	}

	@Test
	void pingJitterTest() throws Exception {
		String sid = getSessionId();

		Response ping = netTestGet(sid, "ping", "0");
		assertEquals(Response.Status.OK.getStatusCode(), ping.getStatus(), "Ping should be successful");
		assertEquals(PING_PACKET_SIZE, readLength(ping), "Ping packet size should match");

		Response jitter = netTestGet(sid, "jitter", "0");
		assertEquals(Response.Status.OK.getStatusCode(), jitter.getStatus(), "Jitter should be successful");
		assertEquals(JITTER_PACKET_SIZE, readLength(jitter), "Jitter packet size should match");
	}

	@Test
	void downloadTest() throws Exception {
		String sid = getSessionId();

		Response resp = netTestGet(sid, "bogus", "64");
		assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), resp.getStatus(), "Unknown type should NOT be accepted");

		resp = netTestGet(sid, "bogus", "64");
		assertEquals(Response.Status.TOO_MANY_REQUESTS.getStatusCode(), resp.getStatus(), "Too frequent call should be limited");

		Thread.sleep(RATE_LIMIT_MS);

		resp = netTestGet(sid, "download_speed", String.valueOf(MAX_DOWNLOAD_SIZE + 1));
		assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), resp.getStatus(), "Too big size should NOT be accepted");

		Thread.sleep(RATE_LIMIT_MS);

		resp = netTestGet(sid, "download_speed", "4096");
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Download should be successful");
		assertEquals(4096, readLength(resp), "Downloaded size should match");
	}

	@Test
	void uploadTest() throws Exception {
		String sid = getSessionId();

		Response resp = netTestPost(sid, "1024", new byte[1024]);
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Upload should be successful");
		assertEquals(1024, resp.readEntity(Integer.class), "Uploaded size should match");

		Thread.sleep(RATE_LIMIT_MS);

		resp = netTestPost(sid, String.valueOf(MAX_UPLOAD_SIZE + 1), new byte[MAX_UPLOAD_SIZE + 1]);
		assertEquals(Response.Status.OK.getStatusCode(), resp.getStatus(), "Upload should be successful");
		assertEquals(-1, resp.readEntity(Integer.class), "Too big upload should be rejected");
	}

	private static String getNetTestUrl() {
		return getServiceUrl("networktest");
	}

	// NetTest calls are rate limited per servlet session, so a JSESSIONID is required
	private static String getSessionId() {
		String sessionId = randomUUID().toString();
		tomcatExt.getContext()
				.getManager().createSession(sessionId);
		return sessionId;
	}

	// WebClient.query() accumulates parameters, so a fresh client is needed per call
	private static Response netTestGet(String sessionId, String type, String size) {
		return getNetTestClient(sessionId)
				.query("type", type).query("size", size)
				.get();
	}

	private static Response netTestPost(String sessionId, String size, byte[] body) {
		return getNetTestClient(sessionId)
				.path("/")
				.query("size", size)
				.type(MediaType.APPLICATION_OCTET_STREAM)
				.post(body);
	}

	private static WebClient getNetTestClient(String sessionId) {
		WebClient c = WebClient.create(getNetTestUrl())
				.accept(MediaType.WILDCARD);
		if (sessionId != null) {
			c.header("Cookie", "JSESSIONID=" + sessionId);
		}
		HTTPClientPolicy p = WebClient.getConfig(c).getHttpConduit().getClient();
		p.setConnectionTimeout(TIMEOUT);
		p.setReceiveTimeout(TIMEOUT);
		return c;
	}

	private static int readLength(Response resp) throws IOException {
		try (InputStream is = resp.readEntity(InputStream.class)) {
			int count = 0;
			while (is.read() > -1) {
				count++;
			}
			return count;
		}
	}
}
