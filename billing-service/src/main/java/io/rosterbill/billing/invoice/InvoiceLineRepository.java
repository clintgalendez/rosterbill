package io.rosterbill.billing.invoice;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceLineRepository extends JpaRepository<InvoiceLine, UUID> {

  List<InvoiceLine> findByInvoiceIdOrderByWorkDateAscIdAsc(UUID invoiceId);

  boolean existsByInvoiceId(UUID invoiceId);

  boolean existsByShiftId(UUID shiftId);

  Optional<InvoiceLine> findByShiftId(UUID shiftId);
}
