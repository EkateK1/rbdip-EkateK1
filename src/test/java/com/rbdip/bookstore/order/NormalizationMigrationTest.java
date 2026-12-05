package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class NormalizationMigrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Test
    void migratesExistingOrdersWithoutLosingContactsProductsOrQuantities() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        Flyway.configure().dataSource(dataSource).target("1").load().migrate();
        seedLegacyOrders(jdbc);

        Flyway.configure().dataSource(dataSource).target("2").load().migrate();

        assertCustomerLinks(jdbc);
        assertProductLinks(jdbc);
        assertReferentialIntegrity(jdbc);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForList("SELECT quantity FROM order_items ORDER BY id", Integer.class))
                .containsExactly(2, 3, 4, 5);
        assertThat(jdbc.queryForList("SELECT status FROM orders ORDER BY id", String.class))
                .containsExactly("new", "paid", "new", "new");
        assertThat(jdbc.queryForObject("SELECT created_at::date::text FROM orders WHERE id = 1", String.class))
                .isEqualTo("2020-01-02");
        assertThat(Flyway.configure().dataSource(dataSource).target("2").load().migrate().migrationsExecuted).isZero();
    }

    private void seedLegacyOrders(JdbcTemplate jdbc) {
        jdbc.execute("INSERT INTO products(name, price) VALUES ('Book', 10), ('Book', 10), ('Book', 20)");
        jdbc.execute("""
                INSERT INTO orders(customer_full_name, customer_address, customer_phone, status, created_at)
                VALUES ('Anna', 'Moscow', NULL, 'new', '2020-01-02'),
                       ('Anna', 'Moscow', NULL, 'paid', '2020-02-03'),
                       ('Anna', 'SPb', NULL, 'new', '2020-03-04'),
                       ('Ivan', NULL, NULL, 'new', '2020-04-05')
                """);
        jdbc.execute("""
                INSERT INTO order_items(order_id, product_name, product_price, quantity)
                VALUES (1, 'Book', 10, 2), (2, 'Book', 20, 3),
                       (3, 'Archived', 30, 4), (4, 'Archived', 30, 5)
                """);
    }

    private void assertCustomerLinks(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM customers", Integer.class)).isEqualTo(3);
        List<Long> customers = jdbc.queryForList("SELECT customer_id FROM orders ORDER BY id", Long.class);
        assertThat(customers.get(0)).isEqualTo(customers.get(1)).isNotEqualTo(customers.get(2));
        List<Map<String, Object>> contacts = jdbc.queryForList("""
                SELECT c.full_name, c.address, c.phone
                FROM orders o JOIN customers c ON c.id = o.customer_id ORDER BY o.id
                """);
        assertThat(contacts.get(0)).containsEntry("full_name", "Anna")
                .containsEntry("address", "Moscow").containsEntry("phone", null);
        assertThat(contacts.get(2)).containsEntry("address", "SPb");
        assertThat(contacts.get(3)).containsEntry("full_name", "Ivan")
                .containsEntry("address", null).containsEntry("phone", null);
    }

    private void assertProductLinks(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM products", Integer.class)).isEqualTo(4);
        List<Long> products = jdbc.queryForList("SELECT product_id FROM order_items ORDER BY id", Long.class);
        assertThat(products.subList(0, 2)).containsExactly(1L, 3L);
        assertThat(products.get(2)).isEqualTo(products.get(3));
        assertThat(jdbc.queryForObject("SELECT name FROM products WHERE id = ?", String.class, products.get(2)))
                .isEqualTo("Archived");
        assertThat(jdbc.queryForList("""
                SELECT p.price::text FROM order_items oi JOIN products p ON p.id = oi.product_id ORDER BY oi.id
                """, String.class)).containsExactly("10.00", "20.00", "30.00", "30.00");
    }

    private void assertReferentialIntegrity(JdbcTemplate jdbc) {
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update("UPDATE orders SET customer_id = 99999 WHERE id = 1"));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update("UPDATE order_items SET product_id = 99999 WHERE id = 1"));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update("UPDATE orders SET customer_id = NULL WHERE id = 1"));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update("UPDATE order_items SET product_id = NULL WHERE id = 1"));
        assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() ->
                jdbc.update("INSERT INTO customers(full_name, address, phone) VALUES ('Anna', 'Moscow', NULL)"));
    }
}
