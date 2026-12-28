package io.rosterbill.billing.invoice;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Currency;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** An invoice and its total, without the lines. */
public record InvoiceSummary(
    UUID id,
    UUID clientId,
    String clientName,
    YearMonth month,
    InvoiceStatus status,
    @Nullable Instant issuedAt,
    Currency currency,
    BigDecimal total,
    long shifts) {

  /** Called by the query in {@link InvoiceRepository}. */
  public InvoiceSummary(Invoice invoice, String clientName, BigDecimal total, Long shifts) {
    this(
        invoice.getId(),
        invoice.getClientId(),
        clientName,
        YearMonth.from(invoice.getPeriod()),
        invoice.getStatus(),
        invoice.getIssuedAt(),
        invoice.getCurrency(),
        total.setScale(invoice.getCurrency().getDefaultFractionDigits()),
        shifts);
  }
}
