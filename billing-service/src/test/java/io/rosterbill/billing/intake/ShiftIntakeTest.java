package io.rosterbill.billing.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.micrometer.core.instrument.MeterRegistry;
import io.rosterbill.billing.IntegrationTest;
import io.rosterbill.billing.TestData;
import io.rosterbill.billing.invoice.InvoiceLine;
import io.rosterbill.billing.invoice.InvoiceLineRepository;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class ShiftIntakeTest {

  @Autowired private KafkaTemplate<Object, Object> kafka;
  @Autowired private ConsumerFactory<String, String> consumers;
  @Autowired private InvoiceLineRepository lines;
  @Autowired private TestData data;
  @Autowired private JsonMapper json;
  @Autowired private MeterRegistry meters;

  @Test
  void anEventInTheSharedFormatBecomesAPricedLine() {
    ObjectNode event = eventFor(data.client());

    publish(event);

    InvoiceLine line = awaitLine(event);
    assertThat(line.getWorkDate()).isEqualTo(LocalDate.of(2026, 3, 2));
    assertThat(line.getStaffName()).isEqualTo("Mara Santos");
    // 1 h at 12.00, 7 h at 13.20 and 1 h of overtime at 15.00
    assertThat(line.getAmount()).isEqualByComparingTo("119.40");
  }

  @Test
  void deliveringAnEventTwiceBillsItOnce() {
    double duplicatesBefore = count("duplicate");
    UUID client = data.client();
    ObjectNode event = eventFor(client);
    ObjectNode later = eventFor(client);

    publish(event);
    publish(event);
    publish(later);

    // Events for one client are handled in order, so the repeat was handled before this one.
    awaitLine(later);
    assertThat(lines.findAll().stream().filter(l -> l.getShiftId().equals(shiftId(event))))
        .hasSize(1);
    assertThat(deadLetters(client)).isEmpty();
    assertThat(count("duplicate")).isEqualTo(duplicatesBefore + 1);
  }

  @ParameterizedTest
  @ValueSource(strings = {"shiftId", "workedMinutes", "workDate"})
  void anIncompleteEventIsSetAsideAndTheNextOneIsBilled(String missing) {
    UUID client = data.client();
    ObjectNode broken = eventFor(client);
    broken.remove(missing);
    // Read leniently, a missing number would become 0 and those minutes would never be billed.
    ObjectNode partial = eventFor(client);
    ((ObjectNode) partial.get("workedMinutes")).remove("regularNight");
    ObjectNode good = eventFor(client);

    publish(client, broken.toString());
    publish(client, partial.toString());
    publish(client, "not json");
    publish(good);

    awaitLine(good);
    assertThat(deadLetters(client))
        .containsExactly(broken.toString(), partial.toString(), "not json");
  }

  @Test
  void aShiftForAClientWithoutARateCardIsSetAside(CapturedOutput logs) {
    double before = count("dead-lettered");
    UUID unknownClient = UUID.randomUUID();
    ObjectNode event = eventFor(unknownClient);

    publish(event);

    await().atMost(Duration.ofSeconds(15)).until(() -> !deadLetters(unknownClient).isEmpty());
    assertThat(deadLetters(unknownClient)).containsExactly(event.toString());
    assertThat(count("dead-lettered")).isEqualTo(before + 1);
    assertThat(logs)
        .containsPattern("\\[" + event.get("eventId").asString() + "].*Moved an event to");
  }

  private ObjectNode eventFor(UUID client) {
    ObjectNode event = (ObjectNode) json.readTree(Path.of("../contracts/shift-approved.json"));
    return event
        .put("eventId", UUID.randomUUID().toString())
        .put("shiftId", UUID.randomUUID().toString())
        .put("clientId", client.toString());
  }

  private static UUID shiftId(ObjectNode event) {
    return UUID.fromString(event.get("shiftId").asString());
  }

  private void publish(ObjectNode event) {
    var message =
        new ProducerRecord<Object, Object>(
            ShiftApproved.TOPIC, event.get("clientId").asString(), event.toString());
    message
        .headers()
        .add("eventId", event.get("eventId").asString().getBytes(StandardCharsets.UTF_8));
    kafka.send(message).join();
  }

  private double count(String outcome) {
    return meters.get("rosterbill.intake.events").tag("outcome", outcome).counter().count();
  }

  private void publish(UUID client, String payload) {
    kafka.send(ShiftApproved.TOPIC, client.toString(), payload).join();
  }

  private InvoiceLine awaitLine(ObjectNode event) {
    return await()
        .atMost(Duration.ofSeconds(15))
        .until(() -> lines.findByShiftId(shiftId(event)), Optional::isPresent)
        .orElseThrow();
  }

  private List<String> deadLetters(UUID client) {
    List<String> found = new ArrayList<>();
    String group = "test-" + UUID.randomUUID();
    try (Consumer<String, String> consumer = consumers.createConsumer(group, "test")) {
      consumer.subscribe(List.of(KafkaConfiguration.DEAD_LETTER_TOPIC));
      // An empty poll before partitions are assigned does not mean the topic is empty.
      while (consumer.assignment().isEmpty()) {
        consumer
            .poll(Duration.ofMillis(100))
            .forEach(r -> collect(found, client, r.key(), r.value()));
      }
      consumer.poll(Duration.ofSeconds(1)).forEach(r -> collect(found, client, r.key(), r.value()));
    }
    return found;
  }

  private static void collect(List<String> found, UUID client, String key, String value) {
    if (key.equals(client.toString())) {
      found.add(value);
    }
  }
}
