package io.rosterbill.billing;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Builds the tokens that timesheet-service would issue. */
public final class Tokens {

  public static final String SECRET = "test-secret-test-secret-test-secret";

  private Tokens() {}

  public static String bearer(String role) {
    return "Bearer " + token(SECRET, "rosterbill-timesheet", role, Instant.now());
  }

  public static String token(String secret, String issuer, String role, Instant issuedAt) {
    var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(issuer)
            .subject("018f0000-0000-7000-8000-000000000001")
            .claim("role", role)
            .issuedAt(issuedAt)
            .expiresAt(issuedAt.plus(Duration.ofHours(1)))
            .build();
    return NimbusJwtEncoder.withSecretKey(key)
        .build()
        .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
        .getTokenValue();
  }
}
