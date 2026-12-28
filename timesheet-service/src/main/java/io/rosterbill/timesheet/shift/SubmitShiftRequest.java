package io.rosterbill.timesheet.shift;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@ValidShiftTimes
record SubmitShiftRequest(
    @NotNull UUID clientId,
    @NotNull Instant start,
    @NotNull @PastOrPresent(message = "must not be in the future") Instant end,
    @Nullable Instant breakStart,
    @Nullable Instant breakEnd) {

  TimeRange time() {
    return new TimeRange(start, end);
  }

  @Nullable TimeRange unpaidBreak() {
    return breakStart == null || breakEnd == null ? null : new TimeRange(breakStart, breakEnd);
  }
}
