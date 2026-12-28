package io.rosterbill.billing.intake;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import io.rosterbill.billing.IntegrationTest;
import io.rosterbill.billing.TestData;
import io.rosterbill.billing.invoice.InvoiceLineRepository;
import io.rosterbill.billing.invoice.ShiftBilling;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.CannotCreateTransactionException;

@IntegrationTest
class DatabaseOutageTest {

  @MockitoSpyBean private ShiftBilling billing;
  @Autowired private KafkaTemplate<Object, Object> kafka;
  @Autowired private InvoiceLineRepository lines;
  @Autowired private TestData data;

  @Test
  void eventsAreRetriedUntilTheDatabaseReturns() {
    var down = new CannotCreateTransactionException("Database is away");
    // One more failure than an event with any other problem is allowed.
    doThrow(down, down, down)
        .doCallRealMethod()
        .when(billing)
        .bill(any(), any(), any(), any(), any());
    UUID client = data.client();
    UUID shift = UUID.randomUUID();

    kafka
        .send(
            ShiftApproved.TOPIC,
            client.toString(),
            """
            {"eventId": "%s", "shiftId": "%s", "clientId": "%s", "staffName": "Mara Santos",
             "workDate": "2026-03-02", "workedMinutes": {"regularDay": 0, "regularNight": 480,
             "overtimeDay": 0, "overtimeNight": 0}}
            """
                .formatted(UUID.randomUUID(), shift, client))
        .join();

    await().atMost(Duration.ofSeconds(15)).until(() -> lines.existsByShiftId(shift));
    assertThat(lines.findByShiftId(shift).orElseThrow().getAmount()).isEqualByComparingTo("105.60");
  }
}
