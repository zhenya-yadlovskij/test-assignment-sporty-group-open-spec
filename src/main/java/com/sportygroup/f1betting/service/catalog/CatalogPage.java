package com.sportygroup.f1betting.service.catalog;

import java.util.List;

public record CatalogPage(List<CatalogEvent> events, int page, int pageSize, int pageCount, long total) {
    public CatalogPage {
        events = List.copyOf(events);
    }
}
