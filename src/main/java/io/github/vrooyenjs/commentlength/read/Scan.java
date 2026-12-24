package io.github.vrooyenjs.commentlength.read;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * A file's text as a scanner reads it. It keeps the comments the scanner finds, and a copy of the
 * text with each comment and string blanked out. That copy shows the code around a comment.
 */
final class Scan {

    /** The star at the start of each line of a block comment, with the space after it. */
    private static final Pattern LEADING_STAR = Pattern.compile("(?m)^\\s*\\*? ?");

    /** A line break. */
    static final char NEWLINE = '\n';

    /** A backslash, which escapes the next character. */
    static final char BACKSLASH = '\\';

    /** A single quote. */
    static final char SINGLE_QUOTE = '\'';

    /** A double quote. */
    static final char DOUBLE_QUOTE = '"';

    /** The text. */
    private final String source;

    /** The text with comments and strings blanked out; line breaks stay. */
    private final char[] masked;

    /** Where each line starts in the text. */
    private final int[] lineStarts;

    /** The comments, in the order the scanner finds them. */
    private final List<RawComment> comments = new ArrayList<>();

    /** The blanked text as a string, made when a reader asks for it. */
    private String codeText = "";

    /** True when the blanked text has changed since it was last made as a string. */
    private boolean changed = true;

    /**
     * Starts a scan of a text.
     *
     * @param text the text
     */
    Scan(String text) {
        this.source = text;
        this.masked = text.toCharArray();
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == NEWLINE) {
                starts.add(i + 1);
            }
        }
        this.lineStarts = starts.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Blanks a part of the text out of the code, but keeps its line breaks.
     *
     * @param start the first character
     * @param end the character after the last
     */
    void blank(int start, int end) {
        for (int i = Math.max(0, start); i < Math.min(end, masked.length); i++) {
            if (masked[i] != '\n' && masked[i] != '\r') {
                masked[i] = ' ';
            }
        }
        changed = true;
    }

    /**
     * Records a comment and blanks it out of the code.
     *
     * @param start where it starts
     * @param end where it ends
     * @param lineComment true if it runs to the end of its line
     * @param doc true for a doc comment
     * @param body its words, without markers
     */
    void comment(int start, int end, boolean lineComment, boolean doc, String body) {
        blank(start, end);
        comments.add(new RawComment(start, end, lineComment, doc, body));
    }

    /**
     * The code: the text with comments and strings blanked out.
     *
     * @return the code
     */
    String code() {
        if (changed) {
            codeText = String.valueOf(masked);
            changed = false;
        }
        return codeText;
    }

    /**
     * The line a place in the text is on.
     *
     * @param offset the place
     * @return the line, from 1
     */
    int line(int offset) {
        int low = 0;
        int high = lineStarts.length - 1;
        while (low < high) {
            int middle = (low + high + 1) >>> 1;
            if (lineStarts[middle] <= offset) {
                low = middle;
            } else {
                high = middle - 1;
            }
        }
        return low + 1;
    }

    /**
     * Whether only space comes before a place on its line, so that a comment there fills its line.
     *
     * @param offset the place
     * @return true if no code is before it on its line
     */
    boolean startsLine(int offset) {
        for (int i = lineStarts[line(offset) - 1]; i < offset; i++) {
            if (!Character.isWhitespace(masked[i])) {
                return false;
            }
        }
        return true;
    }

    /**
     * The first character of code at or after a place.
     *
     * @param from the place
     * @return its place, or the length of the text if no code follows
     */
    int nextCode(int from) {
        int i = from;
        while (i < masked.length && Character.isWhitespace(masked[i])) {
            i++;
        }
        return i;
    }

    /**
     * The last character of code before a place.
     *
     * @param before the place
     * @return the character, or 0 if no code comes before it
     */
    char lastCode(int before) {
        for (int i = before - 1; i >= 0; i--) {
            if (!Character.isWhitespace(masked[i])) {
                return masked[i];
            }
        }
        return 0;
    }

    /**
     * The comments, with line comments that fill lines that follow each other joined into one run.
     * A comment after code on its line stands alone.
     *
     * @return the runs, in the order of the text
     */
    List<List<RawComment>> runs() {
        List<RawComment> sorted = new ArrayList<>(comments);
        sorted.sort(Comparator.comparingInt(RawComment::start));
        List<List<RawComment>> runs = new ArrayList<>();
        RawComment last = null;
        for (RawComment comment : sorted) {
            boolean joins =
                    last != null
                            && last.lineComment()
                            && comment.lineComment()
                            && startsLine(last.start())
                            && startsLine(comment.start())
                            && line(comment.start()) == line(last.start()) + 1;
            if (joins) {
                runs.getLast().add(comment);
            } else {
                runs.add(new ArrayList<>(List.of(comment)));
            }
            last = comment;
        }
        return runs;
    }

    /**
     * The words of a run, one comment to a line.
     *
     * @param run the run
     * @return the words
     */
    static String words(List<RawComment> run) {
        return String.join("\n", run.stream().map(RawComment::body).toList()).strip();
    }

    /**
     * A block comment's words, without the star at the start of each line.
     *
     * @param inside the text between its markers
     * @return the words
     */
    static String blockWords(String inside) {
        return LEADING_STAR.matcher(inside).replaceAll("").strip();
    }

    /**
     * Records a block comment between a slash-star and a star-slash, as another comment. One with
     * no star-slash runs to the end of the text.
     *
     * @param start where its slash-star is
     * @return where it ends
     */
    int blockComment(int start) {
        int close = source.indexOf("*/", start + 2);
        int bodyEnd = close < 0 ? source.length() : close;
        int end = close < 0 ? source.length() : close + 2;
        comment(start, end, false, false, blockWords(source.substring(start + 2, bodyEnd)));
        return end;
    }

    /**
     * Records a block comment. One that opens with exactly two stars, as in {@code /** *}{@code /},
     * is a doc comment.
     *
     * @param start where its slash-star is
     * @return where it ends
     */
    int docComment(int start) {
        int close = source.indexOf("*/", start + 2);
        int bodyStart = start + 3;
        int bodyEnd = close < 0 ? source.length() : close;
        boolean doc =
                source.startsWith("/**", start)
                        && bodyStart < bodyEnd
                        && source.charAt(bodyStart) != '*';
        if (!doc) {
            return blockComment(start);
        }
        int end = close < 0 ? source.length() : close + 2;
        comment(start, end, false, true, blockWords(source.substring(bodyStart, bodyEnd)));
        return end;
    }

    /**
     * Where the line that holds a place ends.
     *
     * @param from the place
     * @return the place of its line break, or the length of the text
     */
    int lineEnd(int from) {
        int end = source.indexOf('\n', from);
        return end < 0 ? source.length() : end;
    }
}
