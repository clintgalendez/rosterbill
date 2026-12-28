package io.rosterbill.timesheet.shift;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jspecify.annotations.Nullable;

/** Checks how the times in a request relate to each other, naming the field at fault. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidShiftTimes.Validator.class)
@interface ValidShiftTimes {

  String message() default "has inconsistent times";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};

  class Validator implements ConstraintValidator<ValidShiftTimes, SubmitShiftRequest> {

    /** The database enforces the same limit in the shift_length constraint. */
    private static final Duration LONGEST_SHIFT = Duration.ofHours(16);

    @Override
    public boolean isValid(SubmitShiftRequest shift, ConstraintValidatorContext context) {
      context.disableDefaultConstraintViolation();
      Checks checks = new Checks(context);
      Instant start = shift.start();
      Instant end = shift.end();
      Instant breakStart = shift.breakStart();
      Instant breakEnd = shift.breakEnd();

      checks.wholeMinute("start", start);
      checks.wholeMinute("end", end);
      checks.wholeMinute("breakStart", breakStart);
      checks.wholeMinute("breakEnd", breakEnd);

      if (start != null && end != null) {
        checks.require(end.isAfter(start), "end", "must be after start");
        checks.require(
            Duration.between(start, end).compareTo(LONGEST_SHIFT) <= 0,
            "end",
            "must be at most 16 hours after start");
      }
      if (breakStart == null || breakEnd == null) {
        checks.require(
            breakStart == null && breakEnd == null,
            "breakEnd",
            "must be given together with breakStart");
      } else {
        checks.require(breakEnd.isAfter(breakStart), "breakEnd", "must be after breakStart");
        checks.require(
            start == null || !breakStart.isBefore(start), "breakStart", "must be within the shift");
        checks.require(
            end == null || !breakEnd.isAfter(end), "breakEnd", "must be within the shift");
      }
      return checks.passed;
    }

    private static final class Checks {

      private final ConstraintValidatorContext context;
      private boolean passed = true;

      Checks(ConstraintValidatorContext context) {
        this.context = context;
      }

      void wholeMinute(String field, @Nullable Instant value) {
        require(
            value == null || value.equals(value.truncatedTo(ChronoUnit.MINUTES)),
            field,
            "must be a whole minute");
      }

      void require(boolean condition, String field, String message) {
        if (!condition) {
          passed = false;
          context
              .buildConstraintViolationWithTemplate(message)
              .addPropertyNode(field)
              .addConstraintViolation();
        }
      }
    }
  }
}
