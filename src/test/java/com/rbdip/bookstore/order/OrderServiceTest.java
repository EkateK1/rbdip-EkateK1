package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbdip.bookstore.customer.Customer;
import com.rbdip.bookstore.customer.CustomerRepository;
import com.rbdip.bookstore.product.Product;
import com.rbdip.bookstore.product.ProductRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderItemRepository orderItems = mock(OrderItemRepository.class);
    private final OrderEmailSender email = mock(OrderEmailSender.class);
    private final OrderService service = new OrderService(new OrderValidator(products), new PricingCalculator(),
            new OrderPersistence(customers, orders, orderItems), email);

    @Test
    void persistsProductReferencesAndNotifiesAfterSaving() {
        when(customers.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Product product = new Product("Book", new BigDecimal("100"), "Description");
        when(products.findById(1L)).thenReturn(Optional.of(product));
        Order saved = mock(Order.class);
        when(saved.getId()).thenReturn(7L);
        when(orders.save(any(Order.class))).thenReturn(saved);
        CreateOrderRequest request = new CreateOrderRequest("Anna", "Moscow", "123", "vip", "SAVE10",
                List.of(new CreateOrderRequest.Item(1L, null), new CreateOrderRequest.Item(1L, 2)));

        assertThat(service.createOrder(request)).isSameAs(saved);

        InOrder sequence = inOrder(orders, orderItems, email);
        ArgumentCaptor<Order> order = ArgumentCaptor.forClass(Order.class);
        sequence.verify(orders).save(order.capture());
        assertThat(order.getValue().getCustomerFullName()).isEqualTo("Anna");
        assertThat(order.getValue().getCustomerAddress()).isEqualTo("Moscow");
        assertThat(order.getValue().getCustomerPhone()).isEqualTo("123");
        assertThat(order.getValue().getStatus()).isEqualTo("new");
        ArgumentCaptor<OrderItem> item = ArgumentCaptor.forClass(OrderItem.class);
        sequence.verify(orderItems, times(2)).save(item.capture());
        assertThat(item.getAllValues()).extracting(OrderItem::getQuantity).containsExactly(1, 2);
        assertThat(item.getAllValues()).allSatisfy(value -> {
            assertThat(value.getOrderId()).isEqualTo(7L);
            assertThat(value.getProductName()).isEqualTo("Book");
            assertThat(value.getProductPrice()).isEqualByComparingTo("100");
        });
        sequence.verify(email).sendConfirmation("Anna", 7L, new BigDecimal("260.00"));
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    void rejectsInvalidRequestsBeforeLookingUpProducts(CreateOrderRequest request, String error) {
        assertThatIllegalArgumentException().isThrownBy(() -> service.createOrder(request)).withMessage(error);
        verifyNoInteractions(products, customers, orders, orderItems, email);
    }

    static Object[][] invalidRequests() {
        List<CreateOrderRequest.Item> items = List.of(new CreateOrderRequest.Item(1L, 1));
        return new Object[][] {
            {new CreateOrderRequest(null, "Address", null, null, null, items), "customerFullName is required"},
            {new CreateOrderRequest("  ", "Address", null, null, null, items), "customerFullName is required"},
            {new CreateOrderRequest("Name", null, null, null, null, items), "customerAddress is required"},
            {new CreateOrderRequest("Name", "  ", null, null, null, items), "customerAddress is required"},
            {new CreateOrderRequest("Name", "Address", null, null, null, null), "order must contain at least one item"},
            {new CreateOrderRequest("Name", "Address", null, null, null, List.of()),
                "order must contain at least one item"}
        };
    }

    @Test
    void rejectsUnknownProductBeforeSavingAnything() {
        when(products.findById(1L)).thenReturn(Optional.empty());
        CreateOrderRequest request = requestWithQuantity(1);

        assertThatIllegalArgumentException().isThrownBy(() -> service.createOrder(request))
                .withMessage("product 1 not found");
        verifyNoInteractions(customers, orders, orderItems, email);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void rejectsNonPositiveQuantitiesBeforeSavingAnything(int quantity) {
        when(products.findById(1L)).thenReturn(Optional.of(new Product("Book", BigDecimal.TEN, null)));

        assertThatIllegalArgumentException().isThrownBy(() -> service.createOrder(requestWithQuantity(quantity)))
                .withMessage("quantity must be positive");
        verifyNoInteractions(customers, orders, orderItems, email);
    }

    private CreateOrderRequest requestWithQuantity(int quantity) {
        return new CreateOrderRequest("Anna", "Moscow", null, null, null,
                List.of(new CreateOrderRequest.Item(1L, quantity)));
    }
}
