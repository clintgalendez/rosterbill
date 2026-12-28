package io.rosterbill.billing.summary;

import java.time.Duration;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@EnableCaching
class CacheConfiguration implements CachingConfigurer {

  @Bean
  RedisCacheManagerBuilderCustomizer clientSummaries(JsonMapper json) {
    var values =
        SerializationPair.fromSerializer(
            new JacksonJsonRedisSerializer<>(json, ClientSummary.class));
    return caches ->
        caches.withCacheConfiguration(
            ClientSummaryService.CACHE,
            RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith("billing:")
                .entryTtl(Duration.ofMinutes(10))
                .serializeValuesWith(values));
  }

  /** Without Redis, requests get slower but still work. */
  @Override
  public CacheErrorHandler errorHandler() {
    return new LoggingCacheErrorHandler();
  }
}
