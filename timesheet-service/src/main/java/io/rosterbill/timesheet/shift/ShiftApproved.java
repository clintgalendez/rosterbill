package io.rosterbill.timesheet.shift;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Tells other services that a shift can be billed. The JSON form is a public contract, recorded in
 * contracts/shift-approved.json: add fields if needed, but do not rename or remove them.
 *
 * @param workDate the day the shift started, where the person works
 */
record ShiftApproved(
    UUID eventId,
    UUID shiftId,
    UUID clientId,
    String staffName,
    LocalDate workDate,
    WorkedTime workedMinutes,
    Instant approvedAt) {

  static final String TOPIC = "shift-approved";

  static ShiftApproved of(Shift shift, Instant approvedAt) {
    return new ShiftApproved(
        UUID.randomUUID(),
        shift.getId(),
        shift.getAssignment().getClient().getId(),
        shift.getStaff().getFullName(),
        LocalDate.ofInstant(shift.getTime().start(), shift.getStaff().getTimeZone()),
        shift.workedTime(),
        approvedAt);
  }
}
