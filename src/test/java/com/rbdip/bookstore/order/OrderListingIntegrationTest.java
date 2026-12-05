package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import jakarta.persistence.EntityManagerFactory;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

class OrderListingIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @ParameterizedTest
    @ValueSource(ints = {1, 5, 20})
    void loadsDistinctCustomersAndMultipleProductsWithOneQuery(int orderCount) {
        Map<Long, Map<String, Object>> expected = new HashMap<>();
        for (int i = 0; i < orderCount; i++) {
            String customer = "Customer" + i + " Person";
            Long firstProduct = createProduct("First" + i);
            Long secondProduct = createProduct("Second" + i);
            var request = new CreateOrderRequest(customer, "Address" + i, null, null, null,
                    List.of(new CreateOrderRequest.Item(firstProduct, i + 1),
                            new CreateOrderRequest.Item(secondProduct, 2)));
            var response = restTemplate.postForEntity("/orders", request, Map.class);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            long id = Long.parseLong(response.getBody().get("id").toString());
            expected.put(id, Map.of("customerFullName", customer, "status", "new", "items",
                    List.of(Map.of("productName", "First" + i, "quantity", i + 1),
                            Map.of("productName", "Second" + i, "quantity", 2))));
        }
        Statistics statistics = statistics();
        statistics.clear();

        var response = restTemplate.getForEntity("/orders", List.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        assertThat(response.getBody()).hasSize(orderCount);
        for (Object value : response.getBody()) {
            Map<?, ?> order = (Map<?, ?>) value;
            Map<String, Object> details = expected.remove(Long.parseLong(order.get("id").toString()));
            assertThat(details).isNotNull();
            assertThat(order.get("customerFullName")).isEqualTo(details.get("customerFullName"));
            assertThat(order.get("status")).isEqualTo(details.get("status"));
            assertThat(order.get("items")).isEqualTo(details.get("items"));
        }
        assertThat(expected).isEmpty();
    }

    @Test
    void returnsEmptyOrderListWithOneQuery() {
        Statistics statistics = statistics();
        statistics.clear();

        var response = restTemplate.getForEntity("/orders", List.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEmpty();
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void keepsOrdersThatHaveNoItems() {
        Long customer = jdbcTemplate.queryForObject("""
                INSERT INTO customers(first_name, last_name) VALUES ('Empty', 'Order') RETURNING id
                """, Long.class);
        Long id = jdbcTemplate.queryForObject("INSERT INTO orders(customer_id) VALUES (?) RETURNING id",
                Long.class, customer);
        Statistics statistics = statistics();
        statistics.clear();

        var response = restTemplate.getForEntity("/orders", List.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        assertThat(response.getBody()).hasSize(1);
        Map<?, ?> order = (Map<?, ?>) response.getBody().getFirst();
        assertThat(order.get("id").toString()).isEqualTo(id.toString());
        assertThat(order.get("customerFullName")).isEqualTo("Empty Order");
        assertThat(order.get("items")).isEqualTo(List.of());
    }

    private Long createProduct(String name) {
        var response = restTemplate.postForEntity("/products", Map.of("name", name, "price", "10.00"), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return Long.valueOf(response.getBody().get("id").toString());
    }

    private Statistics statistics() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }
}
