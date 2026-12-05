package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class NormalizedOrderIntegrationTest extends AbstractIntegrationTest {

    @Test
    void reusesCustomerWithMissingPhoneAndPreservesSeparateAddresses() {
        Long productId = createProduct();
        placeOrder(productId, "Moscow");
        placeOrder(productId, "Moscow");
        placeOrder(productId, "SPb");

        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM customers", Integer.class)).isEqualTo(2);
        List<Long> customers = jdbcTemplate.queryForList("SELECT customer_id FROM orders ORDER BY id", Long.class);
        assertThat(customers.get(0)).isEqualTo(customers.get(1)).isNotEqualTo(customers.get(2));
        assertThat(jdbcTemplate.queryForList("SELECT product_id FROM order_items ORDER BY id", Long.class))
                .containsExactly(productId, productId, productId);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM products", Integer.class)).isEqualTo(1);
        var response = restTemplate.getForEntity("/orders", List.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).hasSize(3);
        Map<?, ?> order = (Map<?, ?>) response.getBody().get(0);
        assertThat(order.get("customerFullName")).isEqualTo("Anna");
        assertThat((List<?>) order.get("items"))
                .isEqualTo(List.of(Map.of("productName", "Book", "quantity", 2)));
    }

    @Test
    void usesRequestedProductIdWhenCatalogHasIdenticalProducts() {
        createProduct();
        Long requested = createProduct();

        placeOrder(requested, "Moscow");

        assertThat(jdbcTemplate.queryForObject("SELECT product_id FROM order_items", Long.class))
                .isEqualTo(requested);
    }

    private Long createProduct() {
        var response = restTemplate.postForEntity("/products",
                Map.of("name", "Book", "price", new BigDecimal("35.00")), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return Long.valueOf(response.getBody().get("id").toString());
    }

    private void placeOrder(Long productId, String address) {
        CreateOrderRequest request = new CreateOrderRequest("Anna", address, null, null, null,
                List.of(new CreateOrderRequest.Item(productId, 2)));
        var response = restTemplate.postForEntity("/orders", request, Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }
}
