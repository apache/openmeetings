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
package org.apache.openmeetings.db.dao.upgrade;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * one-shot data fix for appointment rooms created before owner_id was populated, safe to re-run
 * @deprecated was created to perform "inline" data update, Must be dropped in future versions
 */
@Service
@Deprecated(since = "9.3.0", forRemoval = true)
class AppointmentRoomsUpgrade {
	private static final Logger log = LoggerFactory.getLogger(AppointmentRoomsUpgrade.class);
	private static final String SELECT_QUERY = """
		SELECT r.id, a.owner.id
		FROM Appointment a JOIN a.room r
		WHERE r.deleted = false AND r.appointment = true
			AND r.ownerId IS NULL AND a.deleted = false
		ORDER BY a.id""";
	private static final String UPDATE_QUERY = """
		UPDATE Room r
		SET r.ownerId = :ownerId, r.ispublic = false
		WHERE r.id IN :ids""";
	private static final int BACKFILL_CHUNK_SIZE = 500;

	@PersistenceContext
	private EntityManager em;
	@Inject
	private PlatformTransactionManager txManager;

	private final AtomicBoolean started = new AtomicBoolean(false);

	private void performUpdate(Map<Long, List<Long>> byOwner) {
		final TransactionTemplate transactionTemplate = new TransactionTemplate(txManager);
		int updated = 0;
		for (Map.Entry<Long, List<Long>> entry : byOwner.entrySet()) {
			List<Long> ids = entry.getValue();
			for (int i = 0; i < ids.size(); i += BACKFILL_CHUNK_SIZE) {
				List<Long> sublist = ids.subList(i, Math.min(i + BACKFILL_CHUNK_SIZE, ids.size()));
				log.debug("[performUpdate] Room(s) {} updated", sublist);
				try {
					updated += transactionTemplate.execute(status -> {
						return em.createQuery(UPDATE_QUERY)
							.setParameter("ownerId", entry.getKey())
							.setParameter("ids", sublist)
							.executeUpdate();
					});
				} catch (Exception ex) {
					log.error("[performUpdate] Unexpected exception", ex);
				}
			}
		}
		if (updated > 0) {
			log.info("Backfilled ownership for {} appointment room(s)", updated);
		}
	}

	private void backfillRooms() {
		final TransactionTemplate transactionTemplate = new TransactionTemplate(txManager);
		transactionTemplate.setReadOnly(true);
		List<Object[]> ids = transactionTemplate.execute(action -> em.createQuery(SELECT_QUERY, Object[].class).getResultList());
		// room id -> owner of the oldest living appointment
		Map<Long, Long> rooms = new HashMap<>();
		for (Object[] row : ids) {
			Long prev = rooms.putIfAbsent((Long)row[0], (Long)row[1]);
			if (prev != null && !prev.equals(row[1])) {
				log.warn("Room {} is shared by appointments of users {} and {}, assigning to {}", row[0], prev, row[1], prev);
			}
		}
		performUpdate(rooms.entrySet().stream()
				.collect(Collectors.groupingBy(Map.Entry::getValue,
						Collectors.mapping(Map.Entry::getKey, Collectors.toList()))));
	}

	@EventListener(ContextRefreshedEvent.class)
	private void backfillAppointmentRooms() {
		if (started.compareAndSet(false, true)) {
			Thread.startVirtualThread(this::backfillRooms);
		}
	}
}
