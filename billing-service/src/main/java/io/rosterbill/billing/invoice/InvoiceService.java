package io.rosterbill.billing.invoice;

import io.rosterbill.billing.ratecard.RateCard;
import io.rosterbill.billing.ratecard.RateCardRepository;
import io.rosterbill.billing.web.ConflictException;
import io.rosterbill.billing.web.NotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class InvoiceService {

  private final InvoiceRepository invoices;
  private final InvoiceLineRepository lines;
  private final RateCardRepository rateCards;
  private final Clock clock;

  InvoiceService(
      InvoiceRepository invoices,
      InvoiceLineRepository lines,
      RateCardRepository rateCards,
      Clock clock) {
    this.invoices = invoices;
    this.lines = lines;
    this.rateCards = rateCards;
    this.clock = clock;
  }

  /** Both queries see one snapshot, so the total always matches the lines. */
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  InvoiceDetail get(UUID id) {
    InvoiceSummary summary = invoices.summariseById(id).orElseThrow(InvoiceService::notFound);
    return new InvoiceDetail(
        summary, lines.findByInvoiceIdOrderByWorkDateAscIdAsc(id).stream().map(Line::of).toList());
  }

  /** Closes an invoice for good. Shifts approved later go on the client's next invoice. */
  @Transactional
  InvoiceDetail issue(UUID id) {
    Invoice invoice = invoices.lockById(id).orElseThrow(InvoiceService::notFound);
    if (!lines.existsByInvoiceId(id)) {
      throw new ConflictException("An invoice without any shifts cannot be issued");
    }
    RateCard client = rateCards.findById(invoice.getClientId()).orElseThrow();
    invoice.issue(client.getClientName(), clock.instant());
    return get(id);
  }

  private static NotFoundException notFound() {
    return new NotFoundException("No such invoice");
  }

  record InvoiceDetail(InvoiceSummary invoice, List<Line> lines) {}

  record Line(
      UUID shiftId,
      String staffName,
      LocalDate workDate,
      WorkedMinutes workedMinutes,
      BigDecimal amount) {

    static Line of(InvoiceLine line) {
      return new Line(
          line.getShiftId(),
          line.getStaffName(),
          line.getWorkDate(),
          line.getWorked(),
          line.getAmount());
    }
  }
}
