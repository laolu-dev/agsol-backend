package com.tmdc.agsol.config;

import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.stereotype.Component;

import java.sql.Connection;

/**
 * Opens the pool's first database connection as soon as the pool exists, on a background
 * thread, so the TLS handshake with the pooler overlaps the rest of startup instead of
 * being paid by the first request after a cold start. If it fails (database unreachable,
 * or the image's CDS training run, which has no database), the first request simply
 * connects as before.
 */
@Slf4j
@Component
public class DatabaseWarmUp implements BeanPostProcessor {

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (bean instanceof HikariDataSource dataSource) {
            Thread.ofVirtual().name("db-warm-up").start(() -> warmUp(dataSource));
        }
        return bean;
    }

    static void warmUp(HikariDataSource dataSource) {
        try (Connection ignored = dataSource.getConnection()) {
            log.debug("Opened the first database connection during startup");
        } catch (Exception e) {
            log.debug("Database warm-up failed; the first request will connect instead", e);
        }
    }
}
