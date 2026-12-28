package io.rosterbill.billing.summary;

import static org.assertj.core.api.Assertions.assertThat;

import io.rosterbill.billing.IntegrationTest;
import io.rosterbill.billing.TestData;
import io.rosterbill.billing.Tokens;
import io.rosterbill.billing.invoice.ShiftBilling;
import io.rosterbill.billing.invoice.WorkedMinutes;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.testcontainers.containers.GenericContainer;

@IntegrationTest
class ClientSummaryTest {

  @Autowired private MockMvcTester mvc;
  @Autowired private TestData data;
  @Autowired private ShiftBilling billing;
  @Autowired private JdbcClient jdbc;
  @Autowired private GenericContainer<?> redis;

  @Test
  void addsUpEachMonthOfTheYear() {
    UUID client = data.client();
    bill(client, LocalDate.of(2025, 12, 31));
    bill(client, LocalDate.of(2026, 1, 1));
    bill(client, LocalDate.of(2026, 3, 2));
    bill(client, LocalDate.of(2026, 3, 3));

    assertThat(summary(client))
        .hasStatusOk()
        .bodyJson()
        .isStrictlyEqualTo(
            """
            {"clientId": "%s", "year": 2026, "currency": "USD", "months": [
              {"month": "2026-01", "shifts": 1, "minutes": 480, "amount": 105.60},
              {"month": "2026-03", "shifts": 2, "minutes": 960, "amount": 211.20}
            ]}
            """
                .formatted(client));
  }

  @Test
  void aRepeatedRequestIsAnsweredFromTheCache() throws Exception {
    UUID client = data.client();
    bill(client, LocalDate.of(2026, 3, 2));
    String first = text(summary(client));

    // A change behind the service's back shows whether the database is asked again.
    jdbc.sql(
            """
            UPDATE invoice_line SET amount = 1 WHERE invoice_id IN
              (SELECT id FROM invoice WHERE client_id = ?)
            """)
        .param(client)
        .update();

    assertThat(text(summary(client))).isEqualTo(first);
  }

  @Test
  void aNewlyBilledShiftShowsUpAtOnce() {
    UUID client = data.client();
    bill(client, LocalDate.of(2026, 3, 2));
    assertThat(summary(client)).bodyJson().extractingPath("$.months[0].shifts").isEqualTo(1);

    bill(client, LocalDate.of(2026, 3, 3));

    assertThat(summary(client)).bodyJson().extractingPath("$.months[0].shifts").isEqualTo(2);
  }

  @Test
  void keepsWorkingWithoutRedis() {
    UUID client = data.client();
    var docker = redis.getDockerClient();
    docker.pauseContainerCmd(redis.getContainerId()).exec();
    try {
      bill(client, LocalDate.of(2026, 3, 2));

      assertThat(summary(client))
          .hasStatusOk()
          .bodyJson()
          .extractingPath("$.months[0].amount")
          .isEqualTo(105.60);
    } finally {
      docker.unpauseContainerCmd(redis.getContainerId()).exec();
    }
  }

  @Test
  void unknownClientsAndYearsAreRefused() {
    assertThat(summary(UUID.randomUUID())).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(get("/api/clients/" + UUID.randomUUID() + "/summary?year=1"))
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  private void bill(UUID client, LocalDate workDate) {
    billing.bill(
        UUID.randomUUID(), client, "Mara Santos", workDate, new WorkedMinutes(0, 480, 0, 0));
  }

  private MvcTestResult summary(UUID client) {
    return get("/api/clients/" + client + "/summary?year=2026");
  }

  private MvcTestResult get(String uri) {
    return mvc.get().uri(uri).header("Authorization", Tokens.bearer("BILLING")).exchange();
  }

  private static String text(MvcTestResult result) throws Exception {
    return result.getResponse().getContentAsString();
  }
}
