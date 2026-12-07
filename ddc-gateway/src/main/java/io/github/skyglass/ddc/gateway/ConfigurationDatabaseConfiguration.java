package io.github.skyglass.ddc.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.zaxxer.hikari.HikariDataSource;

/**
 * The pool of the configuration database. It draws every new physical connection from a
 * {@link SecretPasswordDataSource}, which reads the password's secret reference for that connection (ADR-137); the
 * pool's other settings stay {@code spring.datasource.hikari.*}.
 */
@Configuration(proxyBeanMethods = false)
public class ConfigurationDatabaseConfiguration {

    /**
     * @param jdbcUrl  the configuration database's JDBC URL
     * @param username its login
     * @param password the secret reference of the login's password
     * @param secrets  the secret store, which reads the password for every new connection
     * @return the pool
     */
    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    // [impl -> dsn~secrets-from-vault~1]
    public HikariDataSource dataSource(@Value("${spring.datasource.url}") final String jdbcUrl,
            @Value("${spring.datasource.username}") final String username,
            @Value("${ddc.gateway.configuration-database.password}") final String password,
            final SecretStore secrets) {
        final HikariDataSource pool = new HikariDataSource();
        pool.setPoolName("configuration-database");
        pool.setDataSource(new SecretPasswordDataSource(jdbcUrl, username, SecretReference.parse(password), secrets));
        return pool;
    }
}
