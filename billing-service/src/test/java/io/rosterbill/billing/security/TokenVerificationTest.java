package io.rosterbill.billing.security;

import static org.assertj.core.api.Assertions.assertThat;

import io.rosterbill.billing.IntegrationTest;
import io.rosterbill.billing.Tokens;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@IntegrationTest
class TokenVerificationTest {

  private static final String ISSUER = "rosterbill-timesheet";

  @Autowired private MockMvcTester mvc;

  @Test
  void healthIsOpenAndEverythingElseNeedsAToken() {
    assertThat(mvc.get().uri("/actuator/health")).hasStatusOk();
    assertThat(mvc.get().uri("/test/billing-only")).hasStatus(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void theRoleInTheTokenDecidesAccess() {
    assertThat(probe(Tokens.bearer("BILLING"))).hasStatusOk();
    assertThat(probe(Tokens.bearer("EMPLOYEE"))).hasStatus(HttpStatus.FORBIDDEN);
  }

  @Test
  void expiredForeignAndWronglySignedTokensAreRefused() {
    Instant now = Instant.now();
    Instant yesterday = now.minus(Duration.ofDays(1));
    String otherSecret = "other-secret-other-secret-other-secret";

    assertThat(probe("Bearer " + Tokens.token(Tokens.SECRET, ISSUER, "BILLING", yesterday)))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(probe("Bearer " + Tokens.token(Tokens.SECRET, "someone-else", "BILLING", now)))
        .hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(probe("Bearer " + Tokens.token(otherSecret, ISSUER, "BILLING", now)))
        .hasStatus(HttpStatus.UNAUTHORIZED);
  }

  private MvcTestResult probe(String authorization) {
    return mvc.get().uri("/test/billing-only").header("Authorization", authorization).exchange();
  }
}
