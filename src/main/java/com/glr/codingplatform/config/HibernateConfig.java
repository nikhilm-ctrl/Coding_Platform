package com.glr.codingplatform.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Hibernate configuration to handle index creation errors gracefully.
 * This allows the application to start even if indices already exist.
 */
@Slf4j
@Configuration
public class HibernateConfig {

    /**
     * Customizes Hibernate properties to handle index creation errors.
     * Sets halt_on_error to false so Hibernate continues even if indexes already exist.
     */
    @Bean
    public HibernatePropertiesCustomizer hibernatePropertiesCustomizer() {
        return hibernateProperties -> {
            // Don't halt on errors - allows application to start even if indexes exist
            hibernateProperties.put("hibernate.hbm2ddl.halt_on_error", "false");
        };
    }
}

