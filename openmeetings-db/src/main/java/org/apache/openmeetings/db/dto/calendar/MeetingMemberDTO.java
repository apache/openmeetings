/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License") +  you may not use this file except in compliance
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
package org.apache.openmeetings.db.dto.calendar;

import static org.apache.openmeetings.db.util.DtoHelper.optLong;

import java.io.Serializable;
import java.util.Optional;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;

import org.apache.openmeetings.db.entity.calendar.MeetingMember;
import org.apache.openmeetings.db.entity.user.Address;
import org.apache.openmeetings.db.entity.user.User;

import com.github.openjson.JSONObject;

@XmlRootElement
@XmlAccessorType(XmlAccessType.FIELD)
public class MeetingMemberDTO implements Serializable {
	private static final long serialVersionUID = 1L;
	private Long id;
	private Long userId;
	private String displayName;
	private String firstName;
	private String lastName;
	private String email;

	public MeetingMemberDTO() {
		//def constructor
	}

	public MeetingMemberDTO(MeetingMember mm) {
		this.id = mm.getId();
		this.userId = mm.getUser().getId();
		this.displayName = mm.getUser().getDisplayName();
		if (User.Type.CONTACT == mm.getUser().getType()) {
			this.firstName = mm.getUser().getFirstname();
			this.lastName = mm.getUser().getLastname();
			this.email = Optional.ofNullable(mm.getUser().getAddress())
				.map(Address::getEmail)
				.orElse(null);
		}
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Long getUserId() {
		return userId;
	}

	public void setUserId(Long userId) {
		this.userId = userId;
	}

	public String getDisplayName() {
		return displayName;
	}

	public void setDisplayName(String displayName) {
		this.displayName = displayName;
	}

	public String getFirstName() {
		return firstName;
	}

	public void setFirstName(String firstName) {
		this.firstName = firstName;
	}

	public String getLastName() {
		return lastName;
	}

	public void setLastName(String lastName) {
		this.lastName = lastName;
	}

	public String getEmail() {
		return email;
	}

	public void setEmail(String email) {
		this.email = email;
	}

	public static MeetingMemberDTO get(JSONObject o) {
		MeetingMemberDTO m = new MeetingMemberDTO();
		m.id = optLong(o, "id");
		m.userId = optLong(o, "userId");;
		m.displayName = o.optString("displayName");
		m.firstName = o.optString("firstName");
		m.lastName = o.optString("lastName");
		m.email = o.optString("email");
		return m;
	}

	public JSONObject toJson() {
		return new JSONObject(this);
	}

	@Override
	public String toString() {
		return toJson().toString();
	}
}
