package io.rosterbill.billing.invoice;

import io.rosterbill.billing.invoice.InvoiceService.InvoiceDetail;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/invoices")
@PreAuthorize("hasRole('BILLING')")
class InvoiceController {

  private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "period", "id");

  private final InvoiceService invoices;
  private final InvoiceRepository repository;

  InvoiceController(InvoiceService invoices, InvoiceRepository repository) {
    this.invoices = invoices;
    this.repository = repository;
  }

  @GetMapping
  InvoicePage list(
      @RequestParam(required = false) @Nullable UUID clientId,
      @RequestParam(required = false) @Nullable InvoiceStatus status,
      @RequestParam(defaultValue = "0") @Min(0) int page,
      @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
    Slice<InvoiceSummary> found =
        repository.summarise(clientId, status, PageRequest.of(page, size, NEWEST_FIRST));
    return new InvoicePage(found.getContent(), found.hasNext());
  }

  @GetMapping("/{id}")
  InvoiceDetail get(@PathVariable UUID id) {
    return invoices.get(id);
  }

  @PostMapping("/{id}/issue")
  InvoiceDetail issue(@PathVariable UUID id) {
    return invoices.issue(id);
  }

  record InvoicePage(List<InvoiceSummary> items, boolean hasNext) {}
}
