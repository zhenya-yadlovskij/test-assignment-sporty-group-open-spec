package com.sportygroup.f1betting.utils.validator;

/** Transport envelope requirements independent of generated DTO types. */
public final class RequestEnvelopeRules {
    /** Prevents construction of this static rules utility. */
    private RequestEnvelopeRules() {}

    /** Returns the bet data payload or rejects a missing payload. */
    public static <T> T requireBetData(T data) {
        if (data == null) {
            throw new IllegalArgumentException("Bet request data is required");
        }
        return data;
    }

    /** Returns the winning driver number or rejects a missing value. */
    public static int requireWinningDriver(Integer number) {
        if (number == null) {
            throw new IllegalArgumentException("Winning driver number is required");
        }
        return number;
    }
}
