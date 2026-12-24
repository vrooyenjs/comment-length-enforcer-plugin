package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads the {@code <!-- -->} comments of XML and HTML. It skips quoted attribute values and CDATA
 * sections, which hold no comments.
 */
final class MarkupComments {

    /** The marker that opens a comment. */
    private static final String OPEN = "<!--";

    /** The marker that closes a comment. */
    private static final String CLOSE = "-->";

    /** The marker that opens a CDATA section. */
    private static final String CDATA_OPEN = "<![CDATA[";

    /** The marker that closes a CDATA section. */
    private static final String CDATA_CLOSE = "]]>";

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     */
    private MarkupComments(String text) {
        this.scan = new Scan(text);
        this.text = text;
    }

    /**
     * The comment blocks of a file. Each is another comment. One with no closing marker runs to the
     * end of the file.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text) {
        MarkupComments reader = new MarkupComments(text);
        int i = text.indexOf('<');
        while (i >= 0) {
            i = text.indexOf('<', reader.step(i));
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
     * Scans a comment, a CDATA section or a tag.
     *
     * @param i where its {@code <} is
     * @return where it ends
     */
    private int step(int i) {
        if (text.startsWith(OPEN, i)) {
            int start = i + OPEN.length();
            int bodyEnd = closing(CLOSE, start);
            int end = Math.min(bodyEnd + CLOSE.length(), text.length());
            scan.comment(i, end, false, false, Scan.blockWords(text.substring(start, bodyEnd)));
            return end;
        }
        if (text.startsWith(CDATA_OPEN, i)) {
            return closing(CDATA_CLOSE, i + CDATA_OPEN.length());
        }
        boolean tag = i + 1 < text.length() && Character.isLetter(text.charAt(i + 1));
        return tag ? tagEnd(i + 1) : i + 1;
    }

    /**
     * Where a closing marker is.
     *
     * @param marker the marker
     * @param from where to look from
     * @return its place, or the length of the text if there is none
     */
    private int closing(String marker, int from) {
        int close = text.indexOf(marker, from);
        return close < 0 ? text.length() : close;
    }

    /**
     * Skips a tag. A quote opens a value only after {@code =}, and only if a second one closes it.
     *
     * @param from where the name of the tag starts
     * @return the place of its {@code >}, or of a {@code <} outside a value
     */
    private int tagEnd(int from) {
        int i = from;
        char last = 0;
        while (i < text.length() && text.charAt(i) != '>' && text.charAt(i) != '<') {
            char c = text.charAt(i);
            boolean quote = c == Scan.SINGLE_QUOTE || c == Scan.DOUBLE_QUOTE;
            int close = quote && last == '=' ? text.indexOf(c, i + 1) : -1;
            i = Math.max(i, close) + 1;
            last = Character.isWhitespace(c) ? last : c;
        }
        return i;
    }
}
