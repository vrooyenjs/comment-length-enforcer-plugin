package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the comment blocks of JSON with comments, as in an Azure ARM template or a {@code
 * tsconfig.json}. It skips strings, so that a {@code //} in a URL is not a comment. Plain JSON has
 * no comments, so none are found in it.
 */
final class JsonComments {

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     */
    private JsonComments(String text) {
        this.scan = new Scan(text);
        this.text = text;
    }

    /**
     * The comment blocks of a JSON file. Line comments on lines that follow each other are one
     * block. Each is another comment: JSON has no doc comments.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text) {
        JsonComments reader = new JsonComments(text);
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
        if (c == '/' && next == '/') {
            int end = scan.lineEnd(i);
            scan.comment(i, end, true, false, text.substring(i + 2, end).strip());
            return end;
        }
        if (c == '/' && next == '*') {
            return scan.blockComment(i);
        }
        if (c == Scan.DOUBLE_QUOTE) {
            return quoted(i);
        }
        return i + 1;
    }

    /**
     * Skips a string. A backslash escapes the next character.
     *
     * @param i where its opening quote is
     * @return where it ends
     */
    private int quoted(int i) {
        int j = i + 1;
        while (j < text.length()
                && text.charAt(j) != Scan.DOUBLE_QUOTE
                && text.charAt(j) != Scan.NEWLINE) {
            j += text.charAt(j) == Scan.BACKSLASH ? 2 : 1;
        }
        scan.blank(i + 1, j);
        return Math.min(j + 1, text.length());
    }
}
