package io.github.skyglass.ddc.gateway.access;

import java.text.MessageFormat;
import java.util.List;
import java.util.ResourceBundle;

/**
 * An operator's log that records each entry with its arguments filled in, so a test asserts it instead of printing it.
 *
 * @param entries the recorded entries, in order
 */
public record RecordingLog(List<String> entries) implements System.Logger {
    @Override
    public String getName() {
        return "token-login-admitter";
    }

    @Override
    public boolean isLoggable(final Level level) {
        return true;
    }

    @Override
    public void log(final Level level, final ResourceBundle bundle, final String message, final Throwable thrown) {
        this.entries.add(message);
    }

    @Override
    public void log(final Level level, final ResourceBundle bundle, final String format, final Object... params) {
        this.entries.add(params == null || params.length == 0 ? format : MessageFormat.format(format, params));
    }
}
