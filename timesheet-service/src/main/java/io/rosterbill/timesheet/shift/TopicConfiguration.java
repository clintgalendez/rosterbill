package io.rosterbill.timesheet.shift;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration(proxyBeanMethods = false)
class TopicConfiguration {

  @Bean
  NewTopic shiftApprovedTopic() {
    return TopicBuilder.name(ShiftApproved.TOPIC).partitions(3).build();
  }
}
