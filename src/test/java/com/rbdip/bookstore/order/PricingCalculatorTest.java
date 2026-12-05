package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PricingCalculatorTest {

    private final PricingCalculator calculator = new PricingCalculator();

    @ParameterizedTest
    @CsvSource({
        "10, 0, regular, unknown, 0.00",
        "10, -1, regular, unknown, 0.00",
        "-10, -2, regular, unknown, 20.00",
        "100, 1, regular, save10, 100.00",
        "10, 10, regular, unknown, 100.00",
        "10, 11, regular, unknown, 104.50",
        "100, 1, vip, unknown, 90.00",
        "100, 1, wholesale, unknown, 85.00",
        "100, 1, unknown, unknown, 100.00",
        "100, 1, VIP, unknown, 100.00",
        "100, 1, regular, SAVE10, 90.00",
        "100, 1, regular, SAVE20PERCENT, 80.00",
        "5, 1, regular, SAVE10, 0.00",
        "10, 1, regular, SAVE10, 0.00",
        "0, 1, regular, unknown, 0.00",
        "-10, 1, regular, unknown, 0.00",
        "1000, 1, regular, unknown, 1000.00",
        "1000.01, 1, regular, unknown, 980.01",
        "1010, 1, regular, SAVE10, 1000.00",
        "1010.01, 1, regular, SAVE10, 980.01",
        "1200, 1, vip, SAVE20PERCENT, 864.00",
        "100, 11, wholesale, SAVE10, 878.25",
        "100, 11, vip, SAVE20PERCENT, 752.40",
        "0.005, 1, regular, unknown, 0.01",
        "0.004, 1, regular, unknown, 0.00"
    })
    void preservesDiscountBoundariesAndRounding(String price, int quantity,
            String customerType, String couponCode, String expected) {
        BigDecimal total = calculator.calculateOrderTotal(
                List.of(new PricingCalculator.LineItem(new BigDecimal(price), quantity)), customerType, couponCode);

        assertThat(total).isEqualTo(new BigDecimal(expected));
    }

    @Test
    void acceptsMissingCustomerTypeAndCoupon() {
        assertThat(calculator.calculateOrderTotal(
                List.of(new PricingCalculator.LineItem(new BigDecimal("20"), 2)), null, null))
                .isEqualTo(new BigDecimal("40.00"));
    }

    @Test
    void discountsEachLineBeforeCombiningAndRoundsOnlyTheFinalTotal() {
        List<PricingCalculator.LineItem> items = List.of(
                new PricingCalculator.LineItem(new BigDecimal("0.005"), 10),
                new PricingCalculator.LineItem(new BigDecimal("0.005"), 11));

        assertThat(calculator.calculateOrderTotal(items, "regular", null)).isEqualTo(new BigDecimal("0.10"));
    }

    @Test
    void appliesLargeOrderDiscountToCombinedLines() {
        List<PricingCalculator.LineItem> items = List.of(
                new PricingCalculator.LineItem(new BigDecimal("600"), 1),
                new PricingCalculator.LineItem(new BigDecimal("500"), 1));

        assertThat(calculator.calculateOrderTotal(items, "regular", null)).isEqualTo(new BigDecimal("1078.00"));
    }

    @Test
    void returnsZeroForAnEmptyOrder() {
        assertThat(calculator.calculateOrderTotal(List.of(), null, null)).isEqualTo(new BigDecimal("0.00"));
    }
    @Test
    void subtractsNegativeLinesBeforeClampingTheOrderTotal() {
        List<PricingCalculator.LineItem> items = List.of(
                new PricingCalculator.LineItem(new BigDecimal("100"), 1),
                new PricingCalculator.LineItem(new BigDecimal("20"), -2));

        assertThat(calculator.calculateOrderTotal(items, "regular", null)).isEqualTo(new BigDecimal("60.00"));
    }

    @Test
    void rejectsMissingItemsAndPrices() {
        assertThatNullPointerException().isThrownBy(() -> calculator.calculateOrderTotal(null, null, null));
        assertThatNullPointerException().isThrownBy(() -> calculator.calculateOrderTotal(
                List.of(new PricingCalculator.LineItem(null, 1)), null, null));
    }

}
