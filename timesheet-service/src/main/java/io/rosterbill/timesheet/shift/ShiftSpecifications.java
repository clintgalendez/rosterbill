package io.rosterbill.timesheet.shift;

import jakarta.persistence.criteria.Path;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

final class ShiftSpecifications {

  private ShiftSpecifications() {}

  static Specification<Shift> workedBy(UUID staffId) {
    return (shift, _, where) -> where.equal(shift.get("staff").get("id"), staffId);
  }

  static Specification<Shift> supervisedBy(UUID supervisorId) {
    return (shift, _, where) ->
        where.equal(shift.get("assignment").get("supervisor").get("id"), supervisorId);
  }

  static Specification<Shift> withStatus(ShiftStatus status) {
    return (shift, _, where) -> where.equal(shift.get("status"), status);
  }

  /** Continues a newest-first listing after the cursor. */
  static Specification<Shift> olderThan(ShiftCursor cursor) {
    return (shift, _, where) -> {
      Path<Instant> start = shift.get("time").get("start");
      Path<UUID> id = shift.get("id");
      // The first condition is implied by the second, but an index can seek on it.
      return where.and(
          where.lessThanOrEqualTo(start, cursor.start()),
          where.or(where.lessThan(start, cursor.start()), where.lessThan(id, cursor.id())));
    };
  }
}
