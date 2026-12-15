package net.skycomposer.sgc.gateway.intake.internal.adapter.settings;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.jmolecules.architecture.hexagonal.SecondaryAdapter;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import net.skycomposer.sgc.errors.ErrorMessage;
import net.skycomposer.sgc.gateway.intake.application.port.ReferenceDatabases;
import net.skycomposer.sgc.gateway.intake.domain.ReferenceDatabase;

/**
 * The reference databases of the settings {@code sgc.gateway.references.<name>.url}, each
 * {@code <provider>://<host>:<port>/<database>} such as {@code postgresql://db:5432/bank}, read once at startup.
 */
@SecondaryAdapter
@Component
class SettingsReferenceDatabases implements ReferenceDatabases {
    static final String PREFIX = "sgc.gateway.references";

    private final Map<String, ReferenceDatabase> references = new TreeMap<>();

    @Autowired
    SettingsReferenceDatabases(final Environment environment) {
        this(Binder.get(environment).bind(PREFIX, Bindable.mapOf(String.class, Setting.class)).orElse(Map.of()));
    }

    SettingsReferenceDatabases(final Map<String, Setting> settings) {
        settings.forEach((name, setting) -> this.references.put(name, parse(name, setting.url())));
    }

    /**
     * One reference's settings.
     *
     * @param url where it is, {@code postgresql://<host>:<port>/<database>}
     */
    record Setting(String url) {
    }

    // [impl -> dsn~wire-protocol-through-plugin~1]
    static ReferenceDatabase parse(final String name, final String url) {
        try {
            final URI uri = URI.create(url == null ? "" : url.strip());
            final String database = uri.getPath() == null ? "" : uri.getPath().replaceFirst("^/", "");
            if (uri.getScheme() == null || uri.getHost() == null || database.isEmpty()) {
                throw new IllegalArgumentException("no provider, no host, or no database");
            }
            return new ReferenceDatabase(name, uri.getHost(), uri.getPort() < 0 ? 5432 : uri.getPort(), database,
                    uri.getScheme().toLowerCase(java.util.Locale.ROOT));
        } catch (final IllegalArgumentException exception) {
            throw new IllegalArgumentException(ErrorMessage.error("E-SGC-24")
                    .message("The address {{url}} of reference {{reference}} is invalid: {{reason}}.", url, name,
                            exception.getMessage())
                    .mitigation("Write sgc.gateway.references.{{reference|uq}}.url as "
                            + "postgresql://<host>:<port>/<database>.", name)
                    .toString(), exception);
        }
    }

    @Override
    public Optional<ReferenceDatabase> find(final String name) {
        return Optional.ofNullable(this.references.get(name));
    }

    @Override
    public List<ReferenceDatabase> all() {
        return List.copyOf(this.references.values());
    }
}
