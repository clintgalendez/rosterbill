package io.rosterbill.timesheet.shift;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import io.rosterbill.timesheet.IntegrationTest;
import io.rosterbill.timesheet.TestData;
import io.rosterbill.timesheet.staff.Assignment;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

@IntegrationTest
class ShiftPersistenceTest {

  private static final Instant TEN_PM = Instant.parse("2026-03-02T14:00:00Z");

  @Autowired private ShiftRepository shifts;
  @Autowired private TestData data;
  @Autowired private JdbcClient jdbc;

  @Test
  void storesAndReloadsAShiftWithItsBreak() {
    TimeRange lunch = hours(TEN_PM.plus(3, ChronoUnit.HOURS), 1);
    Shift saved = shifts.save(new Shift(data.assignment(), hours(TEN_PM, 9), lunch, TEN_PM));

    Shift reloaded = shifts.findById(saved.getId()).orElseThrow();

    assertThat(reloaded.getTime()).isEqualTo(hours(TEN_PM, 9));
    assertThat(reloaded.getUnpaidBreak()).isEqualTo(lunch);
    assertThat(reloaded.getStatus()).isEqualTo(ShiftStatus.SUBMITTED);
  }

  @Test
  void rejectsOverlappingShiftsButAllowsBackToBackOnes() {
    Assignment assignment = data.assignment();
    shifts.save(shift(assignment, TEN_PM, 8));

    assertThatExceptionOfType(DataIntegrityViolationException.class)
        .isThrownBy(() -> shifts.save(shift(assignment, TEN_PM.plus(7, ChronoUnit.HOURS), 2)))
        .withMessageContaining("shift_no_overlap");
    shifts.save(shift(assignment, TEN_PM.plus(8, ChronoUnit.HOURS), 2));
  }

  @Test
  void aRejectedShiftGivesItsSlotBack() {
    Assignment assignment = data.assignment();
    Shift wrong = shifts.save(shift(assignment, TEN_PM, 8));
    wrong.reject(assignment.getSupervisor(), "Wrong day", TEN_PM);
    shifts.save(wrong);

    Shift corrected = shifts.save(shift(assignment, TEN_PM, 8));

    assertThat(corrected.getId()).isNotNull();
  }

  @Test
  void onlyOneOfTwoConcurrentOverlappingShiftsIsStored() throws Exception {
    Assignment assignment = data.assignment();
    CyclicBarrier together = new CyclicBarrier(2);
    Callable<Boolean> submit =
        () -> {
          together.await();
          try {
            shifts.save(shift(assignment, TEN_PM, 8));
            return true;
          } catch (DataIntegrityViolationException | CannotAcquireLockException _) {
            // Each insert can end up waiting for the other, which PostgreSQL reports as a deadlock.
            return false;
          }
        };

    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      List<Future<Boolean>> results = pool.invokeAll(List.of(submit, submit));
      assertThat(List.of(results.get(0).get(), results.get(1).get()))
          .containsExactlyInAnyOrder(true, false);
    }
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "break_starts_at = starts_at | shift_break_complete",
        "break_ends_at = ends_at | shift_break_complete",
        "break_starts_at = starts_at, break_ends_at = ends_at + interval '1 minute' | shift_break_within_shift",
        "ends_at = starts_at + interval '17 hours' | shift_length",
        "status = 'APPROVED' | shift_decision_recorded",
      })
  void theDatabaseRefusesInconsistentRows(String change, String constraint) {
    Shift saved = shifts.save(shift(data.assignment(), TEN_PM, 8));

    assertThatExceptionOfType(DataIntegrityViolationException.class)
        .isThrownBy(() ->
            jdbc.sql("UPDATE shift SET " + change + " WHERE id = ?").param(saved.getId()).update())
        .withMessageContaining(constraint);
  }

  private static Shift shift(Assignment assignment, Instant start, int hours) {
    return new Shift(assignment, hours(start, hours), null, start);
  }

  private static TimeRange hours(Instant start, int hours) {
    return new TimeRange(start, start.plus(hours, ChronoUnit.HOURS));
  }
}
