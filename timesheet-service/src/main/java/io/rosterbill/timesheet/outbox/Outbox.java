package io.rosterbill.timesheet.outbox;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Records events to publish, as part of the transaction that causes them. */
@Component
public class Outbox {

  private final JdbcClient jdbc;
  private final JsonMapper json;

  Outbox(JdbcClient jdbc, JsonMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  /** Fails when there is no transaction, because the event could then outlive a failed change. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void add(UUID eventId, String topic, String key, Object event) {
    jdbc.sql(
            """
            INSERT INTO outbox_event (id, topic, message_key, payload)
            VALUES (:id, :topic, :key, :payload::jsonb)
            """)
        .param("id", eventId)
        .param("topic", topic)
        .param("key", key)
        .param("payload", json.writeValueAsString(event))
        .update();
  }
}
