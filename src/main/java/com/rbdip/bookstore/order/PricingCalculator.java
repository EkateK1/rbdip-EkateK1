package com.rbdip.bookstore.order;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class PricingCalculator {

    private static final int BULK_QUANTITY_THRESHOLD = 10;
    private static final int MONEY_SCALE = 2;
    private static final String FIXED_DISCOUNT_COUPON = "SAVE10";
    private static final String PERCENT_DISCOUNT_COUPON = "SAVE20PERCENT";
    private static final BigDecimal BULK_PRICE_MULTIPLIER = new BigDecimal("0.95");
    private static final BigDecimal LARGE_ORDER_THRESHOLD = new BigDecimal("1000");
    private static final BigDecimal LARGE_ORDER_MULTIPLIER = new BigDecimal("0.98");
    private static final BigDecimal COUPON_PERCENT_MULTIPLIER = new BigDecimal("0.8");
    private static final Map<String, BigDecimal> CUSTOMER_MULTIPLIERS = Map.of(
            "vip", new BigDecimal("0.9"), "wholesale", new BigDecimal("0.85"));

    public record LineItem(BigDecimal price, int quantity) {
    }

    public BigDecimal calculateOrderTotal(List<LineItem> items, String customerType, String couponCode) {
        BigDecimal total = items.stream().map(this::calculateLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal customerMultiplier = customerType == null
                ? BigDecimal.ONE : CUSTOMER_MULTIPLIERS.getOrDefault(customerType, BigDecimal.ONE);
        total = applyCoupon(total.multiply(customerMultiplier), couponCode).max(BigDecimal.ZERO);
        if (total.compareTo(LARGE_ORDER_THRESHOLD) > 0) {
            total = total.multiply(LARGE_ORDER_MULTIPLIER);
        }
        return total.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateLineTotal(LineItem item) {
        BigDecimal total = item.price().multiply(BigDecimal.valueOf(item.quantity()));
        return item.quantity() > BULK_QUANTITY_THRESHOLD ? total.multiply(BULK_PRICE_MULTIPLIER) : total;
    }

    private BigDecimal applyCoupon(BigDecimal total, String couponCode) {
        if (FIXED_DISCOUNT_COUPON.equals(couponCode)) {
            return total.subtract(BigDecimal.TEN);
        }
        if (PERCENT_DISCOUNT_COUPON.equals(couponCode)) {
            return total.multiply(COUPON_PERCENT_MULTIPLIER);
        }
        return total;
    }
}
