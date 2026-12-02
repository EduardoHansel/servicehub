package com.servicehub.servicehubapi.integration;

import com.servicehub.servicehubapi.repository.ReviewRepository;
import com.servicehub.servicehubapi.repository.ServiceRepository;
import com.servicehub.servicehubapi.repository.ServiceRequestRepository;
import com.servicehub.servicehubapi.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Teste de integração com Testcontainers provisionando um PostgreSQL 15 real
 * executando todas as migrações Flyway (V1..V6) e validando entidades com ddl-auto=validate.
 */
@SpringBootTest
@Testcontainers
@EnabledIf("isDockerAvailable")
@DisplayName("Testes de Integração com Testcontainers (PostgreSQL 15 + Flyway)")
class PostgreSqlTestcontainersTest {

    @Container
    @SuppressWarnings("resource")
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15")
            .withDatabaseName("servicehub_test")
            .withUsername("test_user")
            .withPassword("test_password");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ServiceRepository serviceRepository;

    @Autowired
    private ServiceRequestRepository serviceRequestRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Test
    @DisplayName("Deve aplicar migrações Flyway V1..V6 e validar schema JPA no PostgreSQL 15")
    void testPostgreSqlConnectionAndFlywayValidation() {
        assertThat(userRepository.count()).isNotNegative();
        assertThat(serviceRepository.count()).isNotNegative();
        assertThat(serviceRequestRepository.count()).isNotNegative();
        assertThat(reviewRepository.count()).isNotNegative();
    }

    static boolean isDockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable t) {
            return false;
        }
    }
}
