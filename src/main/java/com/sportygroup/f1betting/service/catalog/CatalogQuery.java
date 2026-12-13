package com.sportygroup.f1betting.service.catalog;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import com.sportygroup.f1betting.utils.validator.CatalogQueryRules;

/**
 * Filters and pagination settings for discovering available sessions.
 * @param sessionType optional session category filter
 * @param year optional season year filter
 * @param country optional country filter
 * @param page one-based page number
 * @param pageSize maximum number of events per page
 */
public record CatalogQuery(String sessionType, @Min(1) Integer year, String country, @Min(1) int page, @Min(1) @Max(20) int pageSize) {
    /** Applies request defaults for omitted page and page size. */
    public static CatalogQuery fromRequest(
            String sessionType, Integer year, String country, Integer page, Integer pageSize) {
        return new CatalogQuery(sessionType, year, country, page == null ? 1 : page,
                pageSize == null ? 10 : pageSize);
    }

    /** Rejects invalid page, page-size and year values. */
    public CatalogQuery {
        CatalogQueryRules.validate(page, pageSize, year);
    }

    /** Creates an unfiltered query for the first page of ten sessions. */
    public static CatalogQuery defaults() {
        return new CatalogQuery(null, null, null, 1, 10);
    }
}
