package com.rbdip.bookstore.customer;

public record CustomerName(String firstName, String lastName) {

    public static CustomerName parse(String fullName) {
        int separator = fullName.indexOf(' ');
        if (separator < 0 || separator == fullName.length() - 1) {
            return new CustomerName(fullName, "");
        }
        return new CustomerName(fullName.substring(0, separator), fullName.substring(separator + 1));
    }

    public String fullName() {
        return lastName.isEmpty() ? firstName : firstName + " " + lastName;
    }
}
