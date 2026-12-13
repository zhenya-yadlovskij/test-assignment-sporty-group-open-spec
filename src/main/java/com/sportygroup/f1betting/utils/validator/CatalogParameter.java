package com.sportygroup.f1betting.utils.validator;

/**
 * A catalog query parameter name and its occurrence count.
 * @param name query parameter name
 * @param count number of occurrences in the request
 */
@AllowedCatalogParameter
public record CatalogParameter(String name, int count) {}
