package io.rosterbill.timesheet.shift;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shifts")
class ShiftController {

  private final ShiftService shifts;

  ShiftController(ShiftService shifts) {
    this.shifts = shifts;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize("hasRole('EMPLOYEE')")
  ShiftResponse submit(
      @AuthenticationPrincipal Jwt user, @Valid @RequestBody SubmitShiftRequest request) {
    return shifts.submit(id(user), request);
  }

  /** Newest first. Staff get their own shifts and supervisors get the ones they supervise. */
  @GetMapping
  @PreAuthorize("hasAnyRole('EMPLOYEE', 'SUPERVISOR')")
  ShiftPage list(
      @AuthenticationPrincipal Jwt user,
      @RequestParam(required = false) @Nullable ShiftStatus status,
      @RequestParam(required = false) @Nullable String cursor,
      @RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit) {
    return "SUPERVISOR".equals(user.getClaimAsString("role"))
        ? shifts.supervisedBy(id(user), status, cursor, limit)
        : shifts.workedBy(id(user), status, cursor, limit);
  }

  @PostMapping("/{shiftId}/approve")
  @PreAuthorize("hasRole('SUPERVISOR')")
  ShiftResponse approve(@AuthenticationPrincipal Jwt user, @PathVariable UUID shiftId) {
    return shifts.approve(id(user), shiftId);
  }

  @PostMapping("/{shiftId}/reject")
  @PreAuthorize("hasRole('SUPERVISOR')")
  ShiftResponse reject(
      @AuthenticationPrincipal Jwt user,
      @PathVariable UUID shiftId,
      @Valid @RequestBody RejectRequest request) {
    return shifts.reject(id(user), shiftId, request.reason());
  }

  private static UUID id(Jwt user) {
    return UUID.fromString(user.getSubject());
  }

  record RejectRequest(@NotBlank @Size(max = 500) String reason) {}
}
