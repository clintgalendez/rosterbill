package io.rosterbill.billing.invoice;

import io.rosterbill.billing.ratecard.RateCard;
import io.rosterbill.billing.ratecard.RateCardRepository;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShiftBilling {

  private final RateCardRepository rateCards;
  private final InvoiceRepository invoices;
  private final InvoiceLineRepository lines;
  private final ApplicationEventPublisher events;

  ShiftBilling(
      RateCardRepository rateCards,
      InvoiceRepository invoices,
      InvoiceLineRepository lines,
      ApplicationEventPublisher events) {
    this.rateCards = rateCards;
    this.invoices = invoices;
    this.lines = lines;
    this.events = events;
  }

  /**
   * Prices a shift and adds it to the client's invoice.
   *
   * @return false if the shift was billed before, in which case nothing changes
   */
  @Transactional
  public boolean bill(
      UUID shiftId, UUID clientId, String staffName, LocalDate workDate, WorkedMinutes worked) {
    // Two copies handled at the same moment both pass this check. The unique constraint then fails
    // one of them, and its retry ends here.
    if (lines.existsByShiftId(shiftId)) {
      return false;
    }
    RateCard rates =
        rateCards.findById(clientId).orElseThrow(() -> new MissingRateCardException(clientId));
    Invoice invoice = openInvoice(rates, YearMonth.from(workDate));
    lines.save(new InvoiceLine(invoice, shiftId, staffName, workDate, worked, rates.price(worked)));
    events.publishEvent(new ShiftBilled(clientId, YearMonth.from(invoice.getPeriod())));
    return true;
  }

  /** Finds the client's draft for the month, or for the next month that has not been issued. */
  private Invoice openInvoice(RateCard rates, YearMonth month) {
    LocalDate period = month.atDay(1);
    invoices.createDraft(
        UUID.randomUUID(), rates.getClientId(), period, rates.getCurrency().getCurrencyCode());
    Invoice invoice = invoices.lockByClientIdAndPeriod(rates.getClientId(), period).orElseThrow();
    return invoice.isDraft() ? invoice : openInvoice(rates, month.plusMonths(1));
  }
}
