package com.example.demo.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializer;

import java.time.Duration;
import java.util.Set;

@Configuration
@EnableCaching
public class CacheConfig {

    public static final String CHEAPEST_HOTELS_CACHE = "cheapestHotels";

    @Bean
    public RedisCacheConfiguration redisCacheConfiguration() {
        return RedisCacheConfiguration.defaultCacheConfig()
            .entryTtl(Duration.ofSeconds(60))
            .disableCachingNullValues()
            .serializeValuesWith(
                RedisSerializationContext.SerializationPair.fromSerializer(RedisSerializer.json())
            );
    }

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        // immediateWrites: el clear() de @CacheEvict termina antes de responder el POST
        // (por defecto Spring Data Redis 4 lo hace asincrono y un GET inmediato podia leer datos viejos).
        RedisCacheWriter cacheWriter = RedisCacheWriter.create(connectionFactory, writer -> writer
            .batchStrategy(BatchStrategies.keys())
            .immediateWrites()
        );

        return RedisCacheManager.builder(cacheWriter)
            .cacheDefaults(redisCacheConfiguration())
            .initialCacheNames(Set.of(CHEAPEST_HOTELS_CACHE))
            .enableStatistics()
            .build();
    }
}
