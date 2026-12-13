package com.sportygroup.f1betting.service.catalog;

import java.util.List;

/**
 * A page of discovered events and its pagination metadata.
 * @param events events on this page
 * @param page requested one-based page number
 * @param pageSize maximum events per page
 * @param pageCount number of available pages
 * @param total total number of matching events
 */
public record CatalogPage(List<CatalogEvent> events, int page, int pageSize, int pageCount, long total) {
    /** Takes a defensive copy of the page's events. */
    public CatalogPage {
        events = List.copyOf(events);
    }
}
