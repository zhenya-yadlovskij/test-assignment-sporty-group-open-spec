package com.sportygroup.f1betting.service.provider;

import java.util.List;

/** Supplies session and participant data from an external F1 source. */
public interface F1EventProvider {
    /** Retrieves the sessions available from the provider. */
    List<ProviderSession> findSessions();

    /** Retrieves the roster associated with a provider session key. */
    List<ProviderParticipant> findParticipants(String providerSessionKey);
}
