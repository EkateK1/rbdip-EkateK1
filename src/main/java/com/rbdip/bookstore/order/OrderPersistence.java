package com.rbdip.bookstore.order;

import com.rbdip.bookstore.customer.Customer;
import com.rbdip.bookstore.customer.CustomerRepository;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class OrderPersistence {

    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    public OrderPersistence(CustomerRepository customerRepository, OrderRepository orderRepository,
            OrderItemRepository orderItemRepository) {
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
    }

    public Order save(CreateOrderRequest request, List<ValidatedOrderItem> items) {
        Customer candidate = new Customer(
                request.customerFullName(), request.customerAddress(), request.customerPhone());
        Customer customer = customerRepository.findByFirstNameAndLastNameAndAddressAndPhone(
                candidate.getFirstName(), candidate.getLastName(), candidate.getAddress(), candidate.getPhone())
                .orElseGet(() -> customerRepository.save(candidate));
        Order order = orderRepository.save(new Order(customer, "new"));
        for (ValidatedOrderItem item : items) {
            orderItemRepository.save(new OrderItem(order.getId(), item.product(), item.quantity()));
        }
        return order;
    }
}
