package com.sportygroup.f1betting.service.provider;

/**
 * A driver's number and name as supplied by the event provider.
 * @param number driver's racing number
 * @param fullName driver's display name
 */
public record ProviderParticipant(int number, String fullName) {
}
