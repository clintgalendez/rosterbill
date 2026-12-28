package io.rosterbill.billing.invoice;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InvoiceLineRepository extends JpaRepository<InvoiceLine, UUID> {

  boolean existsByShiftId(UUID shiftId);

  Optional<InvoiceLine> findByShiftId(UUID shiftId);
}
