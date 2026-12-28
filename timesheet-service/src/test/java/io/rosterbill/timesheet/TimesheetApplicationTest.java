package io.rosterbill.timesheet;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
class TimesheetApplicationTest {

  @Autowired private MockMvcTester mvc;

  @Test
  void startsAndReportsHealthy() {
    assertThat(mvc.get().uri("/actuator/health")).hasStatusOk();
  }
}
