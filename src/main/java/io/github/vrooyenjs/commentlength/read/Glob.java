package io.github.vrooyenjs.commentlength.read;

/**
 * Turns a glob of a {@code .gitignore} file into a regular expression. {@code **} stands for any
 * folders, and {@code *}, {@code ?} and a class such as {@code [a-c]} match within one name. A
 * backslash takes the next character as it is.
 */
final class Glob {

    /** An expression that matches nothing, for a glob that git finds invalid. */
    private static final String NOTHING = "(?!)";

    /** The glob. */
    private final String text;

    /** The next character to read. */
    private int at;

    /**
     * Starts at the first character of a glob.
     *
     * @param text the glob
     */
    private Glob(String text) {
        this.text = text;
    }

    /**
     * A glob as a regular expression.
     *
     * @param text the glob
     * @return the regular expression
     */
    static String regexOf(String text) {
        Glob glob = new Glob(text);
        StringBuilder regex = new StringBuilder();
        while (glob.at < text.length()) {
            regex.append(glob.next());
        }
        return regex.toString();
    }

    /**
     * Reads one part of the glob.
     *
     * @return its regular expression
     */
    private String next() {
        if (text.startsWith("**/", at)) {
            at += 3;
            return "(?:.*/)?";
        }
        if (text.startsWith("**", at)) {
            at += 2;
            return ".*";
        }
        char c = text.charAt(at);
        if (c == Scan.BACKSLASH && at + 1 < text.length()) {
            return literal(member());
        }
        at++;
        return switch (c) {
            case '*' -> "[^/]*";
            case '?' -> "[^/]";
            case '[' -> characterClass();
            case Scan.BACKSLASH -> NOTHING;
            default -> literal(c);
        };
    }

    /**
     * Reads a class such as {@code [a-c]} or {@code [!a]}, after its first bracket. A closing
     * bracket that comes first is one of its characters. A class with no end matches nothing.
     *
     * @return its regular expression
     */
    private String characterClass() {
        boolean negated = text.startsWith("!", at) || text.startsWith("^", at);
        at += negated ? 1 : 0;
        StringBuilder members = new StringBuilder();
        int first = at;
        while (at < text.length() && (at == first || text.charAt(at) != ']')) {
            char low = member();
            char high = low;
            if (text.startsWith("-", at) && at + 1 < text.length() && text.charAt(at + 1) != ']') {
                at++;
                high = member();
            }
            if (low <= high) {
                members.append(literal(low)).append('-').append(literal(high));
            }
        }
        if (at >= text.length()) {
            return NOTHING;
        }
        at++;
        if (negated) {
            return "[^/" + members + "]";
        }
        return members.isEmpty() ? NOTHING : "(?!/)[" + members + "]";
    }

    /**
     * Reads one character of a class. A backslash takes the next one as it is.
     *
     * @return the character
     */
    private char member() {
        if (text.charAt(at) == Scan.BACKSLASH && at + 1 < text.length()) {
            at++;
        }
        char c = text.charAt(at);
        at++;
        return c;
    }

    /**
     * One character as a regular expression, in a class or outside one.
     *
     * @param c the character
     * @return for example {@code \x{2e}} for a dot
     */
    private static String literal(char c) {
        return String.format("\\x{%x}", (int) c);
    }
}
