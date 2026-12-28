package io.rosterbill.timesheet.shift;

public class InvalidCursorException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  InvalidCursorException(Throwable cause) {
    super("The cursor is not one this service issued", cause);
  }
}
