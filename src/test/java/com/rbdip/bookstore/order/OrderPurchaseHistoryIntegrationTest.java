package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.purchase.PurchaseHistory;
import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

class OrderPurchaseHistoryIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private PurchaseHistory purchaseHistory;

    @Test
    void verifiesTheRequestedProductAndCustomerInsteadOfAnyPurchase() {
        Long bought = createProduct("Bought");
        Long other = createProduct("Other");
        var request = new CreateOrderRequest("Anna  Ivanova", "Address", null, null, null,
                List.of(new CreateOrderRequest.Item(bought, 1)));
        assertThat(restTemplate.postForEntity("/orders", request, Map.class).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        assertThat(purchaseHistory.hasPurchased(bought, "Anna  Ivanova")).isTrue();
        assertThat(purchaseHistory.hasPurchased(other, "Anna  Ivanova")).isFalse();
        assertThat(purchaseHistory.hasPurchased(bought, "Another Customer")).isFalse();
        assertThat(purchaseHistory.hasPurchased(bought, "Anna Ivanova")).isFalse();
        assertThat(purchaseHistory.hasPurchased(null, "Anna  Ivanova")).isFalse();
        assertThat(purchaseHistory.hasPurchased(bought, null)).isFalse();
    }

    @Test
    void returnsFalseForAProductWithoutOrders() {
        assertThat(purchaseHistory.hasPurchased(createProduct("Unbought"), "Anna")).isFalse();
    }

    private Long createProduct(String name) {
        var response = restTemplate.postForEntity("/products", Map.of("name", name, "price", "10.00"), Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return Long.valueOf(response.getBody().get("id").toString());
    }
}
