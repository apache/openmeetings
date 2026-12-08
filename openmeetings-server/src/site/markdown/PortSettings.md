<!--
Licensed under the Apache License, Version 2.0 (the "License") http://www.apache.org/licenses/LICENSE-2.0
-->

# Port settings

## Prerequicites

<div class="om-callout border-danger"><b>NOTE:</b> All non-public ports <b>MUST</b> be closed</div>

## Default Configuration
 - Port 5443: HTTPS (For web interface)
 - Port 5080: HTTP (For unsecured web interface, useful if SSL proxy is being used)
 - Port 8888: KMS main websocket port (can be configured in `openmeetings.properties`)
 - Ports 1024..65535: KMS uses full port range for multimedia streams by default. It can be fine-tuned in KMS configs (Consult KMS documentation for details)
 - Port 5636: (_clustering_) OpenJPA cluster port. *MUST NOT* be opened to public network
 - Port 5701: (_clustering_) Hazelcast cluster port. *MUST NOT* be opened to public network
 - ** Some other ports might be required in case LDAP/SIP/STUN/TURN are configured Consult correspondent service documentation for details.

## Configure alternative ports

You need to change `$OM_HOME/conf/server.xml` file, OpenMeetings server need to be restarted so that changes are online.

## Preventing Firewall issues

A common way of bypassing the firewall is to change HTTP port to 80

## OpenMeetings over SSL

You can run OpenMeetings completely over SSL. See <a href="HTTPS.html">HTTPS guide</a>.
