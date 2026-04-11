package com.prelab.fhir.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.orm.jpa.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

@Configuration
public class SchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(SchemaInitializer.class);

    @Bean
    public JdbcTemplate jdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }

    @Bean
    public Object createPrelabSchema(DataSource dataSource) {
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.execute(
            "IF NOT EXISTS (SELECT 1 FROM sys.schemas WHERE name = 'prelab') " +
            "EXEC('CREATE SCHEMA prelab')"
        );
        log.info("Ensured 'prelab' schema exists");
        return new Object();
    }

    @Bean
    public static EntityManagerFactoryDependsOnPostProcessor entityManagerDependsOnSchema() {
        return new EntityManagerFactoryDependsOnPostProcessor("createPrelabSchema");
    }
}
