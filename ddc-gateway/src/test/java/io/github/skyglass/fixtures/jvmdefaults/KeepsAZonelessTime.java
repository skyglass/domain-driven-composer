package io.github.skyglass.fixtures.jvmdefaults;

import java.time.LocalDateTime;
import java.util.Date;

/**
 * Keeps times without a zone, which ADR-135 forbids.
 *
 * @param recordedAt a time without a zone
 * @param legacy     a time of the old date API
 */
public record KeepsAZonelessTime(LocalDateTime recordedAt, Date legacy) {
}
