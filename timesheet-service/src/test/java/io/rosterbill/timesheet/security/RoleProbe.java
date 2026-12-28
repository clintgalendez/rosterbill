package io.rosterbill.timesheet.security;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** A test-only endpoint for checking how roles in a token are enforced. */
@RestController
class RoleProbe {

  @GetMapping("/test/billing-only")
  @PreAuthorize("hasRole('BILLING')")
  String billingOnly() {
    return "ok";
  }
}
