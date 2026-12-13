package com.sportygroup.f1betting.domain;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Converts positive EUR stake strings to cents and formats nonnegative cent balances. */
public final class EurAmount {
    /** Decimal notation accepted for input, without signs or leading zeroes. */
    private static final Pattern FORMAT = Pattern.compile("(?:0|[1-9][0-9]*)(?:\\.[0-9]{1,2})?");

    /** Prevents instantiation of this conversion utility. */
    private EurAmount() {}

    /** Converts a positive decimal EUR amount to exact cents, rejecting invalid or overflowing input. */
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

    /** Formats a nonnegative amount in cents with exactly two decimal places. */
    public static String formatCents(long cents) {
        if (cents < 0) {
            throw new IllegalArgumentException("EUR cents must not be negative");
        }
        return BigDecimal.valueOf(cents, 2).setScale(2).toPlainString();
    }
}
