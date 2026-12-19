package com.geoattend.demo;

import com.geoattend.model.enums.Role;

import java.util.List;

/** The shared accounts of the public demo. The first three are offered on the login page. */
final class DemoAccounts {

    record Account(String key, String fullName, Role role, String department, String jobTitle, boolean listed) {
    }

    static final List<Account> ALL = List.of(
            new Account("admin", "Demo Admin", Role.ADMIN, "Administration", "HR Administrator", true),
            new Account("manager", "Grace Mushi", Role.MANAGER, "Operations", "Operations Manager", true),
            new Account("employee", "Juma Hassan", Role.EMPLOYEE, "Engineering", "Software Developer", true),
            new Account("neema", "Neema Kweka", Role.EMPLOYEE, "Finance", "Accountant", false),
            new Account("baraka", "Baraka Mollel", Role.EMPLOYEE, "Engineering", "QA Engineer", false),
            new Account("rehema", "Rehema Said", Role.EMPLOYEE, "Sales", "Sales Executive", false),
            new Account("daudi", "Daudi Massawe", Role.EMPLOYEE, "Operations", "Logistics Officer", false));

    static final String MAIN_EMPLOYEE = "employee";
    static final String OFFICE_NAME = "Demo HQ";

    private DemoAccounts() {
    }
}
