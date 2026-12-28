package io.rosterbill.timesheet.security;

import static org.assertj.core.api.Assertions.assertThat;

import io.rosterbill.timesheet.IntegrationTest;
import io.rosterbill.timesheet.TestData;
import io.rosterbill.timesheet.staff.Role;
import io.rosterbill.timesheet.staff.Staff;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@IntegrationTest
class AuthenticationTest {

  @Autowired private MockMvcTester mvc;
  @Autowired private TestData data;
  @Autowired private TokenIssuer tokens;
  @Autowired private JwtEncoder encoder;
  @Autowired private JwtDecoder decoder;

  @Test
  void aCorrectPasswordReturnsATokenForThatPerson() {
    Staff supervisor = data.staff(Role.SUPERVISOR);

    MvcTestResult result = signIn(supervisor.getEmail().toUpperCase(Locale.ROOT), "pw");

    assertThat(result).hasStatusOk();
    assertThat(result)
        .bodyJson()
        .extractingPath("$.accessToken")
        .asString()
        .satisfies(token -> {
          assertThat(decoder.decode(token).getSubject()).isEqualTo(supervisor.getId().toString());
          assertThat(decoder.decode(token).getClaimAsString("role")).isEqualTo("SUPERVISOR");
        });
  }

  @Test
  void aWrongPasswordAndAnUnknownEmailLookTheSame() throws Exception {
    MvcTestResult wrongPassword = signIn(data.staff(Role.EMPLOYEE).getEmail(), "nope");
    MvcTestResult unknownEmail = signIn("nobody@example.com", "nope");

    assertThat(wrongPassword).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(unknownEmail).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(unknownEmail.getResponse().getContentAsString())
        .isEqualTo(wrongPassword.getResponse().getContentAsString());
  }

  @Test
  void requestsWithoutAUsableTokenAreRefused() {
    String valid = tokens.issue(UUID.randomUUID().toString(), Role.EMPLOYEE).getTokenValue();
    Clock yesterday = Clock.offset(Clock.systemUTC(), Duration.ofDays(-1));
    String expired =
        new TokenIssuer(encoder, new JwtProperties("unused", Duration.ofHours(1)), yesterday)
            .issue(UUID.randomUUID().toString(), Role.EMPLOYEE)
            .getTokenValue();
    String tampered = valid.substring(0, valid.lastIndexOf('.') + 1) + "AAAA";

    assertThat(mvc.get().uri("/api/shifts")).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(probe(expired)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(probe(tampered)).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(probe(valid)).hasStatusOk();
  }

  @Test
  void theWrongRoleIsForbidden() {
    assertThat(probe(tokens.issue(UUID.randomUUID().toString(), Role.BILLING).getTokenValue()))
        .hasStatus(HttpStatus.FORBIDDEN);
  }

  private MvcTestResult signIn(String email, String password) {
    return mvc.post()
        .uri("/api/auth/token")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password))
        .exchange();
  }

  private MvcTestResult probe(String token) {
    return mvc.get().uri("/api/shifts").header("Authorization", "Bearer " + token).exchange();
  }
}
