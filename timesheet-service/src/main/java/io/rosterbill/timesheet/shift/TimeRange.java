package io.rosterbill.timesheet.shift;

import jakarta.persistence.Embeddable;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** A non-empty span of time, start inclusive and end exclusive, in whole minutes. */
@Embeddable
public record TimeRange(Instant start, Instant end) {

  public TimeRange {
    if (!end.isAfter(start)) {
      throw new IllegalArgumentException("A time range must end after it starts");
    }
    if (!isWholeMinute(start) || !isWholeMinute(end)) {
      throw new IllegalArgumentException("A time range must start and end on a whole minute");
    }
  }

  boolean contains(TimeRange other) {
    return !other.start.isBefore(start) && !other.end.isAfter(end);
  }

  private static boolean isWholeMinute(Instant instant) {
    return instant.equals(instant.truncatedTo(ChronoUnit.MINUTES));
  }
}
