package school.sptech.back_end_PI.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import school.sptech.back_end_PI.dto.agenda.AgendaSemanalDTO;

import java.time.Duration;

@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    public static final String AGENDA_SEMANAL = "agendaSemanal";

    // Mudanças no cronograma de aulas não podem demorar mais que isso para aparecer
    public static final Duration AGENDA_SEMANAL_TTL = Duration.ofMinutes(15);

    @Bean
    public RedisCacheManagerBuilderCustomizer agendaSemanalCacheCustomizer(
            ObjectProvider<RedisConnectionFactory> connectionFactory) {
        return builder -> {
            // A invalidação limpa o cache inteiro; com SCAN o Redis não trava como faria com KEYS
            connectionFactory.ifAvailable(factory -> builder.cacheWriter(
                    RedisCacheWriter.nonLockingRedisCacheWriter(factory, BatchStrategies.scan(1000))));
            builder.withCacheConfiguration(AGENDA_SEMANAL, agendaSemanalCacheConfiguration());
        };
    }

    // Serializer tipado: o JSON no Redis não carrega nome de classe e volta sempre como AgendaSemanalDTO
    public static RedisCacheConfiguration agendaSemanalCacheConfiguration() {
        return RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(AGENDA_SEMANAL_TTL)
                .disableCachingNullValues()
                .serializeValuesWith(SerializationPair.fromSerializer(
                        new JacksonJsonRedisSerializer<>(AgendaSemanalDTO.class)));
    }

    // Redis fora do ar não derruba a agenda: a falha é logada e a consulta vai ao banco
    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandlerTolerante();
    }
}
