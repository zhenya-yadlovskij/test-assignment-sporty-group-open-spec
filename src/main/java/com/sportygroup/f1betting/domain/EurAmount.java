package com.sportygroup.f1betting.domain;

import java.math.BigDecimal;
import java.util.regex.Pattern;

public final class EurAmount {
    private static final Pattern FORMAT = Pattern.compile("(?:0|[1-9][0-9]*)(?:\\.[0-9]{1,2})?");

    private EurAmount() {}

    public static long toCents(String amount) {
        if (amount == null || !FORMAT.matcher(amount).matches()) {
            throw new IllegalArgumentException("EUR amount must be a positive decimal with at most two fraction digits");
        }
        try {
            long cents = new BigDecimal(amount).movePointRight(2).longValueExact();
            if (cents <= 0) {
                throw new IllegalArgumentException("EUR amount must be positive");
            }
            return cents;
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("EUR amount is out of range", exception);
        }
    }

    public static String formatCents(long cents) {
        if (cents < 0) {
            throw new IllegalArgumentException("EUR cents must not be negative");
        }
        return BigDecimal.valueOf(cents, 2).setScale(2).toPlainString();
    }
}
