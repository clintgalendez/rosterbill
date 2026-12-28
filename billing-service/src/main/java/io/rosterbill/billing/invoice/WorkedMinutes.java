package io.rosterbill.billing.invoice;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Minutes worked in one shift, split by the rate each minute is billed at. */
@Embeddable
public record WorkedMinutes(
    @Column(name = "regular_day_minutes") int regularDay,
    @Column(name = "regular_night_minutes") int regularNight,
    @Column(name = "overtime_day_minutes") int overtimeDay,
    @Column(name = "overtime_night_minutes") int overtimeNight) {

  public WorkedMinutes {
    if (regularDay < 0 || regularNight < 0 || overtimeDay < 0 || overtimeNight < 0) {
      throw new IllegalArgumentException("Minutes cannot be negative");
    }
  }
}
