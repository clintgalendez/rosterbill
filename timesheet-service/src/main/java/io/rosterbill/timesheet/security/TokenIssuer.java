package io.rosterbill.timesheet.security;

import io.rosterbill.timesheet.staff.Role;
import java.time.Clock;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

@Component
public class TokenIssuer {

  static final String ISSUER = "rosterbill-timesheet";
  static final String ROLE_CLAIM = "role";

  private final JwtEncoder encoder;
  private final JwtProperties properties;
  private final Clock clock;

  TokenIssuer(JwtEncoder encoder, JwtProperties properties, Clock clock) {
    this.encoder = encoder;
    this.properties = properties;
    this.clock = clock;
  }

  public Jwt issue(String staffId, Role role) {
    Instant now = clock.instant();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(ISSUER)
            .subject(staffId)
            .claim(ROLE_CLAIM, role.name())
            .issuedAt(now)
            .expiresAt(now.plus(properties.lifetime()))
            .build();
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    return encoder.encode(JwtEncoderParameters.from(header, claims));
  }
}
