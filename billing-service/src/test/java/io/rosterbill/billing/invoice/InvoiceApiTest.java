package io.rosterbill.billing.invoice;

import static org.assertj.core.api.Assertions.assertThat;

import io.rosterbill.billing.IntegrationTest;
import io.rosterbill.billing.TestData;
import io.rosterbill.billing.Tokens;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class InvoiceApiTest {

  private static final LocalDate MARCH_10 = LocalDate.of(2026, 3, 10);
  private static final WorkedMinutes NIGHT_SHIFT = new WorkedMinutes(0, 480, 0, 0);

  @Autowired private MockMvcTester mvc;
  @Autowired private JsonMapper json;
  @Autowired private TestData data;
  @Autowired private ShiftBilling billing;
  @Autowired private InvoiceRepository invoices;
  @Autowired private EntityManagerFactory entityManagers;

  @Test
  void aDraftIsReviewedAndIssuedOnce() {
    UUID client = data.client();
    bill(client);
    bill(client);
    String invoice = onlyInvoiceOf(client);

    JsonNode draft = body(send(HttpMethod.GET, "/api/invoices/" + invoice, null));
    assertThat(draft.at("/invoice/status").asString()).isEqualTo("DRAFT");
    assertThat(draft.at("/invoice/month").asString()).isEqualTo("2026-03");
    assertThat(draft.at("/invoice/total").decimalValue()).isEqualByComparingTo("211.20");
    assertThat(draft.get("lines")).hasSize(2);

    MvcTestResult issued = send(HttpMethod.POST, "/api/invoices/" + invoice + "/issue", null);
    assertThat(issued).hasStatusOk();
    assertThat(body(issued).at("/invoice/status").asString()).isEqualTo("ISSUED");
    assertThat(body(issued).at("/invoice/issuedAt").asString()).isNotEmpty();

    assertThat(send(HttpMethod.POST, "/api/invoices/" + invoice + "/issue", null))
        .hasStatus(HttpStatus.CONFLICT);
  }

  @Test
  void renamingAClientChangesDraftsButNotIssuedInvoices() {
    UUID client = data.client();
    bill(client);
    String uri = "/api/invoices/" + onlyInvoiceOf(client);
    JsonNode issued = body(send(HttpMethod.POST, uri + "/issue", null));
    // March is closed, so this opens a draft for April.
    bill(client);

    assertThat(send(HttpMethod.PUT, "/api/rate-cards/" + client, rates("USD", "12.00")))
        .hasStatusOk();

    assertThat(body(send(HttpMethod.GET, uri, null))).isEqualTo(issued);
    assertThat(
            body(send(HttpMethod.GET, "/api/invoices?clientId=" + client, null))
                .get("items")
                .valueStream()
                .map(i -> i.get("month").asString() + " " + i.get("clientName").asString()))
        .containsExactly("2026-04 Client", "2026-03 Client " + client);
  }

  @Test
  void anInvoiceWithoutShiftsCannotBeIssued() {
    UUID client = data.client();
    data.inTransaction(
        () -> invoices.createDraft(UUID.randomUUID(), client, LocalDate.of(2026, 3, 1), "USD"));

    assertThat(send(HttpMethod.POST, "/api/invoices/" + onlyInvoiceOf(client) + "/issue", null))
        .hasStatus(HttpStatus.CONFLICT);
  }

  /** Whichever wins, the shift must be billed, and never on the invoice that was already sent. */
  @RepeatedTest(5)
  void issuingWhileAShiftArrivesNeverChangesTheIssuedTotal() throws Exception {
    UUID client = data.client();
    bill(client);
    String invoice = onlyInvoiceOf(client);

    JsonNode issued;
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Future<MvcTestResult> issuing =
          pool.submit(() -> send(HttpMethod.POST, "/api/invoices/" + invoice + "/issue", null));
      Future<?> arriving = pool.submit(() -> bill(client));
      issued = body(issuing.get());
      arriving.get();
    }

    JsonNode later = body(send(HttpMethod.GET, "/api/invoices/" + invoice, null));
    assertThat(later).isEqualTo(issued);
    assertThat(
            body(send(HttpMethod.GET, "/api/invoices?clientId=" + client, null))
                .get("items")
                .valueStream()
                .mapToInt(i -> i.get("shifts").asInt())
                .sum())
        .isEqualTo(2);
  }

  @Test
  void theTotalMatchesTheLinesWhileShiftsArrive() throws Exception {
    UUID client = data.client();
    bill(client);
    String invoice = onlyInvoiceOf(client);

    try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
      Future<?> arriving =
          pool.submit(() -> {
            for (int i = 0; i < 200; i++) {
              bill(client);
            }
          });
      while (!arriving.isDone()) {
        JsonNode detail = body(send(HttpMethod.GET, "/api/invoices/" + invoice, null));
        assertThat(detail.at("/invoice/shifts").asInt()).isEqualTo(detail.get("lines").size());
      }
      arriving.get();
    }
  }

  @Test
  void readingAnInvoiceTakesTheSameQueriesHoweverLongItIs() {
    UUID small = data.client();
    bill(small);
    UUID large = data.client();
    for (int i = 0; i < 20; i++) {
      bill(large);
    }

    assertThat(queriesToRead(onlyInvoiceOf(large)))
        .isEqualTo(queriesToRead(onlyInvoiceOf(small)))
        .isEqualTo(2);
  }

  @Test
  void theListCanBeFilteredAndPaged() {
    UUID client = data.client();
    List<String> months = new ArrayList<>();
    for (int month = 1; month <= 3; month++) {
      billing.bill(
          UUID.randomUUID(), client, "Mara Santos", LocalDate.of(2026, month, 5), NIGHT_SHIFT);
    }

    for (int page = 0; page < 2; page++) {
      JsonNode found =
          body(
              send(
                  HttpMethod.GET,
                  "/api/invoices?status=DRAFT&size=2&clientId=" + client + "&page=" + page,
                  null));
      found.get("items").valueStream().forEach(i -> months.add(i.get("month").asString()));
      assertThat(found.get("hasNext").asBoolean()).isEqualTo(page == 0);
    }

    assertThat(months).containsExactly("2026-03", "2026-02", "2026-01");
    assertThat(
            body(send(HttpMethod.GET, "/api/invoices?status=ISSUED&clientId=" + client, null))
                .get("items"))
        .isEmpty();
  }

  @Test
  void unknownInvoicesAndBadParametersAreReported() {
    assertThat(send(HttpMethod.GET, "/api/invoices/" + UUID.randomUUID(), null))
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(send(HttpMethod.GET, "/api/invoices?size=0", null))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(send(HttpMethod.GET, "/api/invoices/not-an-id", null))
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  @Test
  void aRateChangeAppliesOnlyToShiftsBilledAfterwards() {
    UUID client = data.client();
    bill(client);

    assertThat(send(HttpMethod.PUT, "/api/rate-cards/" + client, rates("USD", "24.00")))
        .hasStatusOk();
    bill(client);

    // Checked as text, because parsing would hide a missing trailing zero.
    assertThat(send(HttpMethod.GET, "/api/invoices/" + onlyInvoiceOf(client), null))
        .bodyText()
        .containsSubsequence("\"total\":316.80", "\"amount\":105.60", "\"amount\":211.20");
  }

  @Test
  void aNewClientGetsARateCardWhoseCurrencyIsFixed() {
    String uri = "/api/rate-cards/" + UUID.randomUUID();
    assertThat(send(HttpMethod.GET, uri, null)).hasStatus(HttpStatus.NOT_FOUND);

    assertThat(send(HttpMethod.PUT, uri, rates("AUD", "18.50"))).hasStatusOk();
    assertThat(body(send(HttpMethod.GET, uri, null)).get("hourlyRate").decimalValue())
        .isEqualByComparingTo("18.50");
    assertThat(send(HttpMethod.PUT, uri, rates("USD", "18.50"))).hasStatus(HttpStatus.CONFLICT);
  }

  @Test
  void invalidRatesAreReportedByField() {
    MvcTestResult result =
        send(HttpMethod.PUT, "/api/rate-cards/" + UUID.randomUUID(), rates("USD", "-1"));

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(body(result).at("/errors/0/field").asString()).isEqualTo("hourlyRate");
    assertThat(send(HttpMethod.PUT, "/api/rate-cards/" + UUID.randomUUID(), rates("NOPE", "1")))
        .hasStatus(HttpStatus.BAD_REQUEST);
  }

  private void bill(UUID client) {
    billing.bill(UUID.randomUUID(), client, "Mara Santos", MARCH_10, NIGHT_SHIFT);
  }

  private static String rates(String currency, String hourlyRate) {
    return """
    {"clientName": "Client", "currency": "%s", "hourlyRate": %s, "nightPremium": 0.10,
     "overtimeMultiplier": 1.25}
    """
        .formatted(currency, hourlyRate);
  }

  private String onlyInvoiceOf(UUID client) {
    JsonNode items =
        body(send(HttpMethod.GET, "/api/invoices?clientId=" + client, null)).get("items");
    assertThat(items).hasSize(1);
    return items.get(0).get("id").asString();
  }

  private long queriesToRead(String invoice) {
    Statistics statistics = entityManagers.unwrap(SessionFactory.class).getStatistics();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    assertThat(send(HttpMethod.GET, "/api/invoices/" + invoice, null)).hasStatusOk();
    long queries = statistics.getPrepareStatementCount();
    statistics.setStatisticsEnabled(false);
    return queries;
  }

  private MvcTestResult send(HttpMethod method, String uri, String body) {
    var request =
        mvc.method(method)
            .uri(uri)
            .header("Authorization", Tokens.bearer("BILLING"))
            .contentType(MediaType.APPLICATION_JSON);
    return (body == null ? request : request.content(body)).exchange();
  }

  private JsonNode body(MvcTestResult result) {
    return json.readTree(result.getResponse().getContentAsByteArray());
  }
}
