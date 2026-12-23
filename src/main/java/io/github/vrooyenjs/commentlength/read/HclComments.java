package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the comment blocks of an HCL file, such as a Terraform {@code .tf} file. It reads {@code
 * #}, {@code //} and block comments. It skips strings, with their {@code ${}} and {@code %{}}
 * templates, and heredocs, so that a {@code #} in a script is not a comment.
 */
final class HclComments {

    /** The opening of a heredoc, such as {@code <<EOT} or {@code <<-EOT}, with its marker. */
    private static final Pattern HEREDOC_START =
            Pattern.compile("<<-?([A-Za-z_][\\w-]*)[ \\t]*\\r?\\n");

    /** The marker of a hash comment. */
    private static final char HASH = '#';

    /** A comment that tells a linter or a scanner to skip a rule, not prose. */
    private static final Pattern DIRECTIVE =
            Pattern.compile("^(?:tflint-ignore|tfsec:ignore|trivy:ignore|checkov:skip|kics-scan)");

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
    private HclComments(String text) {
        this.scan = new Scan(text);
        this.text = text;
    }

    /**
     * The comment blocks of an HCL file. Line comments on lines that follow each other are one
     * block, whichever of {@code #} and {@code //} they use. Each is another comment: HCL has no
     * doc comments.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text) {
        HclComments reader = new HclComments(text);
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
        if (c == HASH) {
            return lineComment(i, 1);
        }
        if (c == '/' && next == '/') {
            return lineComment(i, 2);
        }
        if (c == '/' && next == '*') {
            return scan.blockComment(i);
        }
        if (c == Scan.DOUBLE_QUOTE) {
            return string(i + 1);
        }
        if (c == '<' && next == '<') {
            Matcher heredoc = HEREDOC_START.matcher(text).region(i, text.length());
            if (heredoc.lookingAt()) {
                return heredoc(heredoc.end(), heredoc.group(1));
            }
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
     * Records a line comment, unless it is a directive such as {@code # tflint-ignore: rule}.
     *
     * @param i where its marker starts
     * @param marker how long its marker is
     * @return where it ends
     */
    private int lineComment(int i, int marker) {
        int end = scan.lineEnd(i);
        String body = text.substring(i + marker, end).strip();
        if (DIRECTIVE.matcher(body).find()) {
            scan.blank(i, end);
        } else {
            scan.comment(i, end, true, false, body);
        }
        return end;
    }

    /**
     * Skips a part of a string, up to its closing quote or the next template, such as {@code ${}}
     * or {@code %{}}. A backslash escapes the next character, and a doubled {@code $} or {@code %}
     * before a brace is plain text.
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
            if (c == Scan.DOUBLE_QUOTE || c == Scan.NEWLINE) {
                scan.blank(i, j);
                return j + 1;
            }
            if ((c == '$' || c == '%') && text.startsWith(c + "{", j + 1)) {
                j += 3;
                continue;
            }
            if ((c == '$' || c == '%') && text.startsWith("{", j + 1)) {
                scan.blank(i, j);
                templates.push(new int[] {0});
                return j + 2;
            }
            j++;
        }
        scan.blank(i, j);
        return j;
    }

    /**
     * Skips the body of a heredoc, up to the line that holds only its marker.
     *
     * @param start where the body starts
     * @param marker the marker, such as {@code EOT}
     * @return where the heredoc ends
     */
    private int heredoc(int start, String marker) {
        int lineStart = start;
        while (lineStart < text.length()) {
            int end = scan.lineEnd(lineStart);
            if (text.substring(lineStart, end).strip().equals(marker)) {
                scan.blank(start, lineStart);
                return end;
            }
            lineStart = end + 1;
        }
        scan.blank(start, text.length());
        return text.length();
    }
}
