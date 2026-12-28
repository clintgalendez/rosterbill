package io.rosterbill.timesheet.shift;

import io.rosterbill.timesheet.staff.Client;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

record ShiftResponse(
    UUID id,
    UUID clientId,
    String clientName,
    UUID staffId,
    String staffName,
    Instant start,
    Instant end,
    @Nullable TimeRange unpaidBreak,
    WorkedTime workedMinutes,
    ShiftStatus status,
    @Nullable String rejectionReason) {

  static ShiftResponse of(Shift shift) {
    Client client = shift.getAssignment().getClient();
    return new ShiftResponse(
        shift.getId(),
        client.getId(),
        client.getName(),
        shift.getStaff().getId(),
        shift.getStaff().getFullName(),
        shift.getTime().start(),
        shift.getTime().end(),
        shift.getUnpaidBreak(),
        shift.workedTime(),
        shift.getStatus(),
        shift.getRejectionReason());
  }
}
