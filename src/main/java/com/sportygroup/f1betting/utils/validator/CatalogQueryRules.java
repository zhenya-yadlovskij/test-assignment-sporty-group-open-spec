package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.service.catalog.CatalogQuery;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** Evaluates catalog query constraints in their externally visible order. */
public final class CatalogQueryRules {
    /** Shared factory for standalone query validation. */
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    /** Prevents construction of this static rules utility. */
    private CatalogQueryRules() {}

    /** Validates pagination and year with the standalone validator. */
    public static void validate(int page, int pageSize, Integer year) {
        validate(FACTORY.getValidator(), page, pageSize, year);
    }

    /** Validates page, page size and year in that order using the supplied validator. */
    public static void validate(Validator validator, int page, int pageSize, Integer year) {
        if (!validator.validateValue(CatalogQuery.class, "page", page).isEmpty()) {
            throw new IllegalArgumentException("page must be at least 1");
        }
        if (!validator.validateValue(CatalogQuery.class, "pageSize", pageSize).isEmpty()) {
            throw new IllegalArgumentException("pageSize must be between 1 and 20");
        }
        if (!validator.validateValue(CatalogQuery.class, "year", year).isEmpty()) {
            throw new IllegalArgumentException("year must be positive");
        }
    }
}
