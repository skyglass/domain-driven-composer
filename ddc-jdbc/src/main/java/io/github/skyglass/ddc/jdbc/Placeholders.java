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
            final char next = sql.charAt(index);
            if (next == '\'' || next == '"') {
                index = sql.indexOf(next, index + 1);
                index = index < 0 ? sql.length() : index + 1;
            } else if (sql.startsWith("--", index)) {
                index = sql.indexOf('\n', index);
                index = index < 0 ? sql.length() : index + 1;
            } else if (sql.startsWith("/*", index)) {
                index = sql.indexOf("*/", index + 2);
                index = index < 0 ? sql.length() : index + 2;
            } else if (next == '$') {
                index = afterDollarQuote(sql, index);
            } else if (next == '?') {
                if (sql.startsWith("??", index)) {
                    index += 2;
                } else {
                    count++;
                    index++;
                }
            } else {
                index++;
            }
        }
        return count;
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
