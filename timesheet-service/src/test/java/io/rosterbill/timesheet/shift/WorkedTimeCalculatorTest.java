package io.rosterbill.timesheet.shift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class WorkedTimeCalculatorTest {

  private static final ZoneId MANILA = ZoneId.of("Asia/Manila");
  private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");

  @ParameterizedTest(name = "{0} to {1}")
  @CsvSource({
    // start, end, regular day, regular night, overtime day, overtime night
    "2026-03-02T09:00, 2026-03-02T17:00, 480,   0,   0,   0",
    "2026-03-02T22:00, 2026-03-03T06:00,   0, 480,   0,   0",
    "2026-03-02T21:00, 2026-03-03T05:00,  60, 420,   0,   0",
    "2026-03-02T23:30, 2026-03-03T07:30,  90, 390,   0,   0",
    "2026-03-02T08:00, 2026-03-02T18:00, 480,   0, 120,   0",
    "2026-03-02T20:00, 2026-03-03T07:00, 120, 360,  60, 120",
    "2026-03-02T12:00, 2026-03-02T23:00, 480,   0, 120,  60",
    "2026-03-02T21:59, 2026-03-02T22:01,   1,   1,   0,   0",
    "2026-03-02T05:59, 2026-03-02T06:01,   1,   1,   0,   0",
  })
  void splitsAtNightBoundariesAndTheOvertimeThreshold(
      LocalDateTime start, LocalDateTime end, int day, int night, int otDay, int otNight) {
    assertThat(WorkedTimeCalculator.split(range(start, end, MANILA), null, MANILA))
        .isEqualTo(new WorkedTime(day, night, otDay, otNight));
  }

  @Test
  void breakIsUnpaidAndDelaysOvertime() {
    TimeRange shift = range("2026-03-02T21:00", "2026-03-03T07:00", MANILA);
    TimeRange lunch = range("2026-03-03T01:00", "2026-03-03T02:00", MANILA);

    // Without the break, overtime would start at 05:00. The unpaid hour moves it to 06:00.
    assertThat(WorkedTimeCalculator.split(shift, lunch, MANILA))
        .isEqualTo(new WorkedTime(60, 420, 60, 0));
  }

  @Test
  void breakMayTouchEitherEndOfTheShift() {
    TimeRange shift = range("2026-03-02T09:00", "2026-03-02T12:00", MANILA);

    assertThat(
            WorkedTimeCalculator.split(
                shift, range("2026-03-02T09:00", "2026-03-02T10:00", MANILA), MANILA))
        .isEqualTo(new WorkedTime(120, 0, 0, 0));
    assertThat(
            WorkedTimeCalculator.split(
                shift, range("2026-03-02T11:00", "2026-03-02T12:00", MANILA), MANILA))
        .isEqualTo(new WorkedTime(120, 0, 0, 0));
    assertThat(WorkedTimeCalculator.split(shift, shift, MANILA).total()).isZero();
  }

  @Test
  void clocksGoingForwardShortenTheNight() {
    // 22:00 to 06:00 on the wall, but 02:00 to 03:00 never happened.
    TimeRange shift = range("2026-03-07T22:00", "2026-03-08T06:00", NEW_YORK);

    assertThat(WorkedTimeCalculator.split(shift, null, NEW_YORK))
        .isEqualTo(new WorkedTime(0, 420, 0, 0));
  }

  @Test
  void clocksGoingBackLengthenTheNightIntoOvertime() {
    // 01:00 to 02:00 happened twice, so the ninth hour is overtime.
    TimeRange shift = range("2026-10-31T22:00", "2026-11-01T06:00", NEW_YORK);

    assertThat(WorkedTimeCalculator.split(shift, null, NEW_YORK))
        .isEqualTo(new WorkedTime(0, 480, 0, 60));
  }

  @Test
  void nightDependsOnWhereThePersonWorks() {
    TimeRange shift = range("2026-03-02T22:00", "2026-03-03T06:00", MANILA);

    assertThat(WorkedTimeCalculator.split(shift, null, MANILA).regularNight()).isEqualTo(480);
    assertThat(WorkedTimeCalculator.split(shift, null, NEW_YORK).regularNight()).isZero();
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 59, 481, 600, 959, 1440, 2000})
  void bucketsAlwaysAddUpToTheTimeWorked(int minutes) {
    Instant midnight = Instant.parse("2026-03-07T00:00:00Z");
    for (int offset = 0; offset < 1440; offset += 37) {
      Instant start = midnight.plus(Duration.ofMinutes(offset));
      TimeRange shift = new TimeRange(start, start.plus(Duration.ofMinutes(minutes)));

      WorkedTime worked = WorkedTimeCalculator.split(shift, null, NEW_YORK);

      assertThat(worked.total()).isEqualTo(minutes);
      assertThat(worked.regularDay() + worked.regularNight()).isEqualTo(Math.min(minutes, 480));
    }
  }

  @Test
  void rejectsABreakOutsideTheShift() {
    TimeRange shift = range("2026-03-02T09:00", "2026-03-02T17:00", MANILA);
    TimeRange late = range("2026-03-02T16:30", "2026-03-02T17:30", MANILA);

    assertThatIllegalArgumentException()
        .isThrownBy(() -> WorkedTimeCalculator.split(shift, late, MANILA));
  }

  @Test
  void rejectsEmptyReversedAndSubMinuteRanges() {
    Instant noon = Instant.parse("2026-03-02T12:00:00Z");

    assertThatIllegalArgumentException().isThrownBy(() -> new TimeRange(noon, noon));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new TimeRange(noon, noon.minusSeconds(60)));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new TimeRange(noon, noon.plusSeconds(90)));
  }

  private static TimeRange range(String start, String end, ZoneId zone) {
    return range(LocalDateTime.parse(start), LocalDateTime.parse(end), zone);
  }

  private static TimeRange range(LocalDateTime start, LocalDateTime end, ZoneId zone) {
    return new TimeRange(start.atZone(zone).toInstant(), end.atZone(zone).toInstant());
  }
}
