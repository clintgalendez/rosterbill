package io.rosterbill.billing.intake;

import io.rosterbill.billing.invoice.ShiftBilling;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class ShiftApprovedListener {

  private static final Logger log = LoggerFactory.getLogger(ShiftApprovedListener.class);

  private final ShiftBilling billing;

  ShiftApprovedListener(ShiftBilling billing) {
    this.billing = billing;
  }

  @KafkaListener(topics = ShiftApproved.TOPIC)
  void onShiftApproved(ShiftApproved event) {
    boolean billed =
        billing.bill(
            event.shiftId(),
            event.clientId(),
            event.staffName(),
            event.workDate(),
            event.workedMinutes());
    log.info(
        billed ? "Billed shift {}" : "Ignored shift {}, which is already billed", event.shiftId());
  }
}
