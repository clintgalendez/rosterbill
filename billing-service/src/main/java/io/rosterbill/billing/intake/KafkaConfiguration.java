package io.rosterbill.billing.intake;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.RecordInterceptor;
import org.springframework.kafka.support.converter.RecordMessageConverter;
import org.springframework.kafka.support.converter.StringJacksonJsonMessageConverter;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.backoff.ExponentialBackOff;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class KafkaConfiguration {

  private static final Logger log = LoggerFactory.getLogger(KafkaConfiguration.class);
  static final String DEAD_LETTER_TOPIC = ShiftApproved.TOPIC + "-dlt";
  private static final int PARTITIONS = 3;

  @Bean
  NewTopic shiftApprovedTopic() {
    return TopicBuilder.name(ShiftApproved.TOPIC).partitions(PARTITIONS).build();
  }

  /** Records keep their partition number, so this needs as many partitions as the source topic. */
  @Bean
  NewTopic deadLetterTopic() {
    return TopicBuilder.name(DEAD_LETTER_TOPIC).partitions(PARTITIONS).build();
  }

  /** Refuses events with a missing or null field, which would otherwise be read as 0 or null. */
  @Bean
  RecordMessageConverter jsonMessages(JsonMapper json) {
    return new StringJacksonJsonMessageConverter(
        json.rebuild()
            .enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_CREATOR_PROPERTIES)
            .build());
  }

  /**
   * Malformed events go straight to the dead-letter topic, and other failures go there after two
   * retries. While the database is away nothing could succeed, so those retries never give up:
   * otherwise a short outage would empty the topic into the dead letters.
   */
  @Bean
  DefaultErrorHandler errorHandler(
      KafkaTemplate<Object, Object> kafka,
      IntakeMetrics metrics,
      @Value("${rosterbill.intake.retry-interval}") Duration retryInterval) {
    DeadLetterPublishingRecoverer deadLetters = new DeadLetterPublishingRecoverer(kafka);
    DefaultErrorHandler handler =
        new DefaultErrorHandler(
            (message, failure) -> {
              deadLetters.accept(message, failure);
              metrics.deadLettered();
              log.error("Moved an event to {}", DEAD_LETTER_TOPIC, failure);
            },
            new FixedBackOff(retryInterval.toMillis(), 2));
    ExponentialBackOff untilDatabaseReturns = new ExponentialBackOff(retryInterval.toMillis(), 2);
    untilDatabaseReturns.setMaxInterval(30_000);
    handler.setBackOffFunction(
        (_, failure) -> isDatabaseUnavailable(failure) ? untilDatabaseReturns : null);
    return handler;
  }

  /**
   * Puts the event ID on every log line about a message, including those from the error handler.
   */
  @Bean
  RecordInterceptor<Object, Object> eventIdInLogs() {
    return new RecordInterceptor<>() {
      @Override
      public ConsumerRecord<Object, Object> intercept(
          ConsumerRecord<Object, Object> message, Consumer<Object, Object> consumer) {
        Header eventId = message.headers().lastHeader("eventId");
        if (eventId != null) {
          MDC.put("eventId", new String(eventId.value(), StandardCharsets.UTF_8));
        }
        return message;
      }

      @Override
      public void afterRecord(
          ConsumerRecord<Object, Object> message, Consumer<Object, Object> consumer) {
        MDC.remove("eventId");
      }
    };
  }

  private static boolean isDatabaseUnavailable(Throwable failure) {
    for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
      if (cause instanceof CannotCreateTransactionException
          || cause instanceof DataAccessResourceFailureException
          || cause instanceof TransientDataAccessException) {
        return true;
      }
    }
    return false;
  }
}
