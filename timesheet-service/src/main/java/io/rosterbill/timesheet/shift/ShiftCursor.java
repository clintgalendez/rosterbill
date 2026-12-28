package io.rosterbill.timesheet.shift;

import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/** Marks the last shift on a page, so the next page can start right after it. */
record ShiftCursor(Instant start, UUID id) {

  static ShiftCursor after(Shift shift) {
    return new ShiftCursor(shift.getTime().start(), shift.getId());
  }

  String encode() {
    String text = start.getEpochSecond() + "_" + id;
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(text.getBytes(StandardCharsets.UTF_8));
  }

  static ShiftCursor decode(String encoded) {
    try {
      String text = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
      int separator = text.indexOf('_');
      return new ShiftCursor(
          Instant.ofEpochSecond(Long.parseLong(text.substring(0, separator))),
          UUID.fromString(text.substring(separator + 1)));
    } catch (IllegalArgumentException | IndexOutOfBoundsException | DateTimeException e) {
      throw new InvalidCursorException(e);
    }
  }
}
