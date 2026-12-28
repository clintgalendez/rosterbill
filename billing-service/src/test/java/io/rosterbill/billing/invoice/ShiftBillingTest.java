package io.rosterbill.billing.invoice;

import static org.assertj.core.api.Assertions.assertThat;

import io.rosterbill.billing.IntegrationTest;
import io.rosterbill.billing.TestData;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class ShiftBillingTest {

  private static final WorkedMinutes NIGHT_SHIFT = new WorkedMinutes(0, 480, 0, 0);
  private static final LocalDate MARCH = LocalDate.of(2026, 3, 1);

  @Autowired private ShiftBilling billing;
  @Autowired private InvoiceRepository invoices;
  @Autowired private TestData data;
  @Autowired private JdbcClient jdbc;
  @Autowired private TransactionTemplate transaction;

  @Test
  void aShiftForAnIssuedMonthGoesOnTheNextOpenInvoice() {
    UUID client = data.client();
    bill(client, LocalDate.of(2026, 3, 10));
    issue(client, MARCH);
    bill(client, LocalDate.of(2026, 4, 10));
    issue(client, MARCH.plusMonths(1));

    bill(client, LocalDate.of(2026, 3, 31));

    assertThat(linesPerMonth(client)).containsExactly("2026-03 1", "2026-04 1", "2026-05 1");
  }

  @Test
  void aRepeatForAnIssuedMonthDoesNotOpenAnEmptyInvoice() {
    UUID client = data.client();
    UUID shift = UUID.randomUUID();
    billing.bill(shift, client, "Mara Santos", MARCH, NIGHT_SHIFT);
    issue(client, MARCH);

    assertThat(billing.bill(shift, client, "Mara Santos", MARCH, NIGHT_SHIFT)).isFalse();

    assertThat(linesPerMonth(client)).containsExactly("2026-03 1");
  }

  @Test
  void concurrentShiftsForANewMonthShareOneDraft() throws Exception {
    UUID client = data.client();
    int shifts = 8;
    CyclicBarrier together = new CyclicBarrier(shifts);

    try (ExecutorService pool = Executors.newFixedThreadPool(shifts)) {
      List<Future<?>> billed = new ArrayList<>();
      for (int i = 0; i < shifts; i++) {
        billed.add(
            pool.submit(() -> {
              together.await();
              bill(client, LocalDate.of(2026, 3, 10));
              return null;
            }));
      }
      for (Future<?> done : billed) {
        done.get();
      }
    }

    assertThat(linesPerMonth(client)).containsExactly("2026-03 8");
  }

  private void bill(UUID client, LocalDate workDate) {
    assertThat(billing.bill(UUID.randomUUID(), client, "Mara Santos", workDate, NIGHT_SHIFT))
        .isTrue();
  }

  private void issue(UUID client, LocalDate period) {
    transaction.executeWithoutResult(_ ->
        invoices
            .lockByClientIdAndPeriod(client, period)
            .orElseThrow()
            .issue("Client", Instant.now()));
  }

  private List<String> linesPerMonth(UUID client) {
    return jdbc.sql(
            """
            SELECT to_char(period, 'YYYY-MM') || ' ' || count(l.id)
            FROM invoice i LEFT JOIN invoice_line l ON l.invoice_id = i.id
            WHERE client_id = ? GROUP BY period ORDER BY period
            """)
        .param(client)
        .query(String.class)
        .list();
  }
}
