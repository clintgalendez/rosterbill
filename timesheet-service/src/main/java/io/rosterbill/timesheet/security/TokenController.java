package io.rosterbill.timesheet.security;

import io.rosterbill.timesheet.staff.Role;
import io.rosterbill.timesheet.staff.Staff;
import io.rosterbill.timesheet.staff.StaffRepository;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TokenController {

  private final AuthenticationManager passwords;
  private final StaffRepository staff;
  private final TokenIssuer tokens;

  TokenController(AuthenticationManager passwords, StaffRepository staff, TokenIssuer tokens) {
    this.passwords = passwords;
    this.staff = staff;
    this.tokens = tokens;
  }

  @PostMapping("/api/auth/token")
  @SecurityRequirements
  TokenResponse signIn(@Valid @RequestBody TokenRequest request) {
    Authentication signedIn =
        passwords.authenticate(
            UsernamePasswordAuthenticationToken.unauthenticated(
                request.email(), request.password()));
    Staff account = staff.findById(UUID.fromString(signedIn.getName())).orElseThrow();
    Jwt token = tokens.issue(account.getId().toString(), account.getRole());
    return new TokenResponse(token.getTokenValue(), token.getExpiresAt(), account.getRole());
  }

  @ExceptionHandler
  ProblemDetail badCredentials(BadCredentialsException e) {
    return ProblemDetail.forStatusAndDetail(
        HttpStatus.UNAUTHORIZED, "The email or password is incorrect");
  }

  record TokenRequest(@NotBlank String email, @NotBlank String password) {

    @Override
    public String toString() {
      return "TokenRequest[email=" + email + "]";
    }
  }

  record TokenResponse(String accessToken, Instant expiresAt, Role role) {}
}
