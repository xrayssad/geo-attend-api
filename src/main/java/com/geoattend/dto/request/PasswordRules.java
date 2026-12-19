package com.geoattend.dto.request;

public final class PasswordRules {
    /** At least 8 characters with a letter and a digit. */
    public static final String REGEX = "^(?=.*[A-Za-z])(?=.*\\d).{8,100}$";
    public static final String MESSAGE = "Password must be at least 8 characters and contain a letter and a number";

    private PasswordRules() {
    }
}
