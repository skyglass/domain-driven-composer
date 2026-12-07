package io.github.skyglass.ddc.gateway.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.library.metrics.ArchitectureMetrics;
import com.tngtech.archunit.library.metrics.ComponentDependencyMetrics;
import com.tngtech.archunit.library.metrics.LakosMetrics;
import com.tngtech.archunit.library.metrics.MetricsComponent;
import com.tngtech.archunit.library.metrics.MetricsComponents;

import io.github.skyglass.ddc.gateway.GatewayApplication;

/**
 * The modularity measures of ADR-54, compared with the committed baseline: how many other application modules each
 * module depends on (efferent coupling), and Lakos's normalized cumulative component dependency of the whole. They change
 * only when a dependency between modules appears or goes. A worse value fails; a better or new one writes the baseline,
 * which the pull request commits.
 */
class ModularityMetricsTest {
    static final Path BASELINE = Path.of("..", "doc", "design", "quality", "modularity-baseline.properties");
    private static final String SHARED = "shared";
    private static final String GATEWAY = "io.github.skyglass.ddc.gateway";

    // [utest -> dsn~modularity-measured~1]
    @Test
    void theModularityMeasuresGetNoWorse() throws IOException {
        final Map<String, Double> measured = measure();
        final Map<String, Double> baseline = read(BASELINE);
        final List<String> worse = compare(baseline, measured);
        if (worse.isEmpty() && !measured.equals(baseline)) {
            write(BASELINE, measured);
        }
        assertThat(worse).as("ADR-54: a measure got worse; improve it, or update " + BASELINE
                + " and state the reason in the changeset's Acceptance Evidence").isEmpty();
        assertThat(measured).as("ADR-54: the measures changed; the new baseline is written, commit it")
                .isEqualTo(baseline);
    }

    // [utest -> dsn~modularity-measured~1]
    @Test
    void reportsOnlyTheMeasuresThatGotWorse() {
        assertThat(compare(Map.of("a.efferentCoupling", 1.0, "b.efferentCoupling", 2.0),
                Map.of("a.efferentCoupling", 2.0, "b.efferentCoupling", 1.0, "c.efferentCoupling", 5.0)))
                .containsExactly("a.efferentCoupling: 2.000 (baseline 1.000)");
    }

    /** @return every measure that is higher than its baseline; a new measure has no baseline yet */
    static List<String> compare(final Map<String, Double> baseline, final Map<String, Double> measured) {
        final List<String> worse = new ArrayList<>();
        new TreeMap<>(measured).forEach((name, value) -> {
            final Double before = baseline.get(name);
            if (before != null && value > before + 1e-9) {
                worse.add(String.format(Locale.ROOT, "%s: %.3f (baseline %.3f)", name, value, before));
            }
        });
        return worse;
    }

    private static Map<String, Double> measure() {
        final ApplicationModules modules = ApplicationModules.of(GatewayApplication.class);
        final Map<String, String> basePackages = new TreeMap<>();
        modules.stream().forEach(module -> basePackages.put(module.getIdentifier().toString(),
                module.getBasePackage().getName()));
        final Map<String, Set<JavaClass>> byModule = ProductionClasses.ALL.stream()
                .filter(type -> type.getPackageName().startsWith(GATEWAY) && !type.isAnonymousClass())
                .collect(Collectors.groupingBy(type -> moduleOf(type, basePackages), TreeMap::new, Collectors.toSet()));
        final List<MetricsComponent<JavaClass>> components = new ArrayList<>();
        byModule.forEach((name, types) -> components.add(MetricsComponent.of(name, types)));
        final MetricsComponents<JavaClass> all = MetricsComponents.of(components);
        final ComponentDependencyMetrics dependencies = ArchitectureMetrics.componentDependencyMetrics(all);
        final LakosMetrics lakos = ArchitectureMetrics.lakosMetrics(all);
        final Map<String, Double> measured = new TreeMap<>();
        byModule.keySet().forEach(module -> measured.put(module + ".efferentCoupling",
                (double) dependencies.getEfferentCoupling(module)));
        measured.put("whole.normalizedCumulativeComponentDependency",
                Math.round(lakos.getNormalizedCumulativeComponentDependency() * 1000) / 1000.0);
        return measured;
    }

    /** The module whose base package holds the type; classes outside every module are the shared kernel. */
    private static String moduleOf(final JavaClass type, final Map<String, String> basePackages) {
        return basePackages.entrySet().stream()
                .filter(module -> type.getPackageName().equals(module.getValue())
                        || type.getPackageName().startsWith(module.getValue() + "."))
                .map(Map.Entry::getKey).findFirst().orElse(SHARED);
    }

    private static Map<String, Double> read(final Path file) throws IOException {
        final Map<String, Double> values = new TreeMap<>();
        if (Files.exists(file)) {
            final Properties properties = new Properties();
            try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            properties.forEach((name, value) -> values.put(name.toString(), Double.valueOf(value.toString())));
        }
        return values;
    }

    private static void write(final Path file, final Map<String, Double> values) throws IOException {
        final StringBuilder text = new StringBuilder(
                "# The modularity baseline of ModularityMetricsTest (ADR-54); a better value rewrites it.\n");
        values.forEach((name, value) -> text.append(name).append('=').append(value).append('\n'));
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }
}
