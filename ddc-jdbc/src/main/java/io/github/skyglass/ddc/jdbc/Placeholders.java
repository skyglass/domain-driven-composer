package io.github.skyglass.ddc.jdbc;

/**
 * Counts the {@code ?} placeholders of a statement as the database's own driver does: not inside quotes, quoted
 * identifiers, dollar quotes, or comments, and {@code ??} as a literal question mark.
 */
final class Placeholders {
    private Placeholders() {
    }

    /**
     * @param sql a statement
     * @return its number of placeholders
     */
    static int count(final String sql) {
        int count = 0;
        int index = 0;
        while (index < sql.length()) {
            final int skipped = afterQuoteOrComment(sql, index);
            if (skipped >= 0) {
                index = skipped;
            } else if (sql.startsWith("??", index)) {
                index += 2;
            } else {
                if (sql.charAt(index) == '?') {
                    count++;
                }
                index++;
            }
        }
        return count;
    }

    /**
     * @return the index after the quoted text or comment that starts at {@code index}, or -1 when none starts there
     */
    private static int afterQuoteOrComment(final String sql, final int index) {
        final char next = sql.charAt(index);
        if (next == '\'' || next == '"') {
            return after(sql, sql.indexOf(next, index + 1), 1);
        }
        if (sql.startsWith("--", index)) {
            return after(sql, sql.indexOf('\n', index), 1);
        }
        if (sql.startsWith("/*", index)) {
            return after(sql, sql.indexOf("*/", index + 2), 2);
        }
        return next == '$' ? afterDollarQuote(sql, index) : -1;
    }

    private static int after(final String sql, final int found, final int length) {
        return found < 0 ? sql.length() : found + length;
    }

    private static int afterDollarQuote(final String sql, final int start) {
        int end = start + 1;
        while (end < sql.length() && (Character.isLetterOrDigit(sql.charAt(end)) || sql.charAt(end) == '_')) {
            end++;
        }
        if (end >= sql.length() || sql.charAt(end) != '$' || (end > start + 1 && Character.isDigit(sql.charAt(start + 1)))) {
            return start + 1;
        }
        final String tag = sql.substring(start, end + 1);
        final int close = sql.indexOf(tag, end + 1);
        return close < 0 ? sql.length() : close + tag.length();
    }
}
