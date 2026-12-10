package com.tuencargo.infrastructure.config;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfileConfigurationTest {

    @Test
    void produccionUsaPostgreSqlYValidaElEsquema() throws Exception {
        Properties production = load("application-prod.properties");

        assertEquals("validate", production.getProperty("spring.jpa.hibernate.ddl-auto"));
        assertEquals("org.postgresql.Driver",
                production.getProperty("spring.datasource.driver-class-name"));
        assertTrue(production.getProperty("spring.datasource.url").contains("jdbc:postgresql"));
    }

    @Test
    void laConsolaH2SoloSeHabilitaEnDesarrollo() throws Exception {
        Properties base = load("application.properties");
        Properties development = load("application-dev.properties");
        Properties production = load("application-prod.properties");

        assertEquals("false", base.getProperty("spring.h2.console.enabled"));
        assertEquals("true", development.getProperty("spring.h2.console.enabled"));
        assertEquals("false", production.getProperty("spring.h2.console.enabled"));
    }

    private Properties load(String resource) throws Exception {
        Properties properties = new Properties();
        try (InputStream input = getClass().getClassLoader().getResourceAsStream(resource)) {
            properties.load(input);
        }
        return properties;
    }
}
