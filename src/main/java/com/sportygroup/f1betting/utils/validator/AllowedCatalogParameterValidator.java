package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Set;

/** Validates the catalog parameter allowlist and multiplicity. */
public final class AllowedCatalogParameterValidator
        implements ConstraintValidator<AllowedCatalogParameter, CatalogParameter> {
    /** Supported filter and pagination parameter names. */
    private static final Set<String> ALLOWED = Set.of(
            "filters[sessionType][$eqi]",
            "filters[year][$eq]",
            "filters[country][$eqi]",
            "pagination[page]",
            "pagination[pageSize]");

    /** Accepts a null value or a single occurrence of an allowed parameter. */
    @Override
    public boolean isValid(CatalogParameter parameter, ConstraintValidatorContext context) {
        return parameter == null || (ALLOWED.contains(parameter.name()) && parameter.count() == 1);
    }
}
