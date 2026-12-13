package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.service.outcome.OutcomeService;
import com.sportygroup.f1betting.repository.outcome.OutcomeRepository;
import jakarta.validation.Validator;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.SpringConstraintValidatorFactory;
import java.lang.reflect.Method;
import java.util.UUID;

/** Evaluates outcome service input constraints before transaction acquisition. */
public final class OutcomeShape implements AutoCloseable {
    /** Outcome service method whose parameter constraints are evaluated. */
    private static final Method RECORD_METHOD = recordMethod();
    /** Validator for service parameters and winner eligibility. */
    private final Validator validator;
    /** Factory owned by standalone instances, or null when managed externally. */
    private AutoCloseable ownedFactory;

    /** Uses an externally managed validator. */
    public OutcomeShape(Validator validator) {
        this(validator, null);
    }

    /** Uses a validator and optionally owns the factory that produced it. */
    public OutcomeShape(Validator validator, AutoCloseable ownedFactory) {
        this.validator = validator;
        this.ownedFactory = ownedFactory;
    }

    /** Supplies a validator for callers constructing the service outside Spring. */
    public static OutcomeShape standalone(OutcomeRepository repository) {
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("outcomeRepository", repository);
        var factory = new LocalValidatorFactoryBean();
        factory.setConstraintValidatorFactory(new SpringConstraintValidatorFactory(beans));
        factory.afterPropertiesSet();
        return new OutcomeShape(factory, factory);
    }

    /** Rejects outcome parameters that violate the service contract. */
    public void validate(OutcomeService service, UUID eventDocumentId, int winningDriverNumber) {
        if (!validator.forExecutables().validateParameters(
                service, RECORD_METHOD, new Object[]{eventDocumentId, winningDriverNumber}).isEmpty()) {
            throw new IllegalArgumentException("Invalid outcome request");
        }
    }

    /** Checks whether the proposed winner belongs to the event roster. */
    public boolean participantExists(UUID eventId, int winningDriverNumber) {
        return validator.validate(new OutcomeParticipant(eventId, winningDriverNumber)).isEmpty();
    }

    /** Closes the owned standalone validator factory at most once. */
    @Override
    public synchronized void close() {
        if (ownedFactory != null) {
            var factory = ownedFactory;
            ownedFactory = null;
            try {
                factory.close();
            } catch (Exception exception) {
                throw new IllegalStateException("Could not close outcome validator factory", exception);
            }
        }
    }

    /** Resolves the outcome service method used for executable validation. */
    private static Method recordMethod() {
        try {
            return OutcomeService.class.getMethod("record", UUID.class, int.class);
        } catch (NoSuchMethodException exception) {
            throw new IllegalStateException("Outcome service contract is unavailable", exception);
        }
    }

}
