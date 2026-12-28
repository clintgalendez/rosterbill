package io.rosterbill.timesheet.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;

import io.micrometer.core.instrument.MeterRegistry;
import io.rosterbill.timesheet.IntegrationTest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.kafka.KafkaContainer;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class OutboxRelayTest {

  @Autowired private Outbox outbox;
  @Autowired private OutboxRelay relay;
  @Autowired private JdbcClient jdbc;
  @Autowired private TransactionTemplate transaction;
  @Autowired private ConsumerFactory<String, String> consumers;
  @Autowired private KafkaContainer kafka;
  @Autowired private MeterRegistry meters;

  @Test
  void refusesToRecordAnEventOutsideATransaction() {
    assertThatExceptionOfType(IllegalTransactionStateException.class)
        .isThrownBy(() -> outbox.add(UUID.randomUUID(), "topic", "key", Map.of()));
  }

  @Test
  void parallelRelaysPublishEachEventOnce() throws Exception {
    String topic = "relay-" + UUID.randomUUID();
    int events = 350;
    transaction.executeWithoutResult(_ -> {
      for (int i = 0; i < events; i++) {
        outbox.add(UUID.randomUUID(), topic, "key", Map.of("n", i));
      }
    });

    try (ExecutorService pool = Executors.newFixedThreadPool(3)) {
      List<Future<?>> relays = new ArrayList<>();
      for (int i = 0; i < 3; i++) {
        relays.add(pool.submit(relay::publishPending));
      }
      for (Future<?> done : relays) {
        done.get();
      }
    }
    await().atMost(Duration.ofSeconds(10)).until(() -> pending(topic) == 0);

    assertThat(read(topic, events)).hasSize(events).doesNotHaveDuplicates();
  }

  @Test
  void eventsWaitWhileKafkaIsDownAndGoOutWhenItReturns(CapturedOutput logs) {
    String topic = "relay-" + UUID.randomUUID();
    UUID eventId = UUID.randomUUID();
    var docker = kafka.getDockerClient();
    docker.pauseContainerCmd(kafka.getContainerId()).exec();
    try {
      transaction.executeWithoutResult(_ -> outbox.add(eventId, topic, "key", Map.of("n", 1)));
      relay.publishPending();
      assertThat(pending(topic)).isEqualTo(1);
      assertThat(backlog()).isPositive();
      await()
          .atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> assertThat(logs).containsPattern("\\[" + eventId + "].*will retry"));
    } finally {
      docker.unpauseContainerCmd(kafka.getContainerId()).exec();
    }

    await().atMost(Duration.ofSeconds(30)).until(() -> pending(topic) == 0);

    assertThat(read(topic, 1)).isNotEmpty();
    await().atMost(Duration.ofSeconds(10)).until(() -> backlog() == 0);
    assertThat(logs).containsPattern("\\[" + eventId + "].*Published event");
  }

  @Test
  void cleanupDeletesOnlyOldPublishedEvents() {
    String topic = "cleanup-" + UUID.randomUUID();
    insert(topic, "now() - interval '8 days'");
    insert(topic, "now() - interval '6 days'");

    relay.deleteOldEvents();

    assertThat(
            jdbc.sql("SELECT count(*) FROM outbox_event WHERE topic = ?")
                .param(topic)
                .query(Integer.class)
                .single())
        .isEqualTo(1);
  }

  private void insert(String topic, String publishedAt) {
    jdbc.sql(
            """
            INSERT INTO outbox_event (id, topic, message_key, payload, published_at)
            VALUES (gen_random_uuid(), ?, 'key', '{}', %s)
            """
                .formatted(publishedAt))
        .param(topic)
        .update();
  }

  private double backlog() {
    return meters.get("rosterbill.outbox.pending").gauge().value();
  }

  private int pending(String topic) {
    return jdbc.sql("SELECT count(*) FROM outbox_event WHERE topic = ? AND published_at IS NULL")
        .param(topic)
        .query(Integer.class)
        .single();
  }

  /** Reads until the expected number arrives, then once more to catch any extra. */
  private List<String> read(String topic, int expected) {
    List<String> values = new ArrayList<>();
    try (Consumer<String, String> consumer = consumers.createConsumer(topic, "test")) {
      consumer.subscribe(List.of(topic));
      await()
          .atMost(Duration.ofSeconds(20))
          .until(() -> {
            poll(consumer, values);
            return values.size() >= expected;
          });
      poll(consumer, values);
    }
    return values;
  }

  private static void poll(Consumer<String, String> consumer, List<String> values) {
    for (ConsumerRecord<String, String> found : consumer.poll(Duration.ofMillis(500))) {
      values.add(found.value());
    }
  }
}
