package io.rosterbill.billing.invoice;

import java.time.YearMonth;
import java.util.UUID;

/**
 * Published inside this service when a client's invoice gains a line.
 *
 * @param month the month of the invoice, which is later than the shift if that month was closed
 */
public record ShiftBilled(UUID clientId, YearMonth month) {}
