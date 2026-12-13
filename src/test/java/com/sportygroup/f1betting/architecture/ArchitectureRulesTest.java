package com.sportygroup.f1betting.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises source-level layer boundaries and architecture rule exclusions. */
class ArchitectureRulesTest {
    /** Documentation-only package metadata may live outside classified layers. */
    @Test
    void documentationOnlyPackageInfoIsAllowedInUnclassifiedPackage() {
        var source = """
                /** Package documentation without dependencies. */
                package com.sportygroup.f1betting.miscellaneous;
                """;
        assertDoesNotThrow(() -> ArchitectureRules.check(List.of(new ArchitectureRules.Source(
                "com/sportygroup/f1betting/miscellaneous/package-info.java", source))));
    }

    /** Classified package metadata may use an independent annotation. */
    @Test
    void classifiedPackageInfoAllowsIndependentAnnotation() {
        var source = """
                @Deprecated
                package com.sportygroup.f1betting.service.bet;
                """;
        assertDoesNotThrow(() -> ArchitectureRules.check(List.of(new ArchitectureRules.Source(
                "com/sportygroup/f1betting/service/bet/package-info.java", source))));
    }

    /** Fully qualified provider annotations cannot bypass service-layer boundaries. */
    @Test
    void classifiedPackageInfoCannotReferenceProviderAnnotationByFullyQualifiedName() {
        var source = """
                @com.sportygroup.f1betting.provider.openf1.ProviderMarker
                package com.sportygroup.f1betting.service.bet;
                """;
        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(new ArchitectureRules.Source(
                        "com/sportygroup/f1betting/service/bet/package-info.java", source))));
    }

    /** Annotated package metadata in an unclassified package is rejected. */
    @Test
    void unclassifiedPackageInfoIsRejected() {
        var source = """
                @Deprecated
                package com.sportygroup.f1betting.miscellaneous;
                """;
        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(new ArchitectureRules.Source(
                        "com/sportygroup/f1betting/miscellaneous/package-info.java", source))));
    }

    /** Wildcard imports cannot hide controller dependencies on service implementation enums. */
    @Test
    void controllerCannotUseEnumImplementingServiceViaWildcardImport() {
        var contract = """
                package com.sportygroup.f1betting.service.bet;
                public interface BetService {}
                """;
        var implementation = """
                package com.sportygroup.f1betting.service.bet;
                public enum BetServiceImpl implements BetService { INSTANCE }
                """;
        var controller = """
                package com.sportygroup.f1betting.controller.bet;
                import com.sportygroup.f1betting.service.bet.*;
                class Controller { BetServiceImpl service; }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("BetService.java", contract),
                new ArchitectureRules.Source("BetServiceImpl.java", implementation),
                new ArchitectureRules.Source("Controller.java", controller))));
    }

    /** Controllers cannot depend on a nested record implementing a service contract. */
    @Test
    void controllerCannotUseNestedRecordImplementingService() {
        var contract = """
                package com.sportygroup.f1betting.service.bet;
                public interface BetService { record Implementation() implements BetService {} }
                """;
        var controller = """
                package com.sportygroup.f1betting.controller.bet;
                import com.sportygroup.f1betting.service.bet.BetService;
                class Controller { BetService.Implementation service; }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("BetService.java", contract),
                new ArchitectureRules.Source("Controller.java", controller))));
    }

    /** Wildcard imports cannot hide controller dependencies on service implementation records. */
    @Test
    void controllerCannotUseRecordImplementingServiceViaWildcardImport() {
        var contract = """
                package com.sportygroup.f1betting.service.bet;
                public interface BetService {}
                """;
        var implementation = """
                package com.sportygroup.f1betting.service.bet;
                public record BetServiceImpl() implements BetService {}
                """;
        var controller = """
                package com.sportygroup.f1betting.controller.bet;
                import com.sportygroup.f1betting.service.bet.*;
                class Controller { BetServiceImpl service; }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("BetService.java", contract),
                new ArchitectureRules.Source("BetServiceImpl.java", implementation),
                new ArchitectureRules.Source("Controller.java", controller))));
    }

    /** Handwritten production sources outside the application namespace are rejected. */
    @Test
    void handwrittenSourceOutsideApplicationNamespaceIsRejected(@org.junit.jupiter.api.io.TempDir Path root) throws IOException {
        Files.writeString(root.resolve("Hidden.java"), "package other; class Hidden {}");
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.checkProductionSources(root));
    }

    /** Handwritten sources cannot claim the generated DTO package exemption. */
    @Test
    void handwrittenSourceCannotHideInGeneratedPackage(@org.junit.jupiter.api.io.TempDir Path root) throws IOException {
        Files.writeString(root.resolve("Hidden.java"), """
                package com.sportygroup.f1betting.dto.generated;
                class Hidden {}
                """);
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.checkProductionSources(root));
    }

    /** Wildcard imports cannot hide controller dependencies on concrete services. */
    @Test
    void controllerCannotUseConcreteServiceThroughWildcardImport() {
        var implementation = """
                package com.sportygroup.f1betting.service.bet;
                public class BetServiceImpl {}
                """;
        var controller = """
                package com.sportygroup.f1betting.controller.bet;
                import com.sportygroup.f1betting.service.bet.*;
                class Controller { BetServiceImpl service; }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("BetServiceImpl.java", implementation),
                new ArchitectureRules.Source("Controller.java", controller))));
    }

    /** A commented interface declaration does not make a repository class a contract. */
    @Test
    void commentedInterfaceDoesNotMakeConcreteRepositoryAContract() {
        var repository = """
                package com.sportygroup.f1betting.repository.bet;
                // interface JdbcRepository {}
                class JdbcRepository {}
                """;
        var service = """
                package com.sportygroup.f1betting.service.bet;
                import com.sportygroup.f1betting.repository.bet.JdbcRepository;
                class Service { JdbcRepository dependency; }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("JdbcRepository.java", repository),
                new ArchitectureRules.Source("Service.java", service))));
    }

    /** Comments and string literals do not create layer dependencies. */
    @Test
    void commentsAndStringsDoNotCreateDependencies() {
        var source = """
                package com.sportygroup.f1betting.service.bet;
                // com.sportygroup.f1betting.provider.openf1.Client
                class Service { String text = "com.sportygroup.f1betting.dto.generated.Request"; }
                """;
        assertDoesNotThrow(() -> ArchitectureRules.check(List.of(new ArchitectureRules.Source("Service.java", source))));
    }

    /** Services cannot use a nested record implementing a repository contract. */
    @Test
    void serviceCannotUseNestedRecordImplementingRepositoryContract() {
        var contract = """
                package com.sportygroup.f1betting.repository.bet;
                public interface BetRepository { record Jdbc() implements BetRepository {} }
                """;
        var service = """
                package com.sportygroup.f1betting.service.bet;
                import com.sportygroup.f1betting.repository.bet.BetRepository;
                class Service { BetRepository.Jdbc dependency; }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("BetRepository.java", contract),
                new ArchitectureRules.Source("Service.java", service))));
    }

    /** Production source checking requires referenced types to resolve. */
    @Test
    void productionSourcesMustResolveTypes(@org.junit.jupiter.api.io.TempDir Path root) throws IOException {
        var source = root.resolve("Broken.java");
        Files.writeString(source, """
                package com.sportygroup.f1betting.service.bet;
                class Broken extends MissingParent {}
                """);
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.checkProductionSources(root));
    }

    /** Malformed Java source produces a violation rather than being ignored. */
    @Test
    void malformedSourceIsNotSilentlyIgnored() {
        var source = "package com.sportygroup.f1betting.service.bet; class Broken {";
        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(new ArchitectureRules.Source("Broken.java", source))));
    }

    /** Exceptions inheriting custom bases must also live in the exceptions package. */
    @Test
    void applicationExceptionInheritingCustomBaseMustResideInExceptionsPackage() {
        var base = """
                package com.sportygroup.f1betting.exceptions;
                public class Failure extends RuntimeException {}
                """;
        var derived = """
                package com.sportygroup.f1betting.service.bet;
                import com.sportygroup.f1betting.exceptions.Failure;
                class BetFailure extends Failure {}
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("Failure.java", base),
                new ArchitectureRules.Source("BetFailure.java", derived))));
    }

    /** An imported repository contract cannot hide use of its nested concrete type. */
    @Test
    void serviceCannotUseNestedConcreteRepositoryViaImportedContract() {
        var contract = """
                package com.sportygroup.f1betting.repository.bet;
                public interface BetRepository { class JdbcImplementation {} }
                """;
        var service = """
                package com.sportygroup.f1betting.service.bet;
                import com.sportygroup.f1betting.repository.bet.BetRepository;
                class Service { BetRepository.JdbcImplementation dependency; }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("BetRepository.java", contract),
                new ArchitectureRules.Source("Service.java", service))));
    }

    /** Controllers cannot depend on concrete service implementations. */
    @Test
    void controllerCannotDependOnConcreteService() {
        var implementation = """
                package com.sportygroup.f1betting.service.bet;
                class BetServiceImpl {}
                """;
        var controller = """
                package com.sportygroup.f1betting.controller.bet;
                import com.sportygroup.f1betting.service.bet.BetServiceImpl;
                class Controller { BetServiceImpl service; }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("BetServiceImpl.java", implementation),
                new ArchitectureRules.Source("Controller.java", controller))));
    }

    /** Application exceptions outside their designated package are rejected. */
    @Test
    void applicationExceptionOutsideExceptionsPackageIsRejected() {
        var source = """
                package com.sportygroup.f1betting.service.bet;
                class BetFailure extends RuntimeException {}
                """;
        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(new ArchitectureRules.Source("BetFailure.java", source))));
    }

    /** Services may depend on the shared validator package. */
    @Test
    void serviceCanUseValidatorPackage() {
        var source = """
                package com.sportygroup.f1betting.service.bet;
                import com.sportygroup.f1betting.utils.validator.BetValidator;
                class Service { BetValidator validator; }
                """;
        assertDoesNotThrow(() -> ArchitectureRules.check(List.of(new ArchitectureRules.Source("Service.java", source))));
    }

    /** Services cannot depend on concrete types nested within repository contracts. */
    @Test
    void serviceCannotDependOnConcreteTypeNestedInRepositoryContract() {
        var contract = """
                package com.sportygroup.f1betting.repository.bet;
                interface BetRepository { class JdbcImplementation {} }
                """;
        var service = """
                package com.sportygroup.f1betting.service.bet;
                class Service { com.sportygroup.f1betting.repository.bet.BetRepository.JdbcImplementation dependency; }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("BetRepository.java", contract),
                new ArchitectureRules.Source("Service.java", service))));
    }

    /** A nested interface does not turn its enclosing concrete repository into a contract. */
    @Test
    void nestedInterfaceDoesNotMakeItsConcreteContainerARepositoryContract() {
        var repository = """
                package com.sportygroup.f1betting.repository.bet;
                class JdbcRepository { interface Internal {} }
                """;
        var service = """
                package com.sportygroup.f1betting.service.bet;
                class Service { com.sportygroup.f1betting.repository.bet.Internal dependency; }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("JdbcRepository.java", repository),
                new ArchitectureRules.Source("Service.java", service))));
    }

    /** Application exceptions must belong to feature packages below exceptions. */
    @Test
    void applicationExceptionsResideInExceptionFeaturePackages() {
        var root = Path.of("src/main/java/com/sportygroup/f1betting/exceptions");
        for (var exception : List.of("bet/BetPlacementConflictException.java",
                "bet/BetResourceNotFoundException.java", "bet/InsufficientFundsException.java",
                "outcome/OutcomeConflictException.java", "outcome/OutcomeUnauthorizedException.java",
                "provider/ProviderFailureException.java", "provider/ProviderRequestBudgetExceededException.java")) {
            assertTrue(Files.isRegularFile(root.resolve(exception)), exception);
        }
    }

    /** Application layers may reference feature-specific exceptions. */
    @Test
    void applicationLayersCanReferenceFeatureExceptions() {
        for (var layer : List.of("controller", "service", "repository", "provider", "domain")) {
            var source = """
                    package com.sportygroup.f1betting.%s.bet;
                    import com.sportygroup.f1betting.exceptions.bet.BetPlacementConflictException;
                    class Component { BetPlacementConflictException failure; }
                    """.formatted(layer);
            assertDoesNotThrow(() -> ArchitectureRules.check(
                    List.of(new ArchitectureRules.Source("Component.java", source))), layer);
        }
    }

    /** Repository contracts belong in feature packages below repository. */
    @Test
    void repositoryContractsResideInRepositoryFeaturePackages() {
        var root = Path.of("src/main/java/com/sportygroup/f1betting/repository");
        for (var contract : List.of("bet/BetPlacementRepository.java", "catalog/EventCatalog.java",
                "outcome/OutcomeRepository.java")) {
            assertTrue(Files.isRegularFile(root.resolve(contract)), contract);
        }
    }

    /** Services may depend on repository interfaces. */
    @Test
    void serviceCanDependOnRepositoryInterface() {
        var contract = """
                package com.sportygroup.f1betting.repository.bet;
                public interface BetRepository {}
                """;
        var service = """
                package com.sportygroup.f1betting.service.bet;
                import com.sportygroup.f1betting.repository.bet.BetRepository;
                class BetService { BetRepository repository; }
                """;
        assertDoesNotThrow(() -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("BetRepository.java", contract),
                new ArchitectureRules.Source("BetService.java", service))));
    }

    /** An adjacent interface does not permit a service to use a concrete repository. */
    @Test
    void serviceCannotDependOnConcreteRepositoryBesideAnInterface() {
        var contract = """
                package com.sportygroup.f1betting.repository.bet;
                public interface BetRepository {}
                """;
        var implementation = """
                package com.sportygroup.f1betting.repository.bet;
                class JdbcBetRepository implements BetRepository {}
                """;
        var service = """
                package com.sportygroup.f1betting.service.bet;
                class BetService {
                    com.sportygroup.f1betting.repository.bet.JdbcBetRepository repository;
                }
                """;
        assertThrows(ArchitectureRules.Violation.class, () -> ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("BetRepository.java", contract),
                new ArchitectureRules.Source("JdbcBetRepository.java", implementation),
                new ArchitectureRules.Source("BetService.java", service))));
    }

    /** Controllers may reference generated transport DTOs. */
    @Test
    void controllerCanReferenceGeneratedDto() {
        var source = """
                package com.sportygroup.f1betting.controller.bet;
                import com.sportygroup.f1betting.dto.generated.PlaceBetRequest;
                class BetController { PlaceBetRequest request; }
                """;
        assertDoesNotThrow(() -> ArchitectureRules.check(
                List.of(new ArchitectureRules.Source("BetController.java", source))));
    }

    /** The layer dependency matrix matches the architecture design. */
    @Test
    void everyLayerDependencyMatchesTheDesignMatrix() {
        var layers = List.of("controller", "service", "repository", "provider", "domain");
        var allowed = java.util.Map.of(
                "controller", List.of("controller", "service", "domain", "generated"),
                "service", List.of("service", "domain"),
                "repository", List.of("repository", "service", "domain"),
                "provider", List.of("provider", "service", "domain"),
                "domain", List.of("domain"));

        Stream.concat(layers.stream(), Stream.of("generated"))
                .forEach(target -> layers.forEach(source -> {
                    var targetPackage = target.equals("generated") ? "dto.generated" : target;
                    var sourceCode = """
                            package com.sportygroup.f1betting.%s;
                            import com.sportygroup.f1betting.%s.Dependency;
                            class Component { Dependency dependency; }
                            """.formatted(source, targetPackage);
                    var sources = List.of(new ArchitectureRules.Source("Component.java", sourceCode));

                    if (allowed.get(source).contains(target)) {
                        assertDoesNotThrow(() -> ArchitectureRules.check(sources),
                                source + " -> " + target + " should be allowed");
                    } else {
                        assertThrows(ArchitectureRules.Violation.class,
                                () -> ArchitectureRules.check(sources),
                                source + " -> " + target + " should be rejected");
                    }
                }));
    }

    /** Current handwritten production sources obey the layer dependency rules. */
    @Test
    void handwrittenProductionSourcesRespectLayerDependencies() throws IOException {
        ArchitectureRules.checkProductionSources(Path.of("src/main/java"));
    }

    /** Controllers cannot import repository implementations. */
    @Test
    void controllerCannotImportRepositoryImplementation() {
        var source = """
                package com.sportygroup.f1betting.controller.bet;

                import com.sportygroup.f1betting.repository.jdbc.JdbcBetRepository;

                class BetController {
                    JdbcBetRepository repository;
                }
                """;

        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(new ArchitectureRules.Source("BetController.java", source))));
    }

    /** Fully qualified names cannot hide service dependencies on transport DTOs. */
    @Test
    void serviceCannotReferenceGeneratedTransportByFullyQualifiedName() {
        var source = """
                package com.sportygroup.f1betting.service.bet;

                class BetService {
                    com.sportygroup.f1betting.dto.generated.PlaceBetRequest request;
                }
                """;

        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(new ArchitectureRules.Source("BetService.java", source))));
    }

    /** Provider adapters cannot import repository implementations. */
    @Test
    void providerCannotImportRepositoryImplementation() {
        var source = """
                package com.sportygroup.f1betting.provider.openf1;

                import com.sportygroup.f1betting.repository.jdbc.JdbcBetRepository;

                class OpenF1Provider {
                    JdbcBetRepository repository;
                }
                """;

        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(new ArchitectureRules.Source("OpenF1Provider.java", source))));
    }

    /** Domain types cannot import service contracts. */
    @Test
    void domainCannotImportServiceContract() {
        var source = """
                package com.sportygroup.f1betting.domain;

                import com.sportygroup.f1betting.service.bet.BetPlacement;

                class Money {
                    BetPlacement placement;
                }
                """;

        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(new ArchitectureRules.Source("Money.java", source))));
    }

    /** Only explicit bootstrap and generated sources bypass classification. */
    @Test
    void onlyBootstrapAndGeneratedSourcesAreExcluded() {
        var bootstrap = """
                package com.sportygroup.f1betting;
                import com.sportygroup.f1betting.repository.jdbc.JdbcBetRepository;
                class F1BettingApplication { JdbcBetRepository repository; }
                """;
        var generated = """
                package com.sportygroup.f1betting.dto.generated;
                import com.sportygroup.f1betting.repository.jdbc.JdbcBetRepository;
                class GeneratedModel { JdbcBetRepository repository; }
                """;
        var misplacedApplicationClass = """
                package com.sportygroup.f1betting;
                import com.sportygroup.f1betting.repository.jdbc.JdbcBetRepository;
                class OtherApplicationClass { JdbcBetRepository repository; }
                """;

        ArchitectureRules.check(List.of(
                new ArchitectureRules.Source("com/sportygroup/f1betting/F1BettingApplication.java", bootstrap),
                new ArchitectureRules.Source("GeneratedModel.java", generated)));
        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(
                        new ArchitectureRules.Source("OtherApplicationClass.java", misplacedApplicationClass))));
    }

    /** Handwritten production source in an unclassified package is rejected. */
    @Test
    void handwrittenProductionSourceInUnclassifiedPackageIsRejected() {
        var misplaced = """
                package com.sportygroup.f1betting.miscellaneous;

                class UnclassifiedComponent {
                }
                """;

        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(
                        new ArchitectureRules.Source(
                                "com/sportygroup/f1betting/miscellaneous/UnclassifiedComponent.java",
                                misplaced))));
    }

    /** Layer code cannot depend on unclassified application packages. */
    @Test
    void layerCannotDependOnUnclassifiedInternalPackage() {
        var source = """
                package com.sportygroup.f1betting.service.bet;

                import com.sportygroup.f1betting.application.bet.LegacyService;

                class BetService {
                    LegacyService dependency;
                }
                """;

        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(new ArchitectureRules.Source("BetService.java", source))));
    }

    /** Use-case source cannot remain in the legacy application package. */
    @Test
    void useCaseSourceCannotRemainInLegacyApplicationPackage() {
        var legacyService = """
                package com.sportygroup.f1betting.application.bet;

                class BetPlacementService {
                }
                """;

        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(
                        new ArchitectureRules.Source("BetPlacementService.java", legacyService))));
    }

    /** Controller source cannot remain in the legacy HTTP package. */
    @Test
    void controllerSourceCannotRemainInLegacyHttpPackage() {
        var legacyController = """
                package com.sportygroup.f1betting.adapter.http;

                class BetController {
                }
                """;

        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(
                        new ArchitectureRules.Source("BetController.java", legacyController))));
    }
}
