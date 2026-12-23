package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Reads the comment blocks of an Azure Bicep file. It reads {@code //} and block comments. It skips
 * {@code '...'} strings, with their {@code ${}} templates, and {@code '''...'''} strings, so that a
 * {@code //} in a URL is not a comment. A {@code #disable-next-line} directive is not a comment.
 */
final class BicepComments {

    /** The marker that opens and closes a string that may span lines. */
    private static final String MULTILINE = "'''";

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /** For each template that a string has opened: how many braces are open in it. */
    private final Deque<int[]> templates = new ArrayDeque<>();

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     */
    private BicepComments(String text) {
        this.scan = new Scan(text);
        this.text = text;
    }

    /**
     * The comment blocks of a Bicep file. Line comments on lines that follow each other are one
     * block. Each is another comment.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text) {
        BicepComments reader = new BicepComments(text);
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
     * Scans one token of code.
     *
     * @param i where it starts
     * @return where the next one starts
     */
    private int step(int i) {
        char c = text.charAt(i);
        char next = i + 1 < text.length() ? text.charAt(i + 1) : 0;
        if (c == '/' && next == '/') {
            int end = scan.lineEnd(i);
            scan.comment(i, end, true, false, text.substring(i + 2, end).strip());
            return end;
        }
        if (c == '/' && next == '*') {
            return scan.blockComment(i);
        }
        if (text.startsWith(MULTILINE, i)) {
            int close = text.indexOf(MULTILINE, i + MULTILINE.length());
            int end = close < 0 ? text.length() : close;
            scan.blank(i + MULTILINE.length(), end);
            return Math.min(end + MULTILINE.length(), text.length());
        }
        if (c == Scan.SINGLE_QUOTE) {
            return string(i + 1);
        }
        if (!templates.isEmpty() && (c == '{' || c == '}')) {
            int[] open = templates.peek();
            if (c == '}' && open[0] == 0) {
                templates.pop();
                return string(i + 1);
            }
            open[0] += c == '{' ? 1 : -1;
        }
        return i + 1;
    }

    /**
     * Skips a part of a string, up to its closing quote or the next template, such as {@code
     * ${name}}. A backslash escapes the next character.
     *
     * @param i where the part starts
     * @return where the part ends
     */
    private int string(int i) {
        int j = i;
        while (j < text.length()) {
            char c = text.charAt(j);
            if (c == Scan.BACKSLASH) {
                j += 2;
                continue;
            }
            if (c == Scan.SINGLE_QUOTE || c == Scan.NEWLINE) {
                scan.blank(i, j);
                return j + 1;
            }
            if (c == '$' && text.startsWith("{", j + 1)) {
                scan.blank(i, j);
                templates.push(new int[] {0});
                return j + 2;
            }
            j++;
        }
        scan.blank(i, j);
        return j;
    }
}
