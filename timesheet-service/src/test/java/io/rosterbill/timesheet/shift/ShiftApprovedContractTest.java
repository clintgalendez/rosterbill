package io.rosterbill.timesheet.shift;

import static org.assertj.core.api.Assertions.assertThat;

import io.rosterbill.timesheet.IntegrationTest;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

@IntegrationTest
class ShiftApprovedContractTest {

  @Autowired private JsonMapper json;

  @Test
  void eventsMatchTheSharedContract() {
    ShiftApproved event =
        new ShiftApproved(
            UUID.fromString("0199a1b2-0000-7000-8000-000000000001"),
            UUID.fromString("0199a1b2-0000-7000-8000-000000000002"),
            UUID.fromString("0199a1b2-0000-7000-8000-000000000003"),
            "Mara Santos",
            LocalDate.of(2026, 3, 2),
            new WorkedTime(60, 420, 60, 0),
            Instant.parse("2026-03-03T01:00:00Z"));

    assertThat(json.readTree(json.writeValueAsString(event)))
        .isEqualTo(json.readTree(Path.of("../contracts/shift-approved.json")));
  }
}
