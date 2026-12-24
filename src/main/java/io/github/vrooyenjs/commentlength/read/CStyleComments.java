package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the block comments, and if asked the {@code //} comments, of a file in a C-like syntax,
 * such as Groovy, a Jenkinsfile, Java snippets, CSS, SCSS or Less. It skips strings, so that a
 * {@code /*} in {@code 'target/*.jar'} or a {@code //} in a {@code sh '''...'''} script is not a
 * comment.
 */
final class CStyleComments {

    /** An unquoted CSS {@code url(...)}, which may hold a {@code //}. */
    private static final Pattern URL = Pattern.compile("url\\(\\s*[^'\"\\s)][^)]*\\)");

    /** The characters after which a slash starts a Groovy string, not a division. */
    private static final String SLASHY_AFTER_CHARS = "(,=:[?&|!~";

    /** The words after which a slash starts a Groovy string, at the end of the code before it. */
    private static final Pattern SLASHY_AFTER =
            Pattern.compile("(?:^|[^\\w.])(?:return|case|in|assert)\\s+$");

    /** How far back to look for a word before a slash. */
    private static final int WORD_REACH = 20;

    /** The marker that opens and closes a triple-quoted string, after its quote. */
    private static final int TRIPLE = 3;

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /** True if {@code //} starts a comment. */
    private final boolean lineComments;

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     * @param lineComments true if {@code //} starts a comment
     */
    private CStyleComments(String text, boolean lineComments) {
        this.scan = new Scan(text);
        this.text = text;
        this.lineComments = lineComments;
    }

    /**
     * The comment blocks of a file. Line comments on lines that follow each other are one block,
     * and a line comment after code stands alone. Each is another comment.
     *
     * @param file the file
     * @param text its text
     * @param lineComments true if {@code //} starts a comment, as in Groovy but not in CSS
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text, boolean lineComments) {
        CStyleComments reader = new CStyleComments(text, lineComments);
        int i = 0;
        while (i < text.length()) {
            i = reader.step(i);
        }
        List<CommentBlock> blocks = new ArrayList<>();
        for (List<RawComment> run : reader.scan.runs()) {
            blocks.add(
                    new CommentBlock(
                            file,
                            reader.scan.line(run.getFirst().start()),
                            CommentKind.OTHER,
                            Scan.words(run)));
        }
        return blocks;
    }

    /**
     * Scans one token.
     *
     * @param i where it starts
     * @return where the next one starts
     */
    private int step(int i) {
        char c = text.charAt(i);
        char next = i + 1 < text.length() ? text.charAt(i + 1) : 0;
        if (c == '/' && next == '/' && lineComments) {
            int end = scan.lineEnd(i);
            scan.comment(i, end, true, false, text.substring(i + 2, end).strip());
            return end;
        }
        if (c == '/' && next == '*') {
            return scan.blockComment(i);
        }
        if (c == '/' && lineComments && slashyMayStart(i)) {
            return slashy(i);
        }
        if (c == Scan.SINGLE_QUOTE || c == Scan.DOUBLE_QUOTE) {
            String triple = String.valueOf(c).repeat(TRIPLE);
            return text.startsWith(triple, i) ? enclosed(i + TRIPLE, triple) : quoted(i, c);
        }
        if (c == '$' && next == '/') {
            return enclosed(i + 2, "/$");
        }
        if (c == 'u' && (i == 0 || !Character.isJavaIdentifierPart(text.charAt(i - 1)))) {
            Matcher url = URL.matcher(text).region(i, text.length());
            if (url.lookingAt()) {
                scan.blank(i, url.end());
                return url.end();
            }
        }
        return i + 1;
    }

    /**
     * Whether a slash can start a Groovy string: only where a value can start.
     *
     * @param i where the slash is
     * @return true if it can
     */
    private boolean slashyMayStart(int i) {
        return SLASHY_AFTER_CHARS.indexOf(scan.lastCode(i)) >= 0
                || SLASHY_AFTER.matcher(text.substring(Math.max(0, i - WORD_REACH), i)).find();
    }

    /**
     * Skips a Groovy string between slashes, such as {@code ~/a\/b/}. A backslash escapes only a
     * slash. A slash with no closing slash on its line is a division after all.
     *
     * @param i where its opening slash is
     * @return where it ends
     */
    private int slashy(int i) {
        int end = scan.lineEnd(i);
        int close = text.indexOf('/', i + 1);
        while (close >= 0 && close < end && text.charAt(close - 1) == Scan.BACKSLASH) {
            close = text.indexOf('/', close + 1);
        }
        if (close < 0 || close >= end) {
            return i + 1;
        }
        scan.blank(i + 1, close);
        return close + 1;
    }

    /**
     * Skips a string in quotes that ends on its line. A backslash escapes the next character.
     *
     * @param i where its opening quote is
     * @param quote the quote
     * @return where it ends
     */
    private int quoted(int i, char quote) {
        int j = i + 1;
        while (j < text.length() && text.charAt(j) != quote && text.charAt(j) != Scan.NEWLINE) {
            j += text.charAt(j) == Scan.BACKSLASH ? 2 : 1;
        }
        scan.blank(i + 1, j);
        return Math.min(j + 1, text.length());
    }

    /**
     * Skips a string that may span lines, such as {@code '''...'''} or Groovy's {@code $/.../$}, up
     * to its closing marker. A backslash escapes the next character, but in {@code $/.../$} a
     * dollar does.
     *
     * @param start where its text starts, after the opening marker
     * @param close its closing marker
     * @return where it ends
     */
    private int enclosed(int start, String close) {
        char escape = close.endsWith("$") ? '$' : Scan.BACKSLASH;
        int j = start;
        while (j < text.length() && !text.startsWith(close, j)) {
            j += text.charAt(j) == escape ? 2 : 1;
        }
        scan.blank(start, j);
        return Math.min(j + close.length(), text.length());
    }
}
