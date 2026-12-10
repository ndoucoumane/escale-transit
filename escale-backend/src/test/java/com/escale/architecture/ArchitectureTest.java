package com.escale.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import java.util.stream.Stream;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Règles d'architecture vérifiées à chaque build : elles ne peuvent pas régresser silencieusement.
 */
@AnalyzeClasses(packages = "com.escale", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    /** Méthode exposée en HTTP (prédicat unique : évite la priorité implicite des or() enchaînés). */
    private static final DescribedPredicate<JavaMethod> ENDPOINT = DescribedPredicate.describe("HTTP endpoints",
            method -> Stream.of(GetMapping.class, PostMapping.class, PutMapping.class, PatchMapping.class,
                    DeleteMapping.class).anyMatch(method::isAnnotatedWith));

    /** Monolithe modulaire : aucun cycle de dépendances entre modules métier. */
    @ArchTest
    static final ArchRule modulesAreFreeOfCycles = slices().matching("com.escale.(*)..").should().beFreeOfCycles();

    /** Le socle commun ne dépend d'aucun module métier. */
    @ArchTest
    static final ArchRule commonDependsOnNoBusinessModule = noClasses().that().resideInAPackage("com.escale.common..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.escale.auth..", "com.escale.user..", "com.escale.role..", "com.escale.permission..",
                    "com.escale.client..", "com.escale.transit..", "com.escale.security..");

    /** Aucune entité JPA n'est exposée par un contrôleur (ni en paramètre, ni en retour). */
    @ArchTest
    static final ArchRule controllersDoNotTouchEntities = noClasses().that().areAnnotatedWith(RestController.class)
            .should().dependOnClassesThat().areAnnotatedWith(Entity.class);

    /** Les contrôleurs passent par les services : pas d'accès direct aux dépôts. */
    @ArchTest
    static final ArchRule controllersDoNotUseRepositories = noClasses().that().areAnnotatedWith(RestController.class)
            .should().dependOnClassesThat().resideInAPackage("..repository..");

    /** Les frontières transactionnelles sont dans les services, jamais dans les contrôleurs. */
    @ArchTest
    static final ArchRule controllersAreNotTransactional = noClasses().that().areAnnotatedWith(RestController.class)
            .should().beAnnotatedWith(Transactional.class)
            .andShould().dependOnClassesThat().areAssignableTo(Transactional.class);

    /** Les services ne dépendent pas de la couche web. */
    @ArchTest
    static final ArchRule servicesDoNotDependOnControllers = noClasses().that().resideInAPackage("..service..")
            .should().dependOnClassesThat().resideInAPackage("..controller..");

    /** Les entités ne dépendent ni des DTO ni de la couche web. */
    @ArchTest
    static final ArchRule entitiesStayPersistenceOnly = noClasses().that().areAnnotatedWith(Entity.class)
            .should().dependOnClassesThat().resideInAnyPackage("..dto..", "..controller..");

    /**
     * Toute méthode d'endpoint métier déclare une permission ; seuls les endpoints d'authentification
     * (contrôle d'accès spécifique : public ou simple session) en sont dispensés.
     */
    @ArchTest
    static final ArchRule businessEndpointsRequireAPermission = methods().that()
            .areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
            .and().areDeclaredInClassesThat().resideOutsideOfPackage("com.escale.auth..")
            .and(ENDPOINT)
            .should().beAnnotatedWith(PreAuthorize.class);

    @ArchTest
    static final ArchRule controllersAreNamedAccordingly = classes().that().areAnnotatedWith(RestController.class)
            .should().haveSimpleNameEndingWith("Controller");
}
