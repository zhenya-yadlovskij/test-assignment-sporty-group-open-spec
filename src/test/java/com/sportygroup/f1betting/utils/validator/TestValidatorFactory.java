package com.sportygroup.f1betting.utils.validator;

import com.sportygroup.f1betting.repository.bet.BetPlacementRepository;
import jakarta.validation.Validator;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.SpringConstraintValidatorFactory;

/** Builds a Spring-injected validator for tests that construct services directly. */
public final class TestValidatorFactory {
    /** Prevents construction of this test validator factory utility. */
    private TestValidatorFactory() {}

    /** Builds a validator whose constraint validators can inject the supplied repository. */
    public static Validator forRepository(BetPlacementRepository repository) {
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("betPlacementRepository", repository);
        var factory = new LocalValidatorFactoryBean();
        factory.setConstraintValidatorFactory(new SpringConstraintValidatorFactory(beans));
        factory.afterPropertiesSet();
        return factory;
    }
}
