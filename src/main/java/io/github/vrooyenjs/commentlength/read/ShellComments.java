package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the comment blocks of a shell script, such as a Bash script. It skips strings, here-docs,
 * {@code $#} and {@code ${#name}}, a {@code #!} line, and {@code shellcheck} directives.
 */
final class ShellComments {

    /** The start of a here-doc, with its delimiter, quoted or not, as group 2. */
    private static final Pattern HERE_DOC =
            Pattern.compile(
                    "<<(-?)[ \\t]*(?:'([^']+)'|\"([^\"]+)\"|\\\\?([^\\s;&|<>()'\"#][^\\s;&|<>()'\"]*))");

    /** A comment that is a ShellCheck directive, not prose. */
    private static final Pattern DIRECTIVE = Pattern.compile("^shellcheck\\s");

    /** The start of a function's declaration, in either form. */
    private static final Pattern FUNCTION =
            Pattern.compile("function\\s+[\\w:.-]+|[\\w:.-]+\\s*\\(\\s*\\)");

    /**
     * A section of a function's doc, as in the Google shell style guide, such as {@code
     * Arguments:}.
     */
    private static final Pattern SECTION =
            Pattern.compile("(?im)^(Globals|Arguments|Outputs|Returns):[ \\t]*");

    /** The characters after which a {@code #} starts a comment. */
    private static final String COMMENT_AFTER = ";|&()<>";

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /**
     * The here-docs that start on the current line: each delimiter, and whether tabs may indent it.
     */
    private final List<String[]> hereDocs = new ArrayList<>();

    /** For each {@code $()} that a string has opened: how many parentheses are open in it. */
    private final Deque<int[]> substitutions = new ArrayDeque<>();

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     */
    private ShellComments(String text) {
        this.scan = new Scan(text);
        this.text = text;
    }

    /**
     * The comment blocks of a shell script. The comment that opens a script is a type doc. A
     * comment right above a function is a member doc, in which a section such as {@code Arguments:}
     * is a tag, so that the limits count only the text before it.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text) {
        ShellComments reader = new ShellComments(text);
        reader.scanAll();
        List<CommentBlock> blocks = new ArrayList<>();
        for (List<RawComment> run : reader.scan.runs()) {
            String words = Scan.words(run);
            CommentKind kind = reader.kindOf(run);
            if (kind != CommentKind.OTHER) {
                words = SECTION.matcher(words).replaceAll(m -> "@" + lower(m.group(1)) + " ");
            }
            blocks.add(
                    new CommentBlock(
                            file, reader.scan.line(run.getFirst().start()), kind, words.strip()));
        }
        return blocks;
    }

    /**
     * A word in lower case.
     *
     * @param word the word
     * @return it in lower case
     */
    private static String lower(String word) {
        return word.toLowerCase(Locale.ROOT);
    }

    /** Scans the whole text for comments. */
    private void scanAll() {
        int i = 0;
        if (text.startsWith("#!")) {
            i = scan.lineEnd(0);
            scan.blank(0, i);
        }
        while (i < text.length()) {
            i = step(i);
        }
    }

    /**
     * Scans one token of code.
     *
     * @param i where it starts
     * @return where the next one starts
     */
    private int step(int i) {
        char c = text.charAt(i);
        char next = i + 1 < text.length() ? text.charAt(i + 1) : 0;
        int end;
        if (c == '\n' && !hereDocs.isEmpty()) {
            end = hereDocBodies(i + 1);
        } else if (c == '#' && (i == 0 || startsComment(text.charAt(i - 1)))) {
            end = lineComment(i);
        } else if (c == '\\' || c == '$' && next == '#') {
            end = i + 2;
        } else if (c == Scan.SINGLE_QUOTE) {
            end = quoted(i, c, false);
        } else if (c == Scan.DOUBLE_QUOTE) {
            end = string(i + 1);
        } else if (c == '$' && next == '\'') {
            end = quoted(i + 1, '\'', true);
        } else if (c == '$' && next == '{') {
            end = braces(i + 1);
        } else if (c == '<' && next == '<') {
            end = hereDoc(i);
        } else if (c == '(' || c == ')') {
            end = parenthesis(i, c);
        } else {
            end = i + 1;
        }
        return end;
    }

    /**
     * Whether a {@code #} after a character starts a comment, rather than sitting inside a word.
     *
     * @param before the character before it
     * @return true if it starts a comment
     */
    private static boolean startsComment(char before) {
        return Character.isWhitespace(before) || COMMENT_AFTER.indexOf(before) >= 0;
    }

    /**
     * Records a line comment, unless it is a directive.
     *
     * @param i where its {@code #} is
     * @return where it ends
     */
    private int lineComment(int i) {
        int end = scan.lineEnd(i);
        String body = text.substring(i + 1, end).strip();
        if (DIRECTIVE.matcher(body).lookingAt()) {
            scan.blank(i, end);
        } else {
            scan.comment(i, end, true, false, body);
        }
        return end;
    }

    /**
     * Skips a string in quotes.
     *
     * @param i where its opening quote is
     * @param quote the quote
     * @param escapes true if a backslash escapes the next character
     * @return where it ends
     */
    private int quoted(int i, char quote, boolean escapes) {
        int j = i + 1;
        while (j < text.length() && text.charAt(j) != quote) {
            j += escapes && text.charAt(j) == '\\' ? 2 : 1;
        }
        scan.blank(i + 1, j);
        return Math.min(j + 1, text.length());
    }

    /**
     * Skips a part of a double-quoted string, up to its closing quote or the next {@code $()},
     * which holds code. A backslash escapes the next character.
     *
     * @param i where the part starts
     * @return where the part ends
     */
    private int string(int i) {
        int j = i;
        while (j < text.length() && text.charAt(j) != Scan.DOUBLE_QUOTE) {
            if (text.startsWith("${", j)) {
                j = braces(j + 1);
            } else if (text.startsWith("$(", j)) {
                int end = arithmeticEnd(j + 1);
                if (end < 0) {
                    scan.blank(i, j);
                    substitutions.push(new int[] {0});
                    return j + 2;
                }
                j = end;
            } else {
                j += text.charAt(j) == Scan.BACKSLASH ? 2 : 1;
            }
        }
        scan.blank(i, j);
        return Math.min(j + 1, text.length());
    }

    /**
     * Reads a parenthesis of code. One that closes a {@code $()} in a string goes back to the
     * string, and an expression in two of them, such as {@code ((a << 2))}, is skipped.
     *
     * @param i where it is
     * @param c the parenthesis
     * @return where the next token starts
     */
    private int parenthesis(int i, char c) {
        int end = arithmeticEnd(i);
        if (end >= 0) {
            return end;
        }
        if (!substitutions.isEmpty()) {
            int[] open = substitutions.element();
            if (c == ')' && open[0] == 0) {
                substitutions.pop();
                return string(i + 1);
            }
            open[0] += c == '(' ? 1 : -1;
        }
        return i + 1;
    }

    /**
     * Where an arithmetic expression ends. It is in two parentheses, which close together.
     *
     * @param i where its first parenthesis may be
     * @return where it ends, or -1 if none starts there
     */
    private int arithmeticEnd(int i) {
        if (!text.startsWith("((", i)) {
            return -1;
        }
        int depth = 1;
        int j = i + 2;
        while (j < text.length() && depth > 0) {
            char c = text.charAt(j);
            depth += c == '(' ? 1 : c == ')' ? -1 : 0;
            j++;
        }
        return text.startsWith(")", j) ? j + 1 : -1;
    }

    /**
     * Skips a parameter in braces, such as {@code ${#name}} or {@code ${name#prefix}}. It may hold
     * a string.
     *
     * @param i where its opening brace is
     * @return where it ends
     */
    private int braces(int i) {
        int depth = 0;
        int j = i;
        do {
            char c = text.charAt(j);
            depth += c == '{' ? 1 : c == '}' ? -1 : 0;
            j = c == Scan.DOUBLE_QUOTE ? quoted(j, c, true) : j + (c == Scan.BACKSLASH ? 2 : 1);
        } while (depth > 0 && j < text.length());
        scan.blank(i + 1, j - 1);
        return Math.min(j, text.length());
    }

    /**
     * Notes a here-doc, whose body starts on the next line. A {@code <<<} here-string is not one.
     *
     * @param i where its {@code <<} is
     * @return where its delimiter ends
     */
    private int hereDoc(int i) {
        if (text.startsWith("<<<", i)) {
            return i + 3;
        }
        Matcher matcher = HERE_DOC.matcher(text).region(i, text.length());
        if (!matcher.lookingAt()) {
            return i + 2;
        }
        String delimiter =
                matcher.group(2) != null
                        ? matcher.group(2)
                        : matcher.group(3) != null ? matcher.group(3) : matcher.group(4);
        hereDocs.add(new String[] {delimiter, matcher.group(1)});
        return matcher.end();
    }

    /**
     * Skips the bodies of the here-docs that started on the line before.
     *
     * @param from where the first body starts
     * @return where the last delimiter line ends
     */
    private int hereDocBodies(int from) {
        int at = from;
        int last = text.length();
        for (String[] hereDoc : hereDocs) {
            boolean tabs = !hereDoc[1].isEmpty();
            last = text.length();
            while (at < text.length()) {
                int end = scan.lineEnd(at);
                String line = text.substring(at, end).replace("\r", "");
                at = end + 1;
                if ((tabs ? line.replaceFirst("^\\t+", "") : line).equals(hereDoc[0])) {
                    last = end;
                    break;
                }
            }
        }
        hereDocs.clear();
        scan.blank(from, last);
        return last;
    }

    /**
     * What kind of comment a run is: a member doc right above a function, a type doc at the start
     * of the script, or another comment.
     *
     * @param run the run
     * @return the kind
     */
    private CommentKind kindOf(List<RawComment> run) {
        int start = run.getFirst().start();
        if (!scan.startsLine(start)) {
            return CommentKind.OTHER;
        }
        String code = scan.code();
        int end = run.getLast().end();
        int next = scan.nextCode(end);
        if (next < code.length()
                && scan.line(next) == scan.line(end) + 1
                && FUNCTION.matcher(code).region(next, code.length()).lookingAt()) {
            return CommentKind.MEMBER_DOC;
        }
        return scan.lastCode(start) == 0 ? CommentKind.TYPE_DOC : CommentKind.OTHER;
    }
}
