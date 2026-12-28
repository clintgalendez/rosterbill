package io.rosterbill.billing.invoice;

import io.rosterbill.billing.web.ConflictException;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Currency;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * One client's bill for one month. Drafts are created by {@link InvoiceRepository#createDraft},
 * because two shifts can open the same month at the same time.
 */
@Entity
public class Invoice {

  @Id private UUID id;
  private UUID clientId;
  private LocalDate period;
  private Currency currency;

  @Enumerated(EnumType.STRING)
  private InvoiceStatus status;

  private @Nullable Instant issuedAt;
  private @Nullable String clientName;

  protected Invoice() {}

  /** Fixes the client's name along with the lines, so nothing on the invoice can change later. */
  public void issue(String clientName, Instant at) {
    if (status != InvoiceStatus.DRAFT) {
      throw new ConflictException("This invoice has already been issued");
    }
    this.status = InvoiceStatus.ISSUED;
    this.issuedAt = at;
    this.clientName = clientName;
  }

  boolean isDraft() {
    return status == InvoiceStatus.DRAFT;
  }

  public UUID getId() {
    return id;
  }

  public UUID getClientId() {
    return clientId;
  }

  public LocalDate getPeriod() {
    return period;
  }

  public Currency getCurrency() {
    return currency;
  }

  public InvoiceStatus getStatus() {
    return status;
  }

  public @Nullable Instant getIssuedAt() {
    return issuedAt;
  }

  /** The name the invoice was issued under, or null for a draft. */
  public @Nullable String getClientName() {
    return clientName;
  }
}
