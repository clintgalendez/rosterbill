package io.rosterbill.billing.intake;

import static java.util.Objects.requireNonNull;

import io.rosterbill.billing.invoice.WorkedMinutes;
import java.time.LocalDate;
import java.util.UUID;

/**
 * The parts of a shift-approved event that billing needs. The full contract is in
 * contracts/shift-approved.json.
 */
record ShiftApproved(
    UUID eventId,
    UUID shiftId,
    UUID clientId,
    String staffName,
    LocalDate workDate,
    WorkedMinutes workedMinutes) {

  static final String TOPIC = "shift-approved";

  ShiftApproved {
    requireNonNull(eventId, "eventId");
    requireNonNull(shiftId, "shiftId");
    requireNonNull(clientId, "clientId");
    requireNonNull(staffName, "staffName");
    requireNonNull(workDate, "workDate");
    requireNonNull(workedMinutes, "workedMinutes");
  }
}
