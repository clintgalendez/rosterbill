package io.rosterbill.timesheet.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;

class JwtPropertiesTest {

  private final ApplicationContextRunner context =
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
          .withUserConfiguration(Properties.class);

  @ParameterizedTest
  @ValueSource(strings = {"", "one-character-short-of-32-bytes"})
  void startupFailsWithoutALongEnoughSecret(String secret) {
    context
        .withPropertyValues("rosterbill.jwt.lifetime=1h", "rosterbill.jwt.secret=" + secret)
        .run(started ->
            assertThat(started)
                .getFailure()
                .rootCause()
                .hasMessageContaining("must be at least 32 characters; set JWT_SECRET"));
  }

  @EnableConfigurationProperties(JwtProperties.class)
  static class Properties {}
}
