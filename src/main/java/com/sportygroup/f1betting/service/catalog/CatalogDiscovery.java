package com.sportygroup.f1betting.service.catalog;

/** Discovers events and their current betting markets. */
public interface CatalogDiscovery {
    /**
     * Discovers provider sessions and returns a page matching the supplied,
     * valid query, including available rosters, odds and signed open-market quotes.
     * Discovery and roster persistence may occur during the call; this operation
     * does not promise a single transaction across provider and database access.
     * Provider and persistence failures propagate to the caller.
     *
     * @throws IllegalStateException if the odds source produces an invalid draw
     */
    CatalogPage list(CatalogQuery query);
}
