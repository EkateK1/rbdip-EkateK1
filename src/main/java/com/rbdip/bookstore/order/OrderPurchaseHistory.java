package com.rbdip.bookstore.order;

import com.rbdip.bookstore.customer.CustomerName;
import com.rbdip.bookstore.purchase.PurchaseHistory;
import org.springframework.stereotype.Service;

@Service
public class OrderPurchaseHistory implements PurchaseHistory {

    private final OrderItemRepository orderItemRepository;

    public OrderPurchaseHistory(OrderItemRepository orderItemRepository) {
        this.orderItemRepository = orderItemRepository;
    }

    @Override
    public boolean hasPurchased(Long productId, String customerName) {
        if (productId == null || customerName == null) {
            return false;
        }
        CustomerName name = CustomerName.parse(customerName);
        return orderItemRepository.existsByProductIdAndOrderCustomerFirstNameAndOrderCustomerLastName(
                productId, name.firstName(), name.lastName());
    }
}
