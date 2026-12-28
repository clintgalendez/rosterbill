package io.rosterbill.timesheet.shift;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Splits a shift into day, night and overtime minutes.
 *
 * <p>Night is judged by the clock on the wall where the person works. Durations are elapsed time,
 * so a shift that spans a daylight-saving change counts the hours that were really worked.
 */
public final class WorkedTimeCalculator {

  private static final LocalTime NIGHT_START = LocalTime.of(22, 0);
  private static final LocalTime NIGHT_END = LocalTime.of(6, 0);
  private static final int REGULAR_MINUTES = 8 * 60;

  private WorkedTimeCalculator() {}

  public static WorkedTime split(TimeRange shift, @Nullable TimeRange unpaidBreak, ZoneId zone) {
    int regularDay = 0;
    int regularNight = 0;
    int overtimeDay = 0;
    int overtimeNight = 0;

    for (TimeRange stretch : withoutBreak(shift, unpaidBreak)) {
      Instant cursor = stretch.start();
      while (cursor.isBefore(stretch.end())) {
        ZonedDateTime local = cursor.atZone(zone);
        boolean night = isNight(local.toLocalTime());
        int regularLeft = REGULAR_MINUTES - regularDay - regularNight;

        Instant segmentEnd = earlier(stretch.end(), nextRateChange(local, night));
        if (regularLeft > 0) {
          segmentEnd = earlier(segmentEnd, cursor.plus(regularLeft, ChronoUnit.MINUTES));
        }

        int minutes = (int) ChronoUnit.MINUTES.between(cursor, segmentEnd);
        if (regularLeft > 0) {
          regularDay += night ? 0 : minutes;
          regularNight += night ? minutes : 0;
        } else {
          overtimeDay += night ? 0 : minutes;
          overtimeNight += night ? minutes : 0;
        }
        cursor = segmentEnd;
      }
    }
    return new WorkedTime(regularDay, regularNight, overtimeDay, overtimeNight);
  }

  private static List<TimeRange> withoutBreak(TimeRange shift, @Nullable TimeRange unpaidBreak) {
    if (unpaidBreak == null) {
      return List.of(shift);
    }
    if (!shift.contains(unpaidBreak)) {
      throw new IllegalArgumentException("The break must fall within the shift");
    }
    List<TimeRange> stretches = new ArrayList<>(2);
    if (shift.start().isBefore(unpaidBreak.start())) {
      stretches.add(new TimeRange(shift.start(), unpaidBreak.start()));
    }
    if (unpaidBreak.end().isBefore(shift.end())) {
      stretches.add(new TimeRange(unpaidBreak.end(), shift.end()));
    }
    return List.copyOf(stretches);
  }

  private static boolean isNight(LocalTime time) {
    return time.isBefore(NIGHT_END) || !time.isBefore(NIGHT_START);
  }

  private static Instant nextRateChange(ZonedDateTime local, boolean night) {
    LocalDate date = local.toLocalDate();
    if (!night) {
      return date.atTime(NIGHT_START).atZone(local.getZone()).toInstant();
    }
    LocalDate morning = local.toLocalTime().isBefore(NIGHT_END) ? date : date.plusDays(1);
    return morning.atTime(NIGHT_END).atZone(local.getZone()).toInstant();
  }

  private static Instant earlier(Instant a, Instant b) {
    return a.isBefore(b) ? a : b;
  }
}
