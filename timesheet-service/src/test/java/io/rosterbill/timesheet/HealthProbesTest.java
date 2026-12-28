package io.rosterbill.timesheet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.postgresql.PostgreSQLContainer;

@IntegrationTest
class HealthProbesTest {

  private static final String LIVENESS = "/actuator/health/liveness";
  private static final String READINESS = "/actuator/health/readiness";

  @Autowired private MockMvcTester mvc;
  @Autowired private PostgreSQLContainer postgres;

  @Test
  void losingTheDatabaseStopsTrafficWithoutRestartingTheService() {
    assertThat(mvc.get().uri(READINESS)).hasStatusOk();

    var docker = postgres.getDockerClient();
    docker.pauseContainerCmd(postgres.getContainerId()).exec();
    try {
      assertThat(mvc.get().uri(READINESS)).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
      assertThat(mvc.get().uri(LIVENESS)).hasStatusOk();
    } finally {
      docker.unpauseContainerCmd(postgres.getContainerId()).exec();
    }

    await()
        .atMost(Duration.ofSeconds(20))
        .untilAsserted(() -> assertThat(mvc.get().uri(READINESS)).hasStatusOk());
  }
}
