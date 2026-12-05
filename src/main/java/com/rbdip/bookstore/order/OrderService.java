package com.rbdip.bookstore.order;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderValidator validator;
    private final PricingCalculator pricingCalculator;
    private final OrderPersistence persistence;
    private final OrderEmailSender emailSender;

    public OrderService(OrderValidator validator, PricingCalculator pricingCalculator,
            OrderPersistence persistence, OrderEmailSender emailSender) {
        this.validator = validator;
        this.pricingCalculator = pricingCalculator;
        this.persistence = persistence;
        this.emailSender = emailSender;
    }

    @Transactional
    public Order createOrder(CreateOrderRequest request) {
        List<ValidatedOrderItem> items = validator.validate(request);
        List<PricingCalculator.LineItem> lineItems = items.stream()
                .map(item -> new PricingCalculator.LineItem(item.product().getPrice(), item.quantity()))
                .toList();
        BigDecimal total = pricingCalculator.calculateOrderTotal(
                lineItems, request.customerType(), request.couponCode());
        Order order = persistence.save(request, items);
        emailSender.sendConfirmation(request.customerFullName(), order.getId(), total);
        return order;
    }
}
