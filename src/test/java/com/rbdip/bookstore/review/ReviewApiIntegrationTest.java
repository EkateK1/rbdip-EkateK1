package com.rbdip.bookstore.review;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ReviewApiIntegrationTest extends AbstractIntegrationTest {

    @Test
    void createsAndListsReviewsWithoutRequiringAPurchase() {
        Long product = createProduct("Reviewed");
        Long other = createProduct("Other");
        var anonymous = restTemplate.postForEntity("/products/" + product + "/reviews",
                Map.of("rating", 5), Map.class);
        var named = restTemplate.postForEntity("/products/" + product + "/reviews",
                Map.of("authorName", "Anna", "rating", 4, "comment", "Useful"), Map.class);

        assertThat(anonymous.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(anonymous.getBody().get("id")).isNotNull();
        assertThat(named.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        var response = restTemplate.getForEntity("/products/" + product + "/reviews", List.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(List.of(
                Map.of("authorName", "anonymous", "rating", 5, "comment", ""),
                Map.of("authorName", "Anna", "rating", 4, "comment", "Useful")));
        assertThat(restTemplate.getForEntity("/products/" + other + "/reviews", List.class).getBody()).isEmpty();
    }

    private Long createProduct(String name) {
        var response = restTemplate.postForEntity("/products", Map.of("name", name, "price", "10.00"), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return Long.valueOf(response.getBody().get("id").toString());
    }
}
