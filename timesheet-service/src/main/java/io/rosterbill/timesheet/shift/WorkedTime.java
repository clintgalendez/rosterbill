package io.rosterbill.timesheet.shift;

/** Minutes worked in one shift, split by the rate each minute is billed at. */
public record WorkedTime(int regularDay, int regularNight, int overtimeDay, int overtimeNight) {

  public int total() {
    return regularDay + regularNight + overtimeDay + overtimeNight;
  }
}
