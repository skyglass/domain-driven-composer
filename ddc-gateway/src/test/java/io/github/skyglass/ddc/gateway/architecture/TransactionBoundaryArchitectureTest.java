package io.github.skyglass.ddc.gateway.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import io.github.skyglass.fixtures.transactions.application.service.BillOrderUseCase;
import io.github.skyglass.fixtures.transactions.application.service.ProgrammaticTransactionUseCase;
import io.github.skyglass.fixtures.transactions.application.service.ShipOrderUseCase;
import io.github.skyglass.fixtures.transactions.application.service.TransactionalReportService;

/**
 * Use cases coordinate, and a transaction starts only in a use case (ADR-19, ADR-43): no class of the application or
 * domain layer calls a use case, only a use case of the application layer is transactional, and a use case opens no
 * further transaction in code. Work that needs another transaction follows through a persisted event.
 */
class TransactionBoundaryArchitectureTest {
    private static final String APPLICATION_SERVICES = "..application.service..";
    private static final String TRANSACTIONAL = "org.springframework.transaction.annotation.Transactional";
    private static final Set<String> PROGRAMMATIC_TRANSACTIONS = Set.of(
            "org.springframework.transaction.support.TransactionTemplate",
            "org.springframework.transaction.PlatformTransactionManager",
            "org.springframework.transaction.TransactionManager");

    static final ArchRule ONLY_INBOUND_ADAPTERS_CALL_USE_CASES = noClasses().that()
            .resideInAnyPackage(APPLICATION_SERVICES, "..application.port..", "..domain..")
            .should(new ArchCondition<JavaClass>("call a use case") {
                @Override
                public void check(final JavaClass caller, final ConditionEvents events) {
                    caller.getDirectDependenciesFromSelf().stream().map(Dependency::getTargetClass)
                            .filter(target -> !target.equals(caller) && isUseCase(target)).distinct()
                            .forEach(target -> events.add(SimpleConditionEvent.satisfied(caller,
                                    caller.getName() + " calls " + target.getName())));
                }
            }).allowEmptyShould(true)
            .because("ADR-19: only an inbound adapter runs a use case, so no transaction spans two of them");

    static final ArchRule ONLY_USE_CASES_ARE_TRANSACTIONAL = CompositeArchRule
            .of(noClasses().that().resideInAPackage(APPLICATION_SERVICES).and().haveSimpleNameNotEndingWith("UseCase")
                    .should().beAnnotatedWith(TRANSACTIONAL))
            .and(noMethods().that().areDeclaredInClassesThat().resideInAPackage(APPLICATION_SERVICES).and()
                    .areDeclaredInClassesThat().haveSimpleNameNotEndingWith("UseCase").should()
                    .beAnnotatedWith(TRANSACTIONAL))
            .allowEmptyShould(true).because("ADR-19: only a use case opens a transaction");

    static final ArchRule USE_CASES_OPEN_NO_FURTHER_TRANSACTION = noClasses().that()
            .haveSimpleNameEndingWith("UseCase").should()
            .dependOnClassesThat(DescribedPredicate.describe("open transactions in code",
                    type -> PROGRAMMATIC_TRANSACTIONS.contains(type.getName())))
            .allowEmptyShould(true).because("ADR-19: a use case is at most one transaction (ADR-43)");

    // [utest -> dsn~use-cases-coordinate~1]
    @Test
    void onlyInboundAdaptersCallUseCases() {
        ONLY_INBOUND_ADAPTERS_CALL_USE_CASES.check(ProductionClasses.ALL);
    }

    // [utest -> dsn~use-cases-coordinate~1]
    @Test
    void onlyUseCasesAreTransactional() {
        ONLY_USE_CASES_ARE_TRANSACTIONAL.check(ProductionClasses.ALL);
    }

    // [utest -> dsn~use-cases-coordinate~1]
    @Test
    void useCasesOpenNoFurtherTransaction() {
        USE_CASES_OPEN_NO_FURTHER_TRANSACTION.check(ProductionClasses.ALL);
    }

    // [utest -> dsn~use-cases-coordinate~1]
    @Test
    void detectsEveryWayARequestCanSpanTransactions() {
        final ClassFileImporter importer = new ClassFileImporter();
        final JavaClasses useCaseCallingUseCase = importer.importClasses(ShipOrderUseCase.class, BillOrderUseCase.class);
        assertThatThrownBy(() -> ONLY_INBOUND_ADAPTERS_CALL_USE_CASES.check(useCaseCallingUseCase))
                .hasMessageContaining("ShipOrderUseCase calls");
        assertThatThrownBy(() -> ONLY_USE_CASES_ARE_TRANSACTIONAL
                .check(importer.importClasses(TransactionalReportService.class)))
                .hasMessageContaining("TransactionalReportService");
        assertThatThrownBy(() -> USE_CASES_OPEN_NO_FURTHER_TRANSACTION
                .check(importer.importClasses(ProgrammaticTransactionUseCase.class)))
                .hasMessageContaining("TransactionTemplate");
        ONLY_INBOUND_ADAPTERS_CALL_USE_CASES.check(importer.importClasses(BillOrderUseCase.class));
    }

    private static boolean isUseCase(final JavaClass type) {
        return type.getSimpleName().endsWith("UseCase") && type.getPackageName().endsWith(".application.service");
    }
}
