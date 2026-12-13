package com.sportygroup.f1betting.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ArchitectureRulesTest {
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
                    var targetPackage = target.equals("generated") ? "http.generated" : target;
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

    @Test
    void handwrittenProductionSourcesRespectLayerDependencies() throws IOException {
        ArchitectureRules.checkProductionSources(Path.of("src/main/java"));
    }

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

    @Test
    void serviceCannotReferenceGeneratedTransportByFullyQualifiedName() {
        var source = """
                package com.sportygroup.f1betting.service.bet;

                class BetService {
                    com.sportygroup.f1betting.http.generated.model.PlaceBetRequest request;
                }
                """;

        assertThrows(ArchitectureRules.Violation.class,
                () -> ArchitectureRules.check(List.of(new ArchitectureRules.Source("BetService.java", source))));
    }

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

    @Test
    void onlyBootstrapAndGeneratedSourcesAreExcluded() {
        var bootstrap = """
                package com.sportygroup.f1betting;
                import com.sportygroup.f1betting.repository.jdbc.JdbcBetRepository;
                class F1BettingApplication { JdbcBetRepository repository; }
                """;
        var generated = """
                package com.sportygroup.f1betting.http.generated.model;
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
