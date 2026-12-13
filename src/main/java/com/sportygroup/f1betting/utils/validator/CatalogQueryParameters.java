package com.sportygroup.f1betting.utils.validator;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

/** Rules for the names and multiplicity of catalog query parameters. */
public final class CatalogQueryParameters {
    /** Shared factory for standalone parameter validation. */
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    /** Prevents construction of this static rules utility. */
    private CatalogQueryParameters() {}

    /** Checks whether a name is supported and occurs exactly once. */
    public static boolean isAllowed(String name, int count) {
        return FACTORY.getValidator().validate(new CatalogParameter(name, count)).isEmpty();
    }
}
