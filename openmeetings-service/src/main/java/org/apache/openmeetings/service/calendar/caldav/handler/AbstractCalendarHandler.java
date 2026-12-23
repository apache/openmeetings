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
package org.apache.openmeetings.service.calendar.caldav.handler;

import static jakarta.servlet.http.HttpServletResponse.SC_OK;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpRequestBase;
import org.apache.http.client.protocol.HttpClientContext;
import org.apache.jackrabbit.webdav.DavException;
import org.apache.jackrabbit.webdav.MultiStatusResponse;
import org.apache.jackrabbit.webdav.client.methods.BaseDavRequest;
import org.apache.openmeetings.db.dao.calendar.AppointmentDao;
import org.apache.openmeetings.db.entity.calendar.Appointment;
import org.apache.openmeetings.db.entity.calendar.OmCalendar;
import org.apache.openmeetings.service.calendar.caldav.IcalUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.fortuna.ical4j.model.Calendar;

import com.github.caldav4j.methods.HttpGetMethod;
import com.github.caldav4j.model.response.CalendarDataProperty;

/**
 * Abstract Class which contains all the common code for all Handlers.
 */
public abstract class AbstractCalendarHandler implements CalendarHandler {
	private static final Logger log = LoggerFactory.getLogger(AbstractCalendarHandler.class);

	protected HttpClient client;
	protected HttpClientContext context;
	protected OmCalendar calendar;
	protected String path;
	protected IcalUtils utils;

	protected AppointmentDao appointmentDao;

	protected AbstractCalendarHandler(String path, OmCalendar calendar, HttpClient client,
			HttpClientContext context, AppointmentDao appointmentDao, IcalUtils utils)
	{
		this.path = path;
		this.calendar = calendar;
		this.client = client;
		this.context = context;
		this.appointmentDao = appointmentDao;
		this.utils = utils;
	}

	/**
	 * Converts a list of appointments to a {@link Map} with the Href as the key
	 * @param appointments Appointments to map
	 * @return Map of Hrefs to Appointments
	 */
	static Map<String, Appointment> listToMap(List<Appointment> appointments) {
		return appointments.stream()
				.collect(Collectors.toMap(Appointment::getHref, Function.identity()));
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public OmCalendar syncItems() {
		BaseDavRequest method = null;
		try {
			method = internalSyncItems();
		} catch (IOException | DavException e) {
			log.error("Error during the execution of calendar-multiget Report.", e);
		} catch (Exception e) {
			log.error("Severe Error during the execution of calendar-multiget Report.", e);
		} finally {
			releaseConnection(method);
		}
		return calendar;
	}

	/**
	 * Resets the Method for reusablility.
	 * @param method Method to reset.
	 */
	void releaseConnection(HttpRequestBase method) {
		if (method != null) {
			method.reset();
		}
	}

	/**
	 * Abstract method for syncing, this is implemented by subclasses to
	 * perform the actual syncing.
	 * @return Method which performed the execution.
	 * @throws IOException on error
	 * @throws DavException on error
	 */
	abstract BaseDavRequest internalSyncItems() throws IOException, DavException;

	/**
	 * The status of a REPORT response entry. Per RFC 6578 a deleted resource arrives
	 * as an href+status response; a propstat response means the resource exists,
	 * regardless of the individual property statuses.
	 * @param response the REPORT response entry
	 * @return the response status code
	 */
	static int responseStatus(MultiStatusResponse response) {
		return response.isPropStat() ? SC_OK : response.getStatus()[0].getStatusCode();
	}

	void createAppointment(MultiStatusResponse response, Long ownerId) {
		if (responseStatus(response) == SC_OK) {
			String etag = CalendarDataProperty.getEtagfromResponse(response);
			Calendar ical = calendarData(response);
			if (ical == null) {
				return;
			}
			Appointment app = utils.parseCalendartoAppointment(ical, response.getHref(), etag, calendar);

			appointmentDao.update(app, ownerId);
		}
	}

	/**
	 * The calendar data of a REPORT response. Some servers (e.g. DAViCal) do not
	 * return calendar-data in REPORT responses, so fetch it with a GET in that case.
	 * @param response the REPORT response entry
	 * @return The parsed Calendar, or null if the data is unavailable
	 */
	Calendar calendarData(MultiStatusResponse response) {
		Calendar ical = CalendarDataProperty.getCalendarfromResponse(response);
		if (ical == null) {
			ical = fetchCalendarData(response.getHref());
		}
		if (ical == null) {
			log.warn("No calendar data received for href {}", response.getHref());
		}
		return ical;
	}

	/**
	 * Fetches the iCalendar data of the resource with the given href.
	 * @param href Href of the resource
	 * @return The parsed Calendar, or null if it could not be fetched
	 */
	Calendar fetchCalendarData(String href) {
		//The href from the REPORT response is relative to the calendar's URL
		URI uri = URI.create(calendar.getHref()).resolve(href);
		HttpGetMethod method = new HttpGetMethod(uri, CalendarDataProperty.getCalendarBuilderThreadLocal().get());
		try {
			HttpResponse response = client.execute(method, context);
			if (response.getStatusLine().getStatusCode() == SC_OK) {
				return method.getResponseBodyAsCalendar(response);
			}
			log.error("Error fetching calendar data for href {}: {}", href, response.getStatusLine());
		} catch (Exception e) {
			log.error("Error fetching calendar data for href {}", href, e);
		} finally {
			method.releaseConnection();
		}
		return null;
	}
}
