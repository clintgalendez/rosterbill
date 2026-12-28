package io.rosterbill.timesheet.shift;

public class OverlappingShiftException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  OverlappingShiftException(Throwable cause) {
    super("This overlaps another shift you have already submitted", cause);
  }
}
