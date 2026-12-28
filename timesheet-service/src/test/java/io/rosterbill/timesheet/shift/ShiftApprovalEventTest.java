package io.rosterbill.timesheet.shift;

import static org.assertj.core.api.Assertions.assertThat;

import io.rosterbill.timesheet.IntegrationTest;
import io.rosterbill.timesheet.TestData;
import io.rosterbill.timesheet.staff.Assignment;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class ShiftApprovalEventTest {

  /** 22:00 on 2 March in Manila. */
  private static final Instant TEN_PM = Instant.parse("2026-03-02T14:00:00Z");

  @Autowired private ShiftService service;
  @Autowired private TestData data;
  @Autowired private JdbcClient jdbc;
  @Autowired private TransactionTemplate transaction;

  @Test
  void approvingRecordsOneEventWithTheHoursToBill() {
    Assignment assignment = data.assignment();
    UUID shiftId = submit(assignment);

    service.approve(assignment.getSupervisor().getId(), shiftId);

    assertThat(eventsFor(shiftId)).isEqualTo(1);
    assertThat(
            jdbc.sql(
                    """
                    SELECT payload ->> 'workDate' || ' ' || (payload #>> '{workedMinutes,regularNight}')
                    FROM outbox_event WHERE payload ->> 'shiftId' = ?
                    """)
                .param(shiftId.toString())
                .query(String.class)
                .single())
        .isEqualTo("2026-03-02 480");
  }

  @Test
  void anApprovalThatRollsBackLeavesNoEvent() {
    Assignment assignment = data.assignment();
    UUID shiftId = submit(assignment);

    transaction.executeWithoutResult(status -> {
      service.approve(assignment.getSupervisor().getId(), shiftId);
      status.setRollbackOnly();
    });

    assertThat(eventsFor(shiftId)).isZero();
  }

  @Test
  void rejectingRecordsNoEvent() {
    Assignment assignment = data.assignment();
    UUID shiftId = submit(assignment);

    service.reject(assignment.getSupervisor().getId(), shiftId, "Wrong day");

    assertThat(eventsFor(shiftId)).isZero();
  }

  private UUID submit(Assignment assignment) {
    return service
        .submit(
            assignment.getStaff().getId(),
            new SubmitShiftRequest(
                assignment.getClient().getId(),
                TEN_PM,
                TEN_PM.plus(8, ChronoUnit.HOURS),
                null,
                null))
        .id();
  }

  private int eventsFor(UUID shiftId) {
    return jdbc.sql("SELECT count(*) FROM outbox_event WHERE payload ->> 'shiftId' = ?")
        .param(shiftId.toString())
        .query(Integer.class)
        .single();
  }
}
