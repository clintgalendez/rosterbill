package io.rosterbill.timesheet;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * Starts the whole service against real containers. Every integration test uses this annotation, so
 * they all share one application context and one set of containers.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = "rosterbill.jwt.secret=test-secret-test-secret-test-secret")
@AutoConfigureMockMvc
@Import({ContainersConfiguration.class, TestData.class})
public @interface IntegrationTest {}
