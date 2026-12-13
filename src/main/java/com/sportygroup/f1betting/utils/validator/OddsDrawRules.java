package com.sportygroup.f1betting.utils.validator;

/** Validates the bounded random draw used to construct odds. */
public final class OddsDrawRules {
    /** Prevents construction of this static rules utility. */
    private OddsDrawRules() {}

    /** Returns a draw in the range zero through two, rejecting values outside it. */
    public static int requireValid(int draw) {
        if (draw < 0 || draw > 2) {
            throw new IllegalStateException("Odds draw must be in [0, 3)");
        }
        return draw;
    }
}
