package io.rosterbill.timesheet.shift;

import static org.springframework.data.domain.Sort.Direction.DESC;

import io.rosterbill.timesheet.outbox.Outbox;
import io.rosterbill.timesheet.staff.Assignment;
import io.rosterbill.timesheet.staff.AssignmentRepository;
import io.rosterbill.timesheet.staff.Staff;
import io.rosterbill.timesheet.staff.StaffRepository;
import io.rosterbill.timesheet.web.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class ShiftService {

  private static final Logger log = LoggerFactory.getLogger(ShiftService.class);
  private static final Sort NEWEST_FIRST = Sort.by(DESC, "time.start", "id");

  private final ShiftRepository shifts;
  private final AssignmentRepository assignments;
  private final StaffRepository staff;
  private final Outbox outbox;
  private final Clock clock;

  ShiftService(
      ShiftRepository shifts,
      AssignmentRepository assignments,
      StaffRepository staff,
      Outbox outbox,
      Clock clock) {
    this.shifts = shifts;
    this.assignments = assignments;
    this.staff = staff;
    this.outbox = outbox;
    this.clock = clock;
  }

  @Transactional
  ShiftResponse submit(UUID staffId, SubmitShiftRequest request) {
    // Without this lock, two overlapping inserts can each wait for the other and deadlock.
    if (staff.lockById(staffId).isEmpty()) {
      throw new NotFoundException("No such staff member");
    }
    Assignment assignment =
        assignments
            .findByStaffIdAndClientId(staffId, request.clientId())
            .orElseThrow(() -> new NotFoundException("You are not assigned to this client"));
    Shift shift = new Shift(assignment, request.time(), request.unpaidBreak(), clock.instant());
    try {
      return ShiftResponse.of(shifts.saveAndFlush(shift));
    } catch (DataIntegrityViolationException e) {
      // Hibernate does not extract constraint names from exclusion violations.
      if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("shift_no_overlap")) {
        throw new OverlappingShiftException(e);
      }
      throw e;
    }
  }

  @Transactional
  ShiftResponse approve(UUID supervisorId, UUID shiftId) {
    Shift shift = supervised(supervisorId, shiftId);
    Instant now = clock.instant();
    shift.approve(supervisor(supervisorId), now);
    ShiftApproved event = ShiftApproved.of(shift, now);
    // Keyed by client, so consumers do not work on one client's invoice in parallel. Events can
    // still arrive out of order, because relay instances do not wait for each other.
    outbox.add(event.eventId(), ShiftApproved.TOPIC, event.clientId().toString(), event);
    try (var _ = MDC.putCloseable("eventId", event.eventId().toString())) {
      log.info("Shift {} approved by {}", shiftId, supervisorId);
    }
    return ShiftResponse.of(shift);
  }

  @Transactional
  ShiftResponse reject(UUID supervisorId, UUID shiftId, String reason) {
    Shift shift = supervised(supervisorId, shiftId);
    shift.reject(supervisor(supervisorId), reason, clock.instant());
    return ShiftResponse.of(shift);
  }

  @Transactional(readOnly = true)
  ShiftPage workedBy(
      UUID staffId, @Nullable ShiftStatus status, @Nullable String cursor, int limit) {
    return page(ShiftSpecifications.workedBy(staffId), status, cursor, limit);
  }

  @Transactional(readOnly = true)
  ShiftPage supervisedBy(
      UUID supervisorId, @Nullable ShiftStatus status, @Nullable String cursor, int limit) {
    return page(ShiftSpecifications.supervisedBy(supervisorId), status, cursor, limit);
  }

  private ShiftPage page(
      Specification<Shift> scope,
      @Nullable ShiftStatus status,
      @Nullable String cursor,
      int limit) {
    Specification<Shift> filter = scope;
    if (status != null) {
      filter = filter.and(ShiftSpecifications.withStatus(status));
    }
    if (cursor != null) {
      filter = filter.and(ShiftSpecifications.olderThan(ShiftCursor.decode(cursor)));
    }
    // One extra row shows whether there is another page.
    List<Shift> found =
        shifts.findBy(
            filter,
            query ->
                query
                    .sortBy(NEWEST_FIRST)
                    .limit(limit + 1)
                    .project("staff", "assignment.client")
                    .all());
    List<Shift> page = found.subList(0, Math.min(limit, found.size()));
    return new ShiftPage(
        page.stream().map(ShiftResponse::of).toList(),
        found.size() > limit ? ShiftCursor.after(page.getLast()).encode() : null);
  }

  /** A shift under another supervisor is reported as missing, so its existence stays private. */
  private Shift supervised(UUID supervisorId, UUID shiftId) {
    return shifts
        .findSupervised(shiftId, supervisorId)
        .orElseThrow(() -> new NotFoundException("No such shift among those you supervise"));
  }

  private Staff supervisor(UUID supervisorId) {
    return staff.getReferenceById(supervisorId);
  }
}
