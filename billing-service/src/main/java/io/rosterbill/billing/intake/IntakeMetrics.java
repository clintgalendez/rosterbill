package io.rosterbill.billing.intake;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/** Counts what became of each event. Dead letters are the ones to alert on. */
@Component
class IntakeMetrics {

  private final Counter billed;
  private final Counter duplicate;
  private final Counter deadLettered;

  IntakeMetrics(MeterRegistry meters) {
    this.billed = counter(meters, "billed");
    this.duplicate = counter(meters, "duplicate");
    this.deadLettered = counter(meters, "dead-lettered");
  }

  private static Counter counter(MeterRegistry meters, String outcome) {
    return Counter.builder("rosterbill.intake.events")
        .description("Shift-approved events by outcome")
        .tag("outcome", outcome)
        .register(meters);
  }

  void billed() {
    billed.increment();
  }

  void duplicate() {
    duplicate.increment();
  }

  void deadLettered() {
    deadLettered.increment();
  }
}
