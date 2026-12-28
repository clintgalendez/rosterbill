package io.rosterbill.timesheet.shift;

import static org.assertj.core.api.Assertions.assertThat;

import io.rosterbill.timesheet.IntegrationTest;
import io.rosterbill.timesheet.TestData;
import io.rosterbill.timesheet.security.TokenIssuer;
import io.rosterbill.timesheet.staff.Assignment;
import io.rosterbill.timesheet.staff.Role;
import io.rosterbill.timesheet.staff.Staff;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class ShiftApiTest {

  /** 22:00 in Manila. */
  private static final Instant TEN_PM = Instant.parse("2026-03-02T14:00:00Z");

  @Autowired private MockMvcTester mvc;
  @Autowired private JsonMapper json;
  @Autowired private TestData data;
  @Autowired private TokenIssuer tokens;
  @Autowired private ShiftRepository shifts;

  @Test
  void aNightShiftGoesFromSubmittedToApproved() {
    Assignment assignment = data.assignment();

    MvcTestResult submitted = submit(assignment, TEN_PM, 8);

    assertThat(submitted).hasStatus(HttpStatus.CREATED);
    JsonNode shift = body(submitted);
    assertThat(shift.get("status").asString()).isEqualTo("SUBMITTED");
    assertThat(shift.at("/workedMinutes/regularNight").asInt()).isEqualTo(480);

    MvcTestResult approved = decide(assignment.getSupervisor(), shift, "approve", null);

    assertThat(approved).hasStatusOk();
    assertThat(body(approved).get("status").asString()).isEqualTo("APPROVED");
    Shift stored = stored(shift);
    assertThat(stored.getDecidedAt()).isNotNull();
  }

  @Test
  void aRejectionNeedsAReasonAndKeepsIt() {
    Assignment assignment = data.assignment();
    JsonNode shift = body(submit(assignment, TEN_PM, 8));

    assertThat(decide(assignment.getSupervisor(), shift, "reject", "{\"reason\":\" \"}"))
        .hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(decide(assignment.getSupervisor(), shift, "reject", "{\"reason\":\"Wrong day\"}"))
        .hasStatusOk();

    assertThat(stored(shift).getRejectionReason()).isEqualTo("Wrong day");
  }

  @Test
  void aShiftCanOnlyBeDecidedOnce() {
    Assignment assignment = data.assignment();
    JsonNode shift = body(submit(assignment, TEN_PM, 8));
    decide(assignment.getSupervisor(), shift, "approve", null);

    assertThat(decide(assignment.getSupervisor(), shift, "approve", null))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(decide(assignment.getSupervisor(), shift, "reject", "{\"reason\":\"Late\"}"))
        .hasStatus(HttpStatus.CONFLICT);
    assertThat(stored(shift).getStatus()).isEqualTo(ShiftStatus.APPROVED);
  }

  @RepeatedTest(5)
  void concurrentDecisionsLeaveExactlyOneStanding() throws Exception {
    Assignment assignment = data.assignment();
    JsonNode shift = body(submit(assignment, TEN_PM, 8));

    List<Integer> statuses =
        together(
            () -> decide(assignment.getSupervisor(), shift, "approve", null),
            () -> decide(assignment.getSupervisor(), shift, "reject", "{\"reason\":\"No\"}"));

    assertThat(statuses).containsExactlyInAnyOrder(200, 409);
  }

  @RepeatedTest(5)
  void concurrentOverlappingSubmissionsGiveOneCleanConflict() throws Exception {
    Assignment assignment = data.assignment();

    List<Integer> statuses =
        together(
            () -> submit(assignment, TEN_PM, 8),
            () -> submit(assignment, TEN_PM.plus(1, ChronoUnit.HOURS), 8));

    assertThat(statuses).containsExactlyInAnyOrder(201, 409);
  }

  @Test
  void supervisorsCannotSeeOrDecideShiftsTheyDoNotSupervise() {
    JsonNode shift = body(submit(data.assignment(), TEN_PM, 8));
    Staff stranger = data.staff(Role.SUPERVISOR);

    assertThat(decide(stranger, shift, "approve", null)).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(body(list(stranger, "")).get("items")).isEmpty();
    assertThat(stored(shift).getStatus()).isEqualTo(ShiftStatus.SUBMITTED);
  }

  @Test
  void staffSeeOnlyTheirOwnShifts() {
    Staff supervisor = data.staff(Role.SUPERVISOR);
    Assignment mine = data.assignment(data.staff(Role.EMPLOYEE), supervisor);
    Assignment theirs = data.assignment(data.staff(Role.EMPLOYEE), supervisor);
    JsonNode myShift = body(submit(mine, TEN_PM, 8));
    submit(theirs, TEN_PM, 8);

    assertThat(ids(body(list(mine.getStaff(), "")))).containsExactly(myShift.get("id").asString());
    assertThat(ids(body(list(supervisor, "")))).hasSize(2);
  }

  @Test
  void rolesLimitWhoCanSubmitAndDecide() {
    Assignment assignment = data.assignment();
    JsonNode shift = body(submit(assignment, TEN_PM, 8));

    assertThat(decide(assignment.getStaff(), shift, "approve", null))
        .hasStatus(HttpStatus.FORBIDDEN);
    assertThat(
            send(
                HttpMethod.POST,
                "/api/shifts",
                assignment.getSupervisor(),
                request(assignment, TEN_PM, 8)))
        .hasStatus(HttpStatus.FORBIDDEN);
    assertThat(list(data.staff(Role.BILLING), "")).hasStatus(HttpStatus.FORBIDDEN);
  }

  @Test
  void submittingForAnUnassignedClientIsRefused() {
    Assignment mine = data.assignment();
    Assignment other = data.assignment();

    assertThat(send(HttpMethod.POST, "/api/shifts", mine.getStaff(), request(other, TEN_PM, 8)))
        .hasStatus(HttpStatus.NOT_FOUND);
  }

  @ParameterizedTest(name = "{5}: {0} to {1}, break {2} to {3}")
  @CsvSource({
    // start, end, break start, break end, field, message
    "2026-03-02T14:00:00Z, 2026-03-02T14:00:00Z, , , end, must be after start",
    "2026-03-02T14:00:00Z, 2026-03-03T06:01:00Z, , , end, must be at most 16 hours after start",
    "2026-03-02T14:00:30Z, 2026-03-02T15:00:00Z, , , start, must be a whole minute",
    "2999-03-02T14:00:00Z, 2999-03-02T15:00:00Z, , , end, must not be in the future",
    "2026-03-02T14:00:00Z, 2026-03-02T22:00:00Z, 2026-03-02T15:00:00Z, , breakEnd, must be given together with breakStart",
    "2026-03-02T14:00:00Z, 2026-03-02T22:00:00Z, 2026-03-02T13:00:00Z, 2026-03-02T15:00:00Z, breakStart, must be within the shift",
    "2026-03-02T14:00:00Z, 2026-03-02T22:00:00Z, 2026-03-02T21:00:00Z, 2026-03-02T23:00:00Z, breakEnd, must be within the shift",
    ", 2026-03-02T22:00:00Z, , , start, must not be null",
  })
  void invalidTimesAreReportedByField(
      String start, String end, String breakStart, String breakEnd, String field, String message) {
    Assignment assignment = data.assignment();
    var request =
        json.createObjectNode()
            .put("clientId", assignment.getClient().getId().toString())
            .put("start", start)
            .put("end", end)
            .put("breakStart", breakStart)
            .put("breakEnd", breakEnd);

    MvcTestResult result =
        send(HttpMethod.POST, "/api/shifts", assignment.getStaff(), request.toString());

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    JsonNode errors = body(result).get("errors");
    assertThat(errors).hasSize(1);
    assertThat(errors.get(0).get("field").asString()).isEqualTo(field);
    assertThat(errors.get(0).get("message").asString()).isEqualTo(message);
  }

  @Test
  void pagingVisitsEveryShiftOnceEvenWhenStartTimesTie() {
    Staff supervisor = data.staff(Role.SUPERVISOR);
    List<String> expected = new ArrayList<>();
    for (int person = 0; person < 3; person++) {
      Assignment assignment = data.assignment(data.staff(Role.EMPLOYEE), supervisor);
      for (int day = 0; day < 3; day++) {
        expected.add(id(submit(assignment, TEN_PM.plus(day, ChronoUnit.DAYS), 8)));
      }
    }

    List<String> visited = new ArrayList<>();
    String cursor = "";
    do {
      JsonNode page = body(list(supervisor, "?limit=2" + cursor));
      visited.addAll(ids(page));
      JsonNode next = page.get("nextCursor");
      cursor = next == null || next.isNull() ? null : "&cursor=" + next.asString();
    } while (cursor != null);

    assertThat(visited).containsExactlyInAnyOrderElementsOf(expected);
  }

  @Test
  void listCanBeFilteredByStatus() {
    Assignment assignment = data.assignment();
    JsonNode first = body(submit(assignment, TEN_PM, 8));
    String second = id(submit(assignment, TEN_PM.plus(1, ChronoUnit.DAYS), 8));
    decide(assignment.getSupervisor(), first, "approve", null);

    assertThat(ids(body(list(assignment.getSupervisor(), "?status=SUBMITTED"))))
        .containsExactly(second);
  }

  @ParameterizedTest
  @CsvSource({"?limit=0", "?limit=101", "?cursor=nonsense", "?cursor=MTIz", "?status=LOST"})
  void badListParametersAreRefused(String query) {
    assertThat(list(data.staff(Role.EMPLOYEE), query)).hasStatus(HttpStatus.BAD_REQUEST);
  }

  private MvcTestResult submit(Assignment assignment, Instant start, int hours) {
    return send(
        HttpMethod.POST, "/api/shifts", assignment.getStaff(), request(assignment, start, hours));
  }

  private static String request(Assignment assignment, Instant start, int hours) {
    return "{\"clientId\":\"%s\",\"start\":\"%s\",\"end\":\"%s\"}"
        .formatted(assignment.getClient().getId(), start, start.plus(hours, ChronoUnit.HOURS));
  }

  private MvcTestResult decide(Staff by, JsonNode shift, String decision, String body) {
    return send(
        HttpMethod.POST, "/api/shifts/" + shift.get("id").asString() + "/" + decision, by, body);
  }

  private MvcTestResult list(Staff by, String query) {
    return send(HttpMethod.GET, "/api/shifts" + query, by, null);
  }

  private MvcTestResult send(HttpMethod method, String uri, Staff by, String body) {
    var request =
        mvc.method(method)
            .uri(uri)
            .header("Authorization", "Bearer " + token(by))
            .contentType(MediaType.APPLICATION_JSON);
    return (body == null ? request : request.content(body)).exchange();
  }

  private String token(Staff staff) {
    return tokens.issue(staff.getId().toString(), staff.getRole()).getTokenValue();
  }

  private JsonNode body(MvcTestResult result) {
    return json.readTree(result.getResponse().getContentAsByteArray());
  }

  private String id(MvcTestResult result) {
    return body(result).get("id").asString();
  }

  private static List<String> ids(JsonNode page) {
    return page.get("items").valueStream().map(item -> item.get("id").asString()).toList();
  }

  private Shift stored(JsonNode shift) {
    return shifts.findById(UUID.fromString(shift.get("id").asString())).orElseThrow();
  }

  private static List<Integer> together(
      Callable<MvcTestResult> first, Callable<MvcTestResult> second) throws Exception {
    CyclicBarrier barrier = new CyclicBarrier(2);
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      List<Future<Integer>> results = new ArrayList<>();
      for (Callable<MvcTestResult> call : List.of(first, second)) {
        results.add(
            pool.submit(() -> {
              barrier.await();
              return call.call().getResponse().getStatus();
            }));
      }
      return List.of(results.get(0).get(), results.get(1).get());
    }
  }
}
