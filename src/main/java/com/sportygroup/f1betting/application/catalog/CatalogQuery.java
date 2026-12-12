package com.sportygroup.f1betting.application.catalog;

public record CatalogQuery(String sessionType, Integer year, String country, int page, int pageSize) {
    public static CatalogQuery fromRequest(
            String sessionType, Integer year, String country, Integer page, Integer pageSize) {
        return new CatalogQuery(sessionType, year, country, page == null ? 1 : page,
                pageSize == null ? 10 : pageSize);
    }

    public CatalogQuery {
        if (page < 1) {
            throw new IllegalArgumentException("page must be at least 1");
        }
        if (pageSize < 1 || pageSize > 20) {
            throw new IllegalArgumentException("pageSize must be between 1 and 20");
        }
        if (year != null && year < 1) {
            throw new IllegalArgumentException("year must be positive");
        }
    }

    public static CatalogQuery defaults() {
        return new CatalogQuery(null, null, null, 1, 10);
    }
}
