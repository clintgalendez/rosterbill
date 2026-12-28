package io.rosterbill.timesheet.shift;

import java.util.Locale;

public class ShiftAlreadyDecidedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  ShiftAlreadyDecidedException(ShiftStatus status) {
    super("This shift has already been " + status.name().toLowerCase(Locale.ROOT));
  }
}
