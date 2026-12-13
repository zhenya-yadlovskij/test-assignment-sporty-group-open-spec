package com.sportygroup.f1betting.service.catalog;

/** Availability of a session's market for new bets. */
public enum BettingState {
    /** The market accepts bets. */
    OPEN,
    /** The market is closed to new bets. */
    CLOSED,
    /** The market cannot currently be offered. */
    UNAVAILABLE
}
