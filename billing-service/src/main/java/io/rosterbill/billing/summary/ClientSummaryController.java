package io.rosterbill.billing.summary;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ClientSummaryController {

  private final ClientSummaryService summaries;

  ClientSummaryController(ClientSummaryService summaries) {
    this.summaries = summaries;
  }

  @GetMapping("/api/clients/{clientId}/summary")
  @PreAuthorize("hasRole('BILLING')")
  ClientSummary summary(@PathVariable UUID clientId, @RequestParam @Min(2000) @Max(2100) int year) {
    return summaries.summarise(clientId, year);
  }
}
