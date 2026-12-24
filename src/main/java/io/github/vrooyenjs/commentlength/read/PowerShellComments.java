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
 * Reads the comment blocks of a PowerShell file: {@code <# #>} blocks and {@code #} lines. It skips
 * strings and here-strings, {@code #requires} and {@code #region} lines, and a script's signature
 * block. Comment-based help is a doc.
 */
final class PowerShellComments {

    /**
     * A keyword line of comment-based help, such as {@code .SYNOPSIS} or {@code .PARAMETER Name}.
     */
    private static final Pattern HELP_KEYWORD =
            Pattern.compile(
                    "(?im)^\\s*\\.(SYNOPSIS|DESCRIPTION|PARAMETER|EXAMPLE|INPUTS|OUTPUTS|NOTES|LINK"
                            + "|COMPONENT|ROLE|FUNCTIONALITY|FORWARDHELPTARGETNAME"
                            + "|FORWARDHELPCATEGORY|REMOTEHELPRUNSPACE|EXTERNALHELP)\\b[ \\t]*(.*)$");

    /** A line comment that is a directive, not prose. No space comes before its word. */
    private static final Pattern DIRECTIVE =
            Pattern.compile("(?i)^(?:requires|region|endregion)\\b");

    /** The first line of a script's signature block. */
    private static final String SIGNATURE_START = "# SIG # Begin signature block";

    /** The last line of a script's signature block. */
    private static final String SIGNATURE_END = "# SIG # End signature block";

    /** The start of a function's declaration. */
    private static final Pattern FUNCTION = Pattern.compile("(?i)(?:function|filter|workflow)\\b");

    /** The characters after which a {@code #} starts a comment. */
    private static final String COMMENT_AFTER = ";(){}[]|&,=";

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /** For each {@code $()} that a string has opened: how many parentheses are open in it. */
    private final Deque<int[]> substitutions = new ArrayDeque<>();

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     */
    private PowerShellComments(String text) {
        this.scan = new Scan(text);
        this.text = text;
    }

    /**
     * The comment blocks of a PowerShell file. Comment-based help is a doc: a member doc when it is
     * a function's help, and a type doc when it is a script's help. A help's words are its synopsis
     * and description, then each other section as a tag such as {@code @parameter Name}, so that
     * the limits count only the description.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text) {
        PowerShellComments reader = new PowerShellComments(text);
        reader.scanAll();
        List<CommentBlock> blocks = new ArrayList<>();
        for (List<RawComment> run : reader.scan.runs()) {
            String words = Scan.words(run);
            int line = reader.scan.line(run.getFirst().start());
            if (HELP_KEYWORD.matcher(words).find()) {
                CommentKind kind = reader.helpKind(run.getFirst().start(), run.getLast().end());
                blocks.add(new CommentBlock(file, line, kind, help(words)));
            } else {
                blocks.add(new CommentBlock(file, line, CommentKind.OTHER, words));
            }
        }
        return blocks;
    }

    /** Scans the whole text for comments. */
    private void scanAll() {
        int i = 0;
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
        if (c == '<' && next == '#') {
            int close = text.indexOf("#>", i + 2);
            int end = close < 0 ? text.length() : close + 2;
            String inside = text.substring(i + 2, close < 0 ? text.length() : close);
            scan.comment(i, end, false, false, inside.replaceAll("(?m)^[ \\t]+", "").strip());
            return end;
        }
        if (c == '#' && (i == 0 || startsComment(text.charAt(i - 1)))) {
            return lineComment(i);
        }
        if (c == '@' && (next == '"' || next == '\'') && restIsBlank(i + 2)) {
            return hereString(i, next);
        }
        if (c == Scan.SINGLE_QUOTE) {
            return quoted(i);
        }
        if (c == Scan.DOUBLE_QUOTE) {
            return string(i + 1);
        }
        if (!substitutions.isEmpty() && (c == '(' || c == ')')) {
            int[] open = substitutions.element();
            if (c == ')' && open[0] == 0) {
                substitutions.pop();
                return string(i + 1);
            }
            open[0] += c == '(' ? 1 : -1;
        }
        return c == '`' ? i + 2 : i + 1;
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
     * Whether only space follows a place on its line.
     *
     * @param from the place
     * @return true if so
     */
    private boolean restIsBlank(int from) {
        return text.substring(Math.min(from, text.length()), scan.lineEnd(from)).isBlank();
    }

    /**
     * Records a line comment, or skips a directive or a signature block.
     *
     * @param i where its {@code #} is
     * @return where it ends
     */
    private int lineComment(int i) {
        int end = scan.lineEnd(i);
        String line = text.substring(i, end).strip();
        if (line.equals(SIGNATURE_START)) {
            int close = text.indexOf(SIGNATURE_END, end);
            int blockEnd = close < 0 ? text.length() : scan.lineEnd(close);
            scan.blank(i, blockEnd);
            return blockEnd;
        }
        String body = line.substring(1).strip();
        if (DIRECTIVE.matcher(line.substring(1)).lookingAt()) {
            scan.blank(i, end);
        } else {
            scan.comment(i, end, true, false, body);
        }
        return end;
    }

    /**
     * Skips a here-string, which ends at a line that starts with its quote and an {@code @}.
     *
     * @param i where its {@code @} is
     * @param quote its quote
     * @return where it ends
     */
    private int hereString(int i, char quote) {
        int close = text.indexOf("\n" + quote + "@", i + 2);
        int end = close < 0 ? text.length() : close + 3;
        scan.blank(i + 2, end - 2);
        return end;
    }

    /**
     * Skips a string in single quotes.
     *
     * @param i where its opening quote is
     * @return where it ends
     */
    private int quoted(int i) {
        int close = text.indexOf(Scan.SINGLE_QUOTE, i + 1);
        int end = close < 0 ? text.length() : close;
        scan.blank(i + 1, end);
        return Math.min(end + 1, text.length());
    }

    /**
     * Skips a part of a double-quoted string, up to its closing quote or the next {@code $()},
     * which holds code. A backtick escapes the next character.
     *
     * @param i where the part starts
     * @return where the part ends
     */
    private int string(int i) {
        int j = i;
        while (j < text.length() && text.charAt(j) != Scan.DOUBLE_QUOTE) {
            if (text.startsWith("$(", j)) {
                scan.blank(i, j);
                substitutions.push(new int[] {0});
                return j + 2;
            }
            j += text.charAt(j) == '`' ? 2 : 1;
        }
        scan.blank(i, j);
        return Math.min(j + 1, text.length());
    }

    /**
     * What kind of doc a help is. It is a function's help when a function follows it with at most
     * one blank line between, when it opens a body, or when it closes one. Else it is the script's.
     *
     * @param start where the help starts
     * @param end where it ends
     * @return a member doc or a type doc
     */
    private CommentKind helpKind(int start, int end) {
        String code = scan.code();
        int next = scan.nextCode(end);
        boolean function =
                FUNCTION.matcher(code).region(next, code.length()).lookingAt()
                        && scan.line(next) - scan.line(end) <= 2;
        boolean body =
                scan.lastCode(start) == '{' || next < code.length() && code.charAt(next) == '}';
        return function || body ? CommentKind.MEMBER_DOC : CommentKind.TYPE_DOC;
    }

    /**
     * A help's words: its synopsis and description first, then each other section as a tag.
     *
     * @param words the help as written
     * @return the words
     */
    static String help(String words) {
        List<String> description = new ArrayList<>();
        List<String> tags = new ArrayList<>();
        List<String> section = description;
        for (String line : words.split("\\R")) {
            Matcher keyword = HELP_KEYWORD.matcher(line);
            if (!keyword.matches()) {
                section.add(line);
                continue;
            }
            String name = keyword.group(1).toUpperCase(Locale.ROOT);
            String rest = keyword.group(2).strip();
            if (name.equals("SYNOPSIS") || name.equals("DESCRIPTION")) {
                section = description;
                if (!rest.isEmpty()) {
                    section.add(rest);
                }
            } else {
                section = tags;
                tags.add(("@" + name.toLowerCase(Locale.ROOT) + " " + rest).strip());
            }
        }
        String all = String.join("\n", description).strip();
        return tags.isEmpty() ? all : (all + "\n" + String.join("\n", tags)).strip();
    }
}
