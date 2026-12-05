package com.rbdip.bookstore.customer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class CustomerNameMigrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void initializeLegacySchema() {
        dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).cleanDisabled(false).load().clean();
        migrate("2");
    }

    @ParameterizedTest
    @MethodSource("com.rbdip.bookstore.customer.CustomerNameTest#names")
    void backfillsExistingNamesAndKeepsThemAfterContract(String fullName, String firstName, String lastName) {
        jdbc.update("INSERT INTO customers(full_name) VALUES (?)", fullName);

        migrate("4");

        assertThat(jdbc.queryForObject("SELECT full_name FROM customers", String.class)).isEqualTo(fullName);
        assertThat(jdbc.queryForObject("SELECT first_name FROM customers", String.class)).isEqualTo(firstName);
        assertThat(jdbc.queryForObject("SELECT last_name FROM customers", String.class)).isEqualTo(lastName);
        migrate("5");
        assertThat(jdbc.queryForObject("SELECT first_name FROM customers", String.class)).isEqualTo(firstName);
        assertThat(jdbc.queryForObject("SELECT last_name FROM customers", String.class)).isEqualTo(lastName);
        assertThat(jdbc.queryForList("""
                SELECT column_name FROM information_schema.columns WHERE table_name = 'customers'
                """, String.class)).doesNotContain("full_name");
    }

    @Test
    void keepsLegacyAndNewWritersCompatibleUntilContract() {
        migrate("3");
        jdbc.update("INSERT INTO customers(full_name) VALUES ('Anna Petrov')");
        assertThat(jdbc.queryForObject("SELECT first_name FROM customers", String.class)).isEqualTo("Anna");
        assertThat(jdbc.queryForObject("SELECT last_name FROM customers", String.class)).isEqualTo("Petrov");
        jdbc.update("UPDATE customers SET full_name = 'Vera Ivanova'");
        assertThat(jdbc.queryForObject("SELECT first_name FROM customers", String.class)).isEqualTo("Vera");
        assertThat(jdbc.queryForObject("SELECT last_name FROM customers", String.class)).isEqualTo("Ivanova");
        jdbc.update("UPDATE customers SET first_name = 'Yuri', last_name = 'Sidorov'");
        assertThat(jdbc.queryForObject("SELECT full_name FROM customers", String.class)).isEqualTo("Yuri Sidorov");
        jdbc.update("INSERT INTO customers(first_name, last_name) VALUES ('New', 'Writer')");
        assertThat(jdbc.queryForObject("SELECT full_name FROM customers WHERE first_name = 'New'", String.class))
                .isEqualTo("New Writer");
        migrate("4");
        jdbc.update("INSERT INTO customers(full_name) VALUES ('Legacy AfterBackfill')");
        assertThat(jdbc.queryForObject("SELECT first_name FROM customers WHERE full_name = 'Legacy AfterBackfill'",
                String.class)).isEqualTo("Legacy");
        assertThatExceptionOfType(DataAccessException.class).isThrownBy(() ->
                jdbc.update("INSERT INTO customers(first_name, last_name) VALUES ('New', 'Writer')"));
        migrate("5");
        jdbc.update("INSERT INTO customers(first_name, last_name) VALUES ('After', 'Contract')");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM customers", Integer.class)).isEqualTo(4);
        assertThatExceptionOfType(DataAccessException.class).isThrownBy(() ->
                jdbc.queryForList("SELECT full_name FROM customers"));
    }

    private void migrate(String version) {
        Flyway.configure().dataSource(dataSource).target(version).load().migrate();
    }
}
