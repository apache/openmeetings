<!--
Licensed under the Apache License, Version 2.0 (the "License") http://www.apache.org/licenses/LICENSE-2.0
-->
# Security

*Vendor: The Apache Software Foundation — Apache OpenMeetings Team (<dev@openmeetings.apache.org>)*

## Security Model

- All WYSIWYG fields in OM are being sanitized at [`WysiwygEditor.java`](https://github.com/wicketstuff/core/blob/master/wicketstuff-jquery-ui-parent/wicketstuff-jquery-ui-plugins/src/main/java/org/wicketstuff/jquery/ui/plugins/wysiwyg/WysiwygEditor.java#L122)
- Users with roles `ADMIN`, `ADMIN_CONFIG`, `ADMIN_CONNECTIONS`, `ADMIN_BACKUP`, `SOAP` are considered trusted

<div class="om-callout border-info">
<b>IMPORTANT:</b> We do our best to provide logging config with enough details so you can audit your OpenMeetings instance. But depending on your current config logs might contain sensitive info.<br/>
Please contact <code>security(at)openmeetings(dot)apache(dot)org</code> if you find a place where we still log sensitive information, so we can improve the defaults.<br/>
Please contact <code>user(at)openmeetings(dot)apache(dot)org</code> if you have any questions regarding logging config
</div>

## Vulnerabilities Handling

Please note that binary patches are not produced for individual vulnerabilities. To obtain the binary fix for a particular vulnerability you should upgrade to an Apache OpenMeetings version where that vulnerability has been fixed.

For more information about reporting vulnerabilities, see the [Apache Security Team](https://www.apache.org/security/) page.

[Vulnerability handling guide](https://www.apache.org/security/committers.html#vulnerability-handling)

REFERENCES -> permalink to the announce email in archives

Two products chould be specified
 - Apache OpenMeetings
 - Apache OpenMeetings Docker (minimum version is `5.1.0`)

## Reporting New Security Problems

Please report any security errors to security@openmeetings.apache.org

Please <b>NOTE:</b> only security issues should be reported to this list.

# Security Vulnerabilities

Addressed security vulnerabily details

## CVE-2026-79096: Apache OpenMeetings, Apache OpenMeetings Docker: Missing Event description sanitizing during CalDAV import

**Severity:** low

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 3.3.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Improper neutralization of alternate XSS syntax vulnerability in Apache OpenMeetings.\
\
The attacker can create an appointment with XSS in description and it will be imported to OM as-is via CalDAV import. XSS may bypass the same-origin policy and can steal sensitive browser data like cookies or session tokens, redirect users, or let attackers rewrite page content. Severity is low due this functionality seems to be (almost) unused (no feedback/issues since it was introduced).\
[CVE-2026-79096](https://www.cve.org/CVERecord?id=CVE-2026-79096)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `Arpit Jain (GitHub handle: arpitjain099)`

## CVE-2026-80232: Apache OpenMeetings, Apache OpenMeetings Docker: Room private files are accessible to any authenticated user

**Severity:** critical

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 3.3.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Authorization bypass through User-Controlled key vulnerability in Apache OpenMeetings.\
\
A regular authenticated user can list private-room root file metadata for a room they are not authorized to enter by requesting the room file listing endpoint with parentId=-2. File contents can be retrieved by calling room file web service with manually changed uid field.\
[CVE-2026-80232](https://www.cve.org/CVERecord?id=CVE-2026-80232)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `Dilrevx NSSL, SJTU`, `n0mi1k` and `Muted Cybersecurity`

## CVE-2026-80257: Apache OpenMeetings, Apache OpenMeetings Docker: User impersonation via "Generate URL" functionality

**Severity:** critical

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 2.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Authentication bypass by capture-replay vulnerability in Apache OpenMeetings.\
\
Attacker can use "Generate URL" UI dialog to capture valid request and resend it with modified parameters to get invitation URL and be authorized as any other OM user.\
[CVE-2026-80257](https://www.cve.org/CVERecord?id=CVE-2026-80257)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `Dilrevx NSSL, SJTU`

## CVE-2026-80334: Apache OpenMeetings, Apache OpenMeetings Docker: Authenticated user can export/delete any other user's entire private-chat history

**Severity:** moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Incomplete filtering of special elements vulnerability in Apache OpenMeetings.\
\
Any authenticated user can export and delete any other user's entire private-chat history.\
[CVE-2026-80334](https://www.cve.org/CVERecord?id=CVE-2026-80334)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `meifukun` and `n0mi1k`

## CVE-2026-81037: Apache OpenMeetings, Apache OpenMeetings Docker: User with extended rights in one room can perform admin actions in other rooms

**Severity:** important

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Incorrect Authorization vulnerability in Apache OpenMeetings.\
\
Any user is moderator in their private room. As moderator they can grant/deny rights (and kick/mute) participants in any other room.\
[CVE-2026-81037](https://www.cve.org/CVERecord?id=CVE-2026-81037)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `meifukun` and `n0mi1k`

## CVE-2026-86459: Apache OpenMeetings, Apache OpenMeetings Docker: SIP Dialer AMI Command Injection

**Severity:** moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Improper neutralization of CRLF sequences ('CRLF injection') vulnerability in Apache OpenMeetings.\
\
If server has active Asterisk integration. An attacker can inject custom command via extension number with CRLF delimited payload.\
[CVE-2026-86459](https://www.cve.org/CVERecord?id=CVE-2026-86459)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `MopMonk AI`

## CVE-2026-86549: Apache OpenMeetings, Apache OpenMeetings Docker: OAuth2 Login Flow Does Not Validate the state Parameter

**Severity:** important

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Cross-Site request forgery (CSRF) vulnerability in Apache OpenMeetings.\
\
When OAuth2 login is enabled, `state` value for the authorization request is not used. An attacker can force a victim browser to complete login into an attacker-controlled OAuth-linked account. This is login CSRF and can support phishing, data confusion, or actions performed under the wrong account context.\
[CVE-2026-86549](https://www.cve.org/CVERecord?id=CVE-2026-86549)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `meifukun`

## CVE-2026-87728: Apache OpenMeetings, Apache OpenMeetings Docker: Appointment ownership can be taken by any authenticated user

**Severity:** important

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Authorization bypass through User-Controlled key vulnerability in Apache OpenMeetings.\
\
Any OM user can take ownership of any calendar appointment via crafted webservice call.\
[CVE-2026-87728](https://www.cve.org/CVERecord?id=CVE-2026-87728)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `n0mi1k`, `Dilrevx NSSL, SJTU` and `Ivan Iushkevich`

## CVE-2026-88468: Apache OpenMeetings, Apache OpenMeetings Docker: Any authenticated user can read private appointment details

**Severity:** important

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Authorization bypass through User-Controlled key vulnerability in Apache OpenMeetings.\
\
Any authenticated user can read private appointment details for arbitrary appointments by id, bypassing the calendar visibility model.\
[CVE-2026-88468](https://www.cve.org/CVERecord?id=CVE-2026-88468)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `meifukun`

## CVE-2026-89194: Apache OpenMeetings, Apache OpenMeetings Docker: WebSession for password protected invitation is created without password check

**Severity:** moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Improper Authentication vulnerability in Apache OpenMeetings.\
\
An attacker can get authenticated WebSession by following password-protected invitation link without entering password. As a result room files and/or recordings can be accessed by "guessing" their ID.\
[CVE-2026-89194](https://www.cve.org/CVERecord?id=CVE-2026-89194)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `n0mi1k`

## CVE-2026-92089: Apache OpenMeetings, Apache OpenMeetings Docker: Room file upload places files into arbitrary storage

**Severity:** moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 5.0.1 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** External control of Assumed-Immutable web parameter vulnerability in Apache OpenMeetings.\
\
Authenticated attacker with PRESENTER right in any room can upload file to the private room files of any user, room private files of any room, or group specific files of any group.\
[CVE-2026-92089](https://www.cve.org/CVERecord?id=CVE-2026-92089)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `n0mi1k`

## CVE-2026-92840: Apache OpenMeetings, Apache OpenMeetings Docker: Whiteboard File References Allow Cross-User File Reads

**Severity:** important

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Authorization bypass through User-Controlled key vulnerability in Apache OpenMeetings.\
\
A room participant with WHITEBOARD or PRESENTER rights can plant a whiteboard object that references another user's file id. The download endpoint fetches the file by unscoped id and only checks that the attacker's own whiteboard contains a matching reference, allowing the attacker to download private files.\
[CVE-2026-92840](https://www.cve.org/CVERecord?id=CVE-2026-92840)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `meifukun`, `n0mi1k` and `Zept`

## CVE-2026-107933: Apache OpenMeetings, Apache OpenMeetings Docker: Group admin can manage other groups

**Severity:** moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Incorrect Authorization vulnerability in Apache OpenMeetings.\
\
User with GROUP_ADMIN rights can edit any user in managed group including: remove ADMIN rights, remove user from any group (included unmanaged), change personal data.\
[CVE-2026-107933](https://www.cve.org/CVERecord?id=CVE-2026-107933)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `Dilrevx NSSL, SJTU`

## CVE-2026-112162: Apache OpenMeetings, Apache OpenMeetings Docker: LDAP authentication bypass via empty password

**Severity:** important

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Authentication bypass using an alternate path or channel vulnerability in Apache OpenMeetings.\
\
Precondition: this works only against a directory that accepts an unauthenticated bind (RFC 4513 5.1.2 - simple bind, non-empty DN, zero-length password). An unauthenticated remote attacker can log in as any existing LDAP-backed user by submitting that user's login with an EMPTY password.\
[CVE-2026-112162](https://www.cve.org/CVERecord?id=CVE-2026-112162)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `Dilrevx NSSL, SJTU`

## CVE-2026-115625: Apache OpenMeetings, Apache OpenMeetings Docker: Profile Image pictureUri Path Traversal Allows Arbitrary File Read

**Severity:** moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Relative path traversal vulnerability in Apache OpenMeetings.\
\
Prerequisite: Attacker got SOAP level access and set pictureUri of any user to be relative path to desired resource. A logged-in user can read arbitrary files readable by the JVM once a traversal `pictureUri` is present, including configuration files, database files, keystores, and other secrets.\
[CVE-2026-115625](https://www.cve.org/CVERecord?id=CVE-2026-115625)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `meifukun`

## CVE-2026-115626: Apache OpenMeetings, Apache OpenMeetings Docker: Stored XSS via unvalidated profilePictureUri

**Severity:** moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Improper neutralization of input during web page generation ('cross-site scripting') vulnerability in Apache OpenMeetings.\
\
Prerequisite: Attacker got SOAP level access and set pictureUri of any user to have javascript in it. As a result injected javascript will be executed in browser of any logged-in OM user.\
[CVE-2026-115626](https://www.cve.org/CVERecord?id=CVE-2026-115626)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `NGUYỄN DUY THẢO (https://github.com/duythao2004)`

## CVE-2026-134747: Apache OpenMeetings, Apache OpenMeetings Docker: Any room can be modified by any authenticated user

**Severity:** critical

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 4.0.0 before 9.2.0. Apache OpenMeetings Docker: from 5.1.0 before 9.2.0.

**Description:** Authorization bypass through User-Controlled key vulnerability in Apache OpenMeetings, Apache OpenMeetings Docker.\
\
Any OM user can modify any Room in a system via crafted webservice call.\
[CVE-2026-134747](https://www.cve.org/CVERecord?id=CVE-2026-134747)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `Zept`

## CVE-2026-135119: Apache OpenMeetings, Apache OpenMeetings Docker: Unauthorized access to private audio/video streams

**Severity:** moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 6.0.0 before 9.2.0. Apache OpenMeetings Docker: from 6.0.0 before 9.2.0.

**Description:** Improper Restriction of Communication Channel to Intended Endpoints vulnerability in Apache OpenMeetings, Apache OpenMeetings Docker.\
\
Knowledge of a valid stream UID is sufficient to access the media stream. Because UIDs are unguessable, this affects anyone with prior room access - a current participant, a user who left the room, or one who was kicked.\
[CVE-2026-135119](https://www.cve.org/CVERecord?id=CVE-2026-135119)

The issue was fixed in 9.2.0\
All users are recommended to upgrade to Apache OpenMeetings 9.2.0

**Credit:** This issue was identified by `Zept`

## CVE-2026-49488: Apache OpenMeetings: Arbitrary File Read

**Severity:** critical

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 5.0.0 before 9.1.0.

**Description:** Improper Limitation of a Pathname to a Restricted Directory ('Path Traversal') vulnerability in Apache OpenMeetings.\
\
An attacker with moderator rights in any room can read arbitrary files accessible to the OS account running the OM server, including credentials and secrets, via a crafted download request.\
[CVE-2026-49488](https://www.cve.org/CVERecord?id=CVE-2026-49488)

The issue was fixed in 9.1.0\
All users are recommended to upgrade to Apache OpenMeetings 9.1.0

**Credit:** This issue was identified by `follycat` and `Y0n3er`

## CVE-2026-33005: Apache OpenMeetings: Insufficient checks in FileWebService

**Severity:** moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings: from 3.10 before 9.0.0.

**Description:** Improper Handling of Insufficient Privileges vulnerability in Apache OpenMeetings.\
\
Any registered user can query web service with their credentials and get files/sub-folders of any folder by ID (metadata only NOT contents). Metadata includes id, type, name and some other field. Full list of fields get be checked at FileItemDTO object.\
[CVE-2026-33005](https://www.cve.org/CVERecord?id=CVE-2026-33005)

The issue was fixed in 9.0.0\
All users are recommended to upgrade to Apache OpenMeetings 9.0.0

**Credit:** This issue was identified by `4ra2n (A code security AI agent)`

## CVE-2026-33266: Apache OpenMeetings: Hardcoded Remember-Me Cookie Encryption Key and Salt

**Severity:** important

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings 6.1.0 before 9.0.0

**Description:** Use of Hard-coded Cryptographic Key vulnerability in Apache OpenMeetings.\
\
The remember-me cookie encryption key is set to default value in `openmeetings.properties` and not being auto-rotated. In case OM admin hasn't changed the default encryption key, an attacker who has stolen a cookie from a logged-in user can get full user credentials.\
[CVE-2026-33266](https://www.cve.org/CVERecord?id=CVE-2026-33266)

The issue was fixed in 9.0.0\
All users are recommended to upgrade to Apache OpenMeetings 9.0.0

**Credit:** This issue was identified by `4ra2n (A code security AI agent)`

## CVE-2026-34020: Apache OpenMeetings: Login Credentials Passed via GET Query Parameters

**Severity:** moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings 3.1.3 before 9.0.0

**Description:** Use of GET Request Method With Sensitive Query Strings vulnerability in Apache OpenMeetings.\
\
The REST login endpoint uses HTTP GET method with username and password passed as query parameters. Please check references regarding possible impact\
[CVE-2026-34020](https://www.cve.org/CVERecord?id=CVE-2026-34020)

The issue was fixed in 9.0.0\
All users are recommended to upgrade to Apache OpenMeetings 9.0.0

**Credit:** This issue was identified by `4ra2n (A code security AI agent)`

## CVE-2024-54676: Apache OpenMeetings: Deserialisation of untrusted data in cluster mode

**Severity:** important

**Vendor:** The Apache Software Foundation

**Versions Affected:** Apache OpenMeetings from 2.1.0 before 8.0.0

**Description:** Default clustering instructions at [Clustering instructions](https://openmeetings.apache.org/Clustering.html) doesn't specify white/black lists for OpenJPA this leads to possible deserialisation of untrusted data.\
\
Users are recommended to upgrade to version 8.0.0 and update their startup scripts to include the relevant `'openjpa.serialization.class.blacklist'` and `'openjpa.serialization.class.whitelist'` configurations as shown in the documentation.\
[CVE-2024-54676](https://www.cve.org/CVERecord?id=CVE-2024-54676)

The issue was fixed in 8.0.0\
All users are recommended to upgrade to Apache OpenMeetings 8.0.0

**Credit:** This issue was identified by `m0d9 from Tencent Yunding Lab`

## CVE-2023-28936: Apache OpenMeetings: insufficient check of invitation hash

**Severity:** Critical

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 2.0.0 before 7.1.0

**Description:** Attacker can access arbitrary recording/room\
[CVE-2023-28936](https://www.cve.org/CVERecord?id=CVE-2023-28936)

The issue was fixed in 7.1.0\
All users are recommended to upgrade to Apache OpenMeetings 7.1.0

**Credit:** This issue was identified by `Stefan Schiller`

## CVE-2023-29032: Apache OpenMeetings: allows bypass authentication

**Severity:** Important

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 3.1.3 before 7.1.0

**Description:** An attacker that has gained access to certain private information can use this to act as other user.\
[CVE-2023-29032](https://www.cve.org/CVERecord?id=CVE-2023-29032)

The issue was fixed in 7.1.0\
All users are recommended to upgrade to Apache OpenMeetings 7.1.0

**Credit:** This issue was identified by `Stefan Schiller`

## CVE-2023-29246: Apache OpenMeetings: allows null-byte Injection

**Severity:** Important

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 2.0.0 before 7.0.0

**Description:** An attacker who has gained access to an admin account can perform RCE via null-byte injection\
[CVE-2023-29246](https://www.cve.org/CVERecord?id=CVE-2023-29246)

The issue was fixed in 7.1.0\
All users are recommended to upgrade to Apache OpenMeetings 7.1.0

**Credit:** This issue was identified by `Stefan Schiller`

## CVE-2023-28326: Apache OpenMeetings: allows user impersonation

**Severity:** Critical

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 2.0.0 before 7.0.0

**Description:** Attacker can elevate their privileges in any room\
[CVE-2023-28326](https://www.cve.org/CVERecord?id=CVE-2023-28326)

The issue was fixed in 7.0.0\
All users are recommended to upgrade to Apache OpenMeetings 7.0.0

**Credit:** This issue was identified by `Dennis Zimmt`

## CVE-2021-27576 - Apache OpenMeetings: bandwidth can be overloaded with public web service

**Severity:** Low

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 4.0.0 before 6.0.0

**Description:** NetTest web service can be used to overload the bandwidth of the server\
[CVE-2021-27576](https://www.cve.org/CVERecord?id=CVE-2021-27576)

The issue was fixed in 6.0.0\
All users are recommended to upgrade to Apache OpenMeetings 6.0.0

**Credit:** This issue was identified by `Trung Le`, `Chi Tran` and `Linh Cua`

## CVE-2020-13951 - Apache Openmeetings: DoS via public web service

**Severity:** High

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 4.0.0 before 5.0.1

**Description:** NetTest web service can be used to perform Denial of Service attack\
[CVE-2020-13951](https://www.cve.org/CVERecord?id=CVE-2020-13951)

The issue was fixed in 5.0.1\
All users are recommended to upgrade to Apache OpenMeetings 5.0.1

**Credit:** This issue was identified by `Trung Le`, `Chi Tran` and `Linh Cua`

## CVE-2018-1325 - Wicket jQuery UI: XSS while displaying value in WYSIWYG editor

**Severity:** High

**Vendor:** wicket-jquery-ui

**Versions Affected:** <= 6.29.0, <= 7.10.1, <= 8.0.0-M9.1

**Description:** JS code created in WYSIWYG editor will be executed on display\
[CVE-2018-1325](https://www.cve.org/CVERecord?id=CVE-2018-1325)

The issue was fixed in 6.29.1, 7.10.2, 8.0.0-M9.2\
All users are recommended to upgrade to Apache OpenMeetings 4.0.3

**Credit:** This issue was identified by `Kamil Sevi`

## CVE-2017-15719 - Wicket jQuery UI: XSS in WYSIWYG editor

**Severity:** High

**Vendor:** wicket-jquery-ui

**Versions Affected:** <= 6.28.0, <= 7.9.1, <= 8.0.0-M8

**Description:** Attacker can submit arbitrary JS code to WYSIWYG editor\
[CVE-2017-15719](https://www.cve.org/CVERecord?id=CVE-2017-15719)

The issue was fixed in 6.28.1, 7.9.2, 8.0.0-M8.1\
All users are recommended to upgrade to Apache OpenMeetings 4.0.2

**Credit:** This issue was identified by `Sahil Dhar of Security Innovation Inc`

## CVE-2018-1286 - Apache OpenMeetings - Insufficient Access Controls

**Severity:** Medium

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 3.0.0 before 4.0.2

**Description:** CRUD operations on privileged users are not password protected allowing an authenticated attacker to deny service for privileged users.\
[CVE-2018-1286](https://www.cve.org/CVERecord?id=CVE-2018-1286)

The issue was fixed in 4.0.2\
All users are recommended to upgrade to Apache OpenMeetings 4.0.2

**Credit:** This issue was identified by `Sahil Dhar of Security Innovation Inc`

## CVE-2017-7663 - Apache OpenMeetings - XSS in chat

**Severity:** High

**Vendor:** The Apache Software Foundation

**Versions Affected:** 3.2.0

**Description:** Both global and Room chat are vulnerable to XSS attack\
[CVE-2017-7663](https://www.cve.org/CVERecord?id=CVE-2017-7663)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-7664 - Apache OpenMeetings - Missing XML Validation

**Severity:** High

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 3.1.0 before 3.3.0

**Description:** Uploaded XML documents were not correctly validated\
[CVE-2017-7664](https://www.cve.org/CVERecord?id=CVE-2017-7664)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-7666 - Apache OpenMeetings Missing Secure Headers

**Severity:** High

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.0.0 before 3.3.0

**Description:** Apache Openmeetings is vulnerable to Cross-Site Request Forgery (CSRF) attacks, XSS attacks, click-jacking, and MIME based attacks\
[CVE-2017-7666](https://www.cve.org/CVERecord?id=CVE-2017-7666)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-7673 - Apache OpenMeetings  Insufficient check in dialogs with passwords

**Severity:** High

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.0.0 before 3.3.0

**Description:** Apache OpenMeetings uses not very strong cryptographic storage, captcha is not used in registration and forget password dialogs and auth forms missing brute force protection\
[CVE-2017-7673](https://www.cve.org/CVERecord?id=CVE-2017-7673)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-7680 - Apache OpenMeetings - Insecure crossdomain.xml policy

**Severity:** Low

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.0.0 before 3.3.0

**Description:** Apache OpenMeetings has an overly permissive crossdomain.xml file. This allows for flash content to be loaded from untrusted domains.\
[CVE-2017-7680](https://www.cve.org/CVERecord?id=CVE-2017-7680)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-7681 - Apache OpenMeetings - SQL injection in web services

**Severity:** High

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.0.0 before 3.3.0

**Description:** Apache OpenMeetings is vulnerable to SQL injection This allows authenticated users to modify the structure of the existing query and leak the structure of other queries being made by the application in the back-end\
[CVE-2017-7681](https://www.cve.org/CVERecord?id=CVE-2017-7681)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-7682 - Apache OpenMeetings - Business Logic Bypass

**Severity:** Medium

**Vendor:** The Apache Software Foundation

**Versions Affected:** 3.2.0

**Description:** Apache OpenMeetings is vulnerable to parameter manipulation attacks, as a result attacker has access to restricted areas.\
[CVE-2017-7682](https://www.cve.org/CVERecord?id=CVE-2017-7682)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-7683 - Apache OpenMeetings - Information Disclosure

**Severity:** Lowest

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.0.0 before 3.3.0

**Description:** Apache OpenMeetings displays Tomcat version and detailed error stack trace which is not secure.\
[CVE-2017-7683](https://www.cve.org/CVERecord?id=CVE-2017-7683)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-7684 - Apache OpenMeetings - Insecure File Upload

**Severity:** Low

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.0.0 before 3.3.0

**Description:** Apache OpenMeetings doesn't check contents of files being uploaded. An attacker can cause a denial of service by uploading multiple large files to the server\
[CVE-2017-7684](https://www.cve.org/CVERecord?id=CVE-2017-7684)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-7685 - Apache OpenMeetings - Insecure HTTP Methods

**Severity:** Lowest

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.0.0 before 3.3.0

**Description:** Apache OpenMeetingsrespond to the following insecure HTTP Methods: PUT, DELETE, HEAD, and PATCH.\
[CVE-2017-7685](https://www.cve.org/CVERecord?id=CVE-2017-7685)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-7688 - Apache OpenMeetings - Insecure Password Update

**Severity:** Low

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.0.0 before 3.3.0

**Description:** Apache OpenMeetings updates user password in insecure manner.\
[CVE-2017-7688](https://www.cve.org/CVERecord?id=CVE-2017-7688)

The issue was fixed in 3.3.0\
All users are recommended to upgrade to Apache OpenMeetings 3.3.0

**Credit:** This issue was identified by `Security Innovation`

## CVE-2017-5878 - RED5/AMF Unmarshalling RCE

**Severity:** Critical

**Vendor:** Red5

**Versions Affected:** before 3.1.4

**Description:** The AMF unmarshallers in Red5 Media Server before 1.0.8 do not restrict the classes for which it performs deserialization, which allows remote attackers to execute arbitrary code via crafted serialized Java data.\
[CVE-2017-5878](https://www.cve.org/CVERecord?id=CVE-2017-5878)

The issue was fixed in 3.1.4\
All users are recommended to upgrade to Apache OpenMeetings 3.1.4

**Credit:** This issue was identified by `Moritz Bechler`

## CVE-2016-8736 - Apache Openmeetings RMI Registry Java Deserialization RCE

**Severity:** Moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 3.1.0 before 3.1.2

**Description:** Apache Openmeetings is vulnerable to Remote Code Execution via RMI deserialization attack\
[CVE-2016-8736](https://www.cve.org/CVERecord?id=CVE-2016-8736)

The issue was fixed in 3.1.2\
All users are recommended to upgrade to Apache OpenMeetings 3.1.3

**Credit:** This issue was identified by `Jacob Baines, Tenable Network Security`

## CVE-2016-3089 - Apache OpenMeetings XSS in SWF panel

**Severity:** Moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 3.1.0 before 3.1.2

**Description:** The value of the URL's "swf" query parameter is interpolated into the JavaScript tag without being escaped, leading to the reflected XSS.\
[CVE-2016-3089](https://www.cve.org/CVERecord?id=CVE-2016-3089)

All users are recommended to upgrade to Apache OpenMeetings 3.1.2

**Credit:** This issue was identified by `Matthew Daley`

## CVE-2016-0783 - Predictable password reset token

**Severity:** Critical

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.9.x before 3.1.1

**Description:** The hash generated by the external password reset function is generated by concatenating the user name and the current system time, and then hashing it using MD5. This is highly predictable and can be cracked in seconds by an attacker with knowledge of the user name of an OpenMeetings user.\
[CVE-2016-0783](https://www.cve.org/CVERecord?id=CVE-2016-0783)

All users are recommended to upgrade to Apache OpenMeetings 3.1.1

**Credit:** This issue was identified by `Andreas Lindh`

## CVE-2016-0784 - ZIP file path traversal

**Severity:** Moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.9.x before 3.1.1

**Description:** The Import/Export System Backups functionality in the OpenMeetings Administration menu (http://domain:5080/openmeetings/#admin/backup) is vulnerable to path traversal via specially crafted file names within ZIP archives. By uploading an archive containing a file named ../../../public/hello.txt will write the file "hello.txt" to the http://domain:5080/openmeetings/public/ directory. This could be used to, for example, overwrite the /usr/bin/convert file (or any other 3 rd party integrated executable) with a shell script, which would be executed the next time an image file is uploaded and imagemagick is invoked.\
[CVE-2016-0784](https://www.cve.org/CVERecord?id=CVE-2016-0784)

All users are recommended to upgrade to Apache OpenMeetings 3.1.1

**Credit:** This issue was identified by `Andreas Lindh`

## CVE-2016-2163 - Stored Cross Site Scripting in Event description

**Severity:** Moderate

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.9.x before 3.1.1

**Description:** When creating an event, it is possible to create clickable URL links in the event description. These links will be present inside the event details once a participant enters the room via the event. It is possible to create a link like "javascript:alert('xss')", which will execute once the link is clicked. As the link is placed within an `<a>` tag, the actual link is not visible to the end user which makes it hard to tell if the link is legit or not.\
[CVE-2016-2163](https://www.cve.org/CVERecord?id=CVE-2016-2163)

All users are recommended to upgrade to Apache OpenMeetings 3.1.1

**Credit:** This issue was identified by `Andreas Lindh`

## CVE-2016-2164 - Arbitrary file read via SOAP API

**Severity:** Critical

**Vendor:** The Apache Software Foundation

**Versions Affected:** from 1.9.x before 3.1.1

**Description:** When attempting to upload a file via the API using the importFileByInternalUserId or importFile methods in the FileService, it is possible to read arbitrary files from the system. This is due to that Java's URL class is used without checking what protocol handler is specified in the API call.\
[CVE-2016-2164](https://www.cve.org/CVERecord?id=CVE-2016-2164)

All users are recommended to upgrade to Apache OpenMeetings 3.1.1

**Credit:** This issue was identified by `Andreas Lindh`
