package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the comment blocks of a YAML file. A {@code #} starts a comment only at the start of a line
 * or after a space, and never inside a quoted string or a {@code |} or {@code >} block scalar.
 */
final class YamlComments {

    /**
     * The end of a line's code that starts a block scalar, such as {@code key: |} or {@code - >-}.
     */
    private static final Pattern BLOCK_SCALAR = Pattern.compile("(?:^|[\\s:])[|>][0-9+-]*$");

    /** The marks of list entries and keys, or of a document, before the value on a line. */
    private static final Pattern ENTRY_MARKS = Pattern.compile("[\\s?-]*");

    /** The mark of one list entry or key, with the space after it. */
    private static final Pattern ENTRY = Pattern.compile("[?-]\\s+");

    /** A block scalar that is an entry itself, not the value of a key in it. */
    private static final Pattern SCALAR_ENTRY =
            Pattern.compile("(?:[!&]\\S*\\s+)*[|>][0-9+-]*\\s*");

    /** The characters in a flow collection after which a value starts. */
    private static final String FLOW_VALUE_AFTER = ",[{?";

    /**
     * The tags and anchors at the end of a line's code, such as CloudFormation's {@code !Sub} or
     * {@code &name}, after which a quote still opens a string.
     */
    private static final Pattern NODE_PROPERTIES = Pattern.compile("(?:(?:^|\\s+)[!&]\\S*)+$");

    /** A comment that tells an editor which schema to use, not prose. */
    private static final String SCHEMA_DIRECTIVE = "yaml-language-server:";

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /** The quote of the string that is open, or 0 if none is. */
    private char quote;

    /** How many flow collections, in brackets or braces, are open. */
    private int flowDepth;

    /** The indent of the key or entry that holds the open block scalar, or -1 if none is open. */
    private int blockIndent = -1;

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     */
    private YamlComments(String text) {
        this.scan = new Scan(text);
        this.text = text;
    }

    /**
     * The comment blocks of a YAML file. Whole-line comments on lines that follow each other are
     * one block. Each is another comment: YAML has no doc comments.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text) {
        YamlComments reader = new YamlComments(text);
        int start = 0;
        while (start <= text.length()) {
            int end = reader.scan.lineEnd(start);
            reader.line(start, end);
            start = end + 1;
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
     * Reads one line.
     *
     * @param start where it starts
     * @param end where its line break is
     */
    private void line(int start, int end) {
        String line = text.substring(start, end);
        int indent = line.length() - line.stripLeading().length();
        if (blockIndent >= 0) {
            if (line.isBlank() || indent > blockIndent) {
                scan.blank(start, end);
                return;
            }
            blockIndent = -1;
        }
        int codeEnd = end;
        for (int i = start + indent; i < end; i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                i = inQuote(i, c);
            } else if (c == '#' && (i == start || Character.isWhitespace(text.charAt(i - 1)))) {
                comment(i, end);
                codeEnd = i;
                break;
            } else if ((c == Scan.SINGLE_QUOTE || c == Scan.DOUBLE_QUOTE)
                    && valueStarts(start, i)) {
                quote = c;
            } else {
                flow(start, i, c);
            }
        }
        String code = text.substring(start, codeEnd);
        if (quote == 0 && BLOCK_SCALAR.matcher(code.strip()).find()) {
            blockIndent = scalarIndent(code, indent);
        }
    }

    /**
     * The indent of the key or entry that holds a block scalar. In {@code - run: |} it is that of
     * {@code run}, and in {@code - |} that of the dash.
     *
     * @param code the code of the line that starts the scalar
     * @param from the indent of the line
     * @return the indent
     */
    private static int scalarIndent(String code, int from) {
        int indent = from;
        Matcher entry = ENTRY.matcher(code);
        while (entry.region(indent, code.length()).lookingAt()
                && !SCALAR_ENTRY.matcher(code.substring(entry.end())).matches()) {
            indent = entry.end();
        }
        return indent;
    }

    /**
     * Notes a bracket or a brace that opens or closes a flow collection.
     *
     * @param start where the line starts
     * @param i where the character is
     * @param c the character
     */
    private void flow(int start, int i, char c) {
        if ((c == '[' || c == '{') && valueStarts(start, i)) {
            flowDepth++;
        } else if ((c == ']' || c == '}') && flowDepth > 0) {
            flowDepth--;
        }
    }

    /**
     * Reads a character of a quoted string, and closes the string at its closing quote. Two single
     * quotes in a single-quoted string are one quote, and a backslash escapes in a double-quoted
     * one.
     *
     * @param i where the character is
     * @param c the character
     * @return where the last character it read is
     */
    private int inQuote(int i, char c) {
        boolean pair = i + 1 < text.length() && text.charAt(i + 1) == quote;
        if (quote == Scan.DOUBLE_QUOTE && c == Scan.BACKSLASH
                || quote == Scan.SINGLE_QUOTE && c == quote && pair) {
            scan.blank(i, i + 2);
            return i + 1;
        }
        if (c == quote) {
            quote = 0;
        } else {
            scan.blank(i, i + 1);
        }
        return i;
    }

    /**
     * Whether a value can start at a place, so that a quote there opens a string. A quote inside
     * plain words, such as {@code it's} or {@code well, 'tis}, does not.
     *
     * @param start where the line starts
     * @param i the place
     * @return true if a value can start there
     */
    private boolean valueStarts(int start, int i) {
        String before =
                NODE_PROPERTIES.matcher(text.substring(start, i).stripTrailing()).replaceFirst("");
        if (ENTRY_MARKS.matcher(before).matches()) {
            return true;
        }
        char last = before.charAt(before.length() - 1);
        return last == ':' || flowDepth > 0 && FLOW_VALUE_AFTER.indexOf(last) >= 0;
    }

    /**
     * Records a comment, unless it is a schema directive.
     *
     * @param i where its {@code #} is
     * @param end where its line ends
     */
    private void comment(int i, int end) {
        String body = text.substring(i + 1, end).strip();
        if (body.startsWith(SCHEMA_DIRECTIVE)) {
            scan.blank(i, end);
        } else {
            scan.comment(i, end, true, false, body);
        }
    }
}
