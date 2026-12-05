package com.rbdip.bookstore.customer;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.BookstoreApplication;
import com.rbdip.bookstore.order.CreateOrderRequest;
import java.sql.Connection;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class CustomerMigrationApiLoadTest {

    private static final int CLIENTS = 4;

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private final DriverManagerDataSource dataSource = new DriverManagerDataSource();
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final AtomicInteger writes = new AtomicInteger();
    private final AtomicInteger reads = new AtomicInteger();
    private final Queue<Throwable> errors = new ConcurrentLinkedQueue<>();
    private final CountDownLatch started = new CountDownLatch(CLIENTS);

    @Test
    void servesApiDuringBackfillAndContractWithoutRestarting(TestReporter reporter) throws Exception {
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        migrate("2");
        jdbc.execute("INSERT INTO customers(full_name) SELECT 'Legacy ' || n FROM generate_series(1, 1000) n");
        migrate("3");
        try (ConfigurableApplicationContext app = startApplication();
                ExecutorService pool = Executors.newFixedThreadPool(CLIENTS + 1)) {
            TestRestTemplate api = api(app);
            List<Future<?>> clients = startClients(pool, api);
            try {
                assertThat(started.await(20, TimeUnit.SECONDS)).isTrue();
                migrateWhileRequestsAreRunning(pool, jdbc);
                assertThat(jdbc.queryForObject("""
                        SELECT count(*) FROM customers WHERE first_name IS NULL OR last_name IS NULL
                        """, Integer.class)).isZero();
                assertThat(jdbc.queryForObject("""
                        SELECT count(*) FROM customers WHERE full_name IS DISTINCT FROM
                            first_name || CASE WHEN last_name = '' THEN '' ELSE ' ' || last_name END
                        """, Integer.class)).isZero();
                int beforeContract = reads.get();
                migrate("5");
                await(() -> reads.get() >= beforeContract + CLIENTS);
            } finally {
                running.set(false);
                for (Future<?> client : clients) {
                    client.get(20, TimeUnit.SECONDS);
                }
            }
            assertThat(errors).isEmpty();
            assertThat(writes.get()).isGreaterThanOrEqualTo(CLIENTS);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM orders", Integer.class)).isEqualTo(writes.get());
            assertThat(jdbc.queryForList("""
                    SELECT column_name FROM information_schema.columns WHERE table_name = 'customers'
                    """, String.class)).doesNotContain("full_name");
            reporter.publishEntry(Map.of("POST /orders", writes.toString(), "GET /orders", reads.toString(),
                    "errors", Integer.toString(errors.size())));
        }
    }

    private void migrateWhileRequestsAreRunning(ExecutorService pool, JdbcTemplate jdbc) throws Exception {
        Future<?> migration;
        try (Connection blocker = dataSource.getConnection()) {
            blocker.setAutoCommit(false);
            try (var statement = blocker.createStatement()) {
                statement.executeQuery("SELECT id FROM customers WHERE full_name = 'Legacy 1' FOR UPDATE").close();
            }
            migration = pool.submit(() -> migrate("4"));
            try {
                await(() -> jdbc.queryForObject("""
                        SELECT count(*) FROM pg_stat_activity
                        WHERE wait_event_type = 'Lock' AND query LIKE '%UPDATE customers%'
                        """, Integer.class) > 0);
                int duringBackfill = reads.get();
                await(() -> reads.get() >= duringBackfill + CLIENTS);
            } finally {
                blocker.rollback();
            }
        }
        migration.get(20, TimeUnit.SECONDS);
    }

    private ConfigurableApplicationContext startApplication() {
        return new SpringApplicationBuilder(BookstoreApplication.class).run(
                "--server.port=0", "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--spring.flyway.enabled=false", "--spring.jpa.hibernate.ddl-auto=validate",
                "--spring.jpa.properties.hibernate.generate_statistics=false", "--logging.level.root=WARN");
    }

    private TestRestTemplate api(ConfigurableApplicationContext app) {
        int port = ((WebServerApplicationContext) app).getWebServer().getPort();
        return new TestRestTemplate(new RestTemplateBuilder().rootUri("http://localhost:" + port)
                .setConnectTimeout(Duration.ofSeconds(5)).setReadTimeout(Duration.ofSeconds(15)));
    }

    private List<Future<?>> startClients(ExecutorService pool, TestRestTemplate api) {
        Long product = new JdbcTemplate(dataSource).queryForObject(
                "INSERT INTO products(name, price) VALUES ('Book', 10) RETURNING id", Long.class);
        List<Future<?>> clients = new ArrayList<>();
        for (int i = 0; i < CLIENTS; i++) {
            String name = "Client" + i + " Person";
            clients.add(pool.submit(() -> sendRequests(api, name, product)));
        }
        return clients;
    }

    private void sendRequests(TestRestTemplate api, String name, Long product) {
        boolean announced = false;
        while (running.get()) {
            try {
                var request = new CreateOrderRequest(name, "Address", null, null, null,
                        List.of(new CreateOrderRequest.Item(product, 1)));
                var created = api.postForEntity("/orders", request, Map.class);
                assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
                writes.incrementAndGet();
                var listed = api.getForEntity("/orders", List.class);
                assertThat(listed.getStatusCode()).isEqualTo(HttpStatus.OK);
                assertThat(listed.getBody()).isNotEmpty();
                reads.incrementAndGet();
                if (!announced) {
                    started.countDown();
                    announced = true;
                }
            } catch (Throwable failure) {
                errors.add(failure);
                started.countDown();
                return;
            }
        }
    }

    private void migrate(String version) {
        Flyway.configure().dataSource(dataSource).target(version).load().migrate();
    }

    private void await(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4);
        while (!condition.getAsBoolean() && errors.isEmpty() && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertThat(errors).isEmpty();
        assertThat(condition.getAsBoolean()).isTrue();
    }
}
