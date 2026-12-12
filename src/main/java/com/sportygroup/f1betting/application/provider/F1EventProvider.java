package com.sportygroup.f1betting.application.provider;

import java.util.List;

public interface F1EventProvider {
    List<ProviderSession> findSessions();

    List<ProviderParticipant> findParticipants(String providerSessionKey);
}
