package io.rosterbill.billing.summary;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/** What a client was billed in each month of a year. Months without an invoice are left out. */
record ClientSummary(UUID clientId, int year, String currency, List<Month> months) {

  record Month(YearMonth month, long shifts, long minutes, BigDecimal amount) {}
}
