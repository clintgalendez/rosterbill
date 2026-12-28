package io.rosterbill.timesheet.security;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param secret HMAC-SHA256 key shared by the services, at least as long as the hash it produces
 * @param lifetime how long a token is accepted after it is issued
 */
@Validated
@ConfigurationProperties("rosterbill.jwt")
record JwtProperties(
    @NotNull @Size(min = 32, message = "must be at least 32 characters; set JWT_SECRET")
        String secret,
    @NotNull Duration lifetime) {

  SecretKey key() {
    return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
  }

  @Override
  public String toString() {
    return "JwtProperties[lifetime=" + lifetime + "]";
  }
}
