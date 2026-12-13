package com.sportygroup.f1betting.service.catalog;

import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import jakarta.validation.Validator;
import jakarta.validation.ConstraintViolation;
import java.util.Set;
import com.sportygroup.f1betting.utils.validator.CatalogQueryRules;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Tests catalog query constraints and their validation precedence. */
class CatalogQueryConstraintTest {
    /** Page-size violations returned by the validator are surfaced. */
    @Test
    @SuppressWarnings("unchecked")
    void catalogValidationUsesProviderResultForPageSize() {
        Validator provider = mock(Validator.class);
        ConstraintViolation<CatalogQuery> violation = mock(ConstraintViolation.class);
        when(provider.validateValue(CatalogQuery.class, "pageSize", 10)).thenReturn(Set.of(violation));
        var error = assertThrows(IllegalArgumentException.class,
                () -> CatalogQueryRules.validate(provider, 1, 10, 2025));
        assertEquals("pageSize must be between 1 and 20", error.getMessage());
    }

    /** Year violations returned by the validator are surfaced. */
    @Test
    @SuppressWarnings("unchecked")
    void catalogValidationUsesProviderResultForYear() {
        Validator provider = mock(Validator.class);
        ConstraintViolation<CatalogQuery> violation = mock(ConstraintViolation.class);
        when(provider.validateValue(CatalogQuery.class, "year", 2025)).thenReturn(Set.of(violation));
        var error = assertThrows(IllegalArgumentException.class,
                () -> CatalogQueryRules.validate(provider, 1, 10, 2025));
        assertEquals("year must be positive", error.getMessage());
    }

    /** An invalid page is reported before an invalid page size. */
    @Test
    void directConstructionReportsPageBeforePageSize() {
        var error = assertThrows(IllegalArgumentException.class, () -> new CatalogQuery(null, 0, null, 0, 0));
        assertEquals("page must be at least 1", error.getMessage());
    }

    /** An invalid page size is reported before an invalid year. */
    @Test
    void directConstructionReportsPageSizeBeforeYear() {
        var error = assertThrows(IllegalArgumentException.class, () -> new CatalogQuery(null, 0, null, 1, 0));
        assertEquals("pageSize must be between 1 and 20", error.getMessage());
    }

    /** Page violations returned by the validator are surfaced. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void catalogValidationUsesProviderResultForPage() {
        Validator provider = mock(Validator.class);
        ConstraintViolation<CatalogQuery> violation = mock(ConstraintViolation.class);
        when(provider.validateValue(CatalogQuery.class, "page", 1)).thenReturn(Set.of(violation));
        var thrown = assertThrows(IllegalArgumentException.class,
                () -> CatalogQueryRules.validate(provider, 1, 10, 2025));
        assertEquals("page must be at least 1", thrown.getMessage());
    }

    /** A present year must be positive. */
    @Test
    void yearMustBePositiveWhenPresent() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertFalse(factory.getValidator().validateValue(CatalogQuery.class, "year", 0).isEmpty());
        }
    }

    /** Page sizes above twenty violate the constraint. */
    @Test
    void pageSizeCannotExceedTwenty() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertFalse(factory.getValidator().validateValue(CatalogQuery.class, "pageSize", 21).isEmpty());
        }
    }

    /** Page sizes must be positive. */
    @Test
    void pageSizeMustBePositive() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertFalse(factory.getValidator().validateValue(CatalogQuery.class, "pageSize", 0).isEmpty());
        }
    }

    /** Page numbers must be positive. */
    @Test
    void pageMustBePositive() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            assertFalse(factory.getValidator().validateValue(CatalogQuery.class, "page", 0).isEmpty());
        }
    }
}
