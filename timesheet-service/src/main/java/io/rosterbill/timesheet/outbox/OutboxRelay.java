package io.rosterbill.timesheet.outbox;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Publishes recorded events to Kafka. Delivery is at least once: a crash after Kafka accepts an
 * event but before the row is marked means it is sent again, so consumers must ignore duplicates.
 */
@Component
class OutboxRelay {

  private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
  private static final int BATCH_SIZE = 100;

  private final JdbcClient jdbc;
  private final KafkaTemplate<String, String> kafka;
  private final TransactionTemplate transaction;

  OutboxRelay(
      JdbcClient jdbc,
      KafkaTemplate<String, String> kafka,
      TransactionTemplate transaction,
      MeterRegistry meters) {
    this.jdbc = jdbc;
    this.kafka = kafka;
    this.transaction = transaction;
    Gauge.builder("rosterbill.outbox.pending", this::countPending)
        .description("Events recorded but not yet accepted by Kafka")
        .register(meters);
  }

  private int countPending() {
    return jdbc.sql("SELECT count(*) FROM outbox_event WHERE published_at IS NULL")
        .query(Integer.class)
        .single();
  }

  @Scheduled(fixedDelayString = "${rosterbill.outbox.poll-interval}")
  void publishPending() {
    int published;
    do {
      published = transaction.execute(_ -> publishBatch());
    } while (published == BATCH_SIZE);
  }

  @Scheduled(cron = "${rosterbill.outbox.cleanup-cron}")
  void deleteOldEvents() {
    int deleted =
        jdbc.sql("DELETE FROM outbox_event WHERE published_at < now() - interval '7 days'")
            .update();
    log.info("Deleted {} published events older than 7 days", deleted);
  }

  private int publishBatch() {
    // Rows locked by another instance are skipped, so instances share the work.
    List<Event> events =
        jdbc.sql(
                """
                SELECT id, topic, message_key, payload::text AS payload
                FROM outbox_event
                WHERE published_at IS NULL
                ORDER BY created_at, id
                LIMIT :limit
                FOR UPDATE SKIP LOCKED
                """)
            .param("limit", BATCH_SIZE)
            .query(Event.class)
            .list();
    List<UUID> accepted = send(events);
    if (!accepted.isEmpty()) {
      jdbc.sql("UPDATE outbox_event SET published_at = now() WHERE id IN (:ids)")
          .param("ids", accepted)
          .update();
    }
    return accepted.size();
  }

  /** Returns the events that Kafka confirmed. The rest stay pending for the next poll. */
  private List<UUID> send(List<Event> events) {
    List<UUID> accepted = new ArrayList<>(events.size());
    List<CompletableFuture<UUID>> sending = new ArrayList<>(events.size());
    try {
      for (Event event : events) {
        sending.add(kafka.send(event.toRecord()).thenApply(_ -> event.id()));
      }
    } catch (KafkaException e) {
      log.warn("Kafka is unavailable, will retry: {}", e.getMessage());
    }
    for (CompletableFuture<UUID> sent : sending) {
      try {
        UUID eventId = sent.join();
        accepted.add(eventId);
        try (var _ = MDC.putCloseable("eventId", eventId.toString())) {
          log.info("Published event");
        }
      } catch (CompletionException e) {
        log.warn("Kafka did not accept an event, will retry: {}", e.getMessage());
      }
    }
    return accepted;
  }

  private record Event(UUID id, String topic, String messageKey, String payload) {

    /** The header lets a consumer log the event ID even if it cannot read the payload. */
    ProducerRecord<String, String> toRecord() {
      var message = new ProducerRecord<>(topic, messageKey, payload);
      message.headers().add("eventId", id.toString().getBytes(StandardCharsets.UTF_8));
      return message;
    }
  }
}
