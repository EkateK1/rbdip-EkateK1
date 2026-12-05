package com.rbdip.bookstore.customer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class CustomerNameTest {

    @ParameterizedTest
    @MethodSource("names")
    void splitsAndReassemblesNamesWithoutChangingApiValues(String fullName, String firstName, String lastName) {
        CustomerName name = CustomerName.parse(fullName);
        assertThat(name.firstName()).isEqualTo(firstName);
        assertThat(name.lastName()).isEqualTo(lastName);
        assertThat(name.fullName()).isEqualTo(fullName);
        Customer customer = new Customer(fullName, "Address", null);
        assertThat(customer.getFirstName()).isEqualTo(firstName);
        assertThat(customer.getLastName()).isEqualTo(lastName);
        assertThat(customer.getFullName()).isEqualTo(fullName);
    }

    static Object[][] names() {
        return new Object[][] {
            {"Ivan Petrov", "Ivan", "Petrov"},
            {"Анна Иванова Сидорова", "Анна", "Иванова Сидорова"},
            {"Anna", "Anna", ""},
            {"Anna  Petrov", "Anna", " Petrov"},
            {" Anna", "", "Anna"},
            {"Anna ", "Anna ", ""},
            {"Anna Petrov ", "Anna", "Petrov "},
            {"Anna\tPetrov", "Anna\tPetrov", ""}
        };
    }
}
