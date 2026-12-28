package io.rosterbill.billing.invoice;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

  /** Does nothing if the client already has an invoice for the period. */
  @Modifying
  @Query(
      nativeQuery = true,
      value =
          """
          INSERT INTO invoice (id, client_id, period, currency, status)
          VALUES (:id, :clientId, :period, :currency, 'DRAFT')
          ON CONFLICT (client_id, period) DO NOTHING
          """)
  void createDraft(UUID id, UUID clientId, LocalDate period, String currency);

  /** Adding a line and issuing both take this lock, so an issued invoice cannot gain a line. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select i from Invoice i where i.clientId = :clientId and i.period = :period")
  Optional<Invoice> lockByClientIdAndPeriod(UUID clientId, LocalDate period);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select i from Invoice i where i.id = :id")
  Optional<Invoice> lockById(UUID id);

  @Query(
      """
      select new io.rosterbill.billing.invoice.InvoiceSummary(
          i, coalesce(i.clientName, r.clientName), coalesce(sum(l.amount), 0), count(l))
      from Invoice i
      join RateCard r on r.clientId = i.clientId
      left join InvoiceLine l on l.invoice = i
      where (:clientId is null or i.clientId = :clientId)
        and (:status is null or i.status = :status)
      group by i, r.clientName
      """)
  Slice<InvoiceSummary> summarise(
      @Nullable UUID clientId, @Nullable InvoiceStatus status, Pageable page);

  @Query(
      """
      select new io.rosterbill.billing.invoice.InvoiceSummary(
          i, coalesce(i.clientName, r.clientName), coalesce(sum(l.amount), 0), count(l))
      from Invoice i
      join RateCard r on r.clientId = i.clientId
      left join InvoiceLine l on l.invoice = i
      where i.id = :id
      group by i, r.clientName
      """)
  Optional<InvoiceSummary> summariseById(UUID id);
}
