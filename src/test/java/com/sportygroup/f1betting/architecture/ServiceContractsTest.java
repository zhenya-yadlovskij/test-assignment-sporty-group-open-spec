package com.sportygroup.f1betting.architecture;

import com.sportygroup.f1betting.service.bet.BetPlacementService;
import com.sportygroup.f1betting.service.catalog.CatalogDiscovery;
import com.sportygroup.f1betting.service.outcome.OutcomeService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Checks that application use cases expose service interfaces. */
class ServiceContractsTest {
    /** Bet placement, catalog discovery and outcome recording are interfaces. */
    @Test
    void applicationServicesExposeInterfaces() {
        assertTrue(BetPlacementService.class.isInterface());
        assertTrue(CatalogDiscovery.class.isInterface());
        assertTrue(OutcomeService.class.isInterface());
    }
}
