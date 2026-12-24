package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the comment blocks of a Python file: {@code #} comments and docstrings. It skips strings,
 * f-strings and their fields, a {@code #!} line, the encoding line, and tool directives such as
 * {@code # noqa} and {@code # type:}.
 */
final class PythonComments {

    /** The prefixes a string may have, in lower case. */
    private static final Set<String> PREFIXES =
            Set.of("r", "u", "b", "f", "t", "br", "rb", "fr", "rf", "tr", "rt");

    /** A word of code. */
    private static final Pattern WORD = Pattern.compile("[A-Za-z_][\\w]*");

    /** A comment that is a directive to a tool, not prose. */
    private static final Pattern DIRECTIVE =
            Pattern.compile(
                    "(?i)^(?:type:|noqa\\b|pylint:|pyright:|mypy:|fmt:|isort:|pragma:|ruff:"
                            + "|pyre-|nosec\\b)");

    /** The encoding line, which may be one of the first two lines. */
    private static final Pattern ENCODING = Pattern.compile("coding[:=]");

    /** The start of a class or function's header, with its keyword as group 1. */
    private static final Pattern HEADER =
            Pattern.compile("(?m)^[ \\t]*(?:async[ \\t]+)?(def|class)\\b");

    /** A section of a Google style docstring, such as {@code Args:}, alone on its line. */
    private static final Pattern GOOGLE_SECTION =
            Pattern.compile(
                    "(?i)(Args|Arguments|Parameters|Params|Keyword Args|Keyword Arguments"
                            + "|Other Parameters|Returns?|Yields?|Raises|Exceptions?|Attributes"
                            + "|Methods|Examples?|Notes?|Warnings?|Todo|See Also|References)"
                            + "[ \\t]*:");

    /** A section of a NumPy style docstring, the line before its underline. */
    private static final Pattern NUMPY_SECTION =
            Pattern.compile(
                    "(?i)(Parameters|Other Parameters|Returns|Yields|Receives|Raises|Warns"
                            + "|Attributes|Methods|Examples?|Notes|Warnings|See Also|References)");

    /** The underline of a NumPy style section. */
    private static final Pattern UNDERLINE = Pattern.compile("-{3,}");

    /** A field of a Sphinx docstring, such as {@code :param name:}, with its name as group 1. */
    private static final Pattern FIELD =
            Pattern.compile(
                    "(?i):(param|parameter|arg|argument|key|keyword|type|raises?|except|exception"
                            + "|var|ivar|cvar|vartype|returns?|rtype|yields?|ytype|meta)\\b"
                            + "([^:]*):[ \\t]*(.*)");

    /** The mark that starts a comment. */
    private static final char HASH = '#';

    /** The prompt of a doctest example. */
    private static final String DOCTEST = ">>>";

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /** The kind of each docstring, by where it starts. */
    private final Map<Integer, CommentKind> docKinds = new HashMap<>();

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     */
    private PythonComments(String text) {
        this.scan = new Scan(text);
        this.text = text;
    }

    /**
     * The comment blocks of a Python file. The module's docstring and a class's docstring are type
     * docs, and a function's or method's docstring is a member doc. In a docstring, a section such
     * as {@code Args:}, a NumPy section, a Sphinx field such as {@code :param x:}, or a doctest is
     * a tag, so that the limits count only the text before it.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text) {
        PythonComments reader = new PythonComments(text);
        reader.scanAll();
        List<CommentBlock> blocks = new ArrayList<>();
        for (List<RawComment> run : reader.scan.runs()) {
            RawComment first = run.getFirst();
            CommentKind kind = CommentKind.OTHER;
            String words = Scan.words(run);
            if (first.doc()) {
                kind = reader.docKinds.get(first.start());
                words = docstring(words);
            }
            blocks.add(new CommentBlock(file, reader.scan.line(first.start()), kind, words));
        }
        return blocks;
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
        if (c == HASH) {
            return lineComment(i);
        }
        if (c == Scan.SINGLE_QUOTE || c == Scan.DOUBLE_QUOTE) {
            return string(i, i);
        }
        if (c == Scan.BACKSLASH) {
            return i + 2;
        }
        if (Character.isJavaIdentifierStart(c)) {
            return skipWord(i);
        }
        return i + 1;
    }

    /**
     * Skips a word of code, or a string with a prefix such as {@code f"..."}.
     *
     * @param i where the word starts
     * @return where it ends
     */
    private int skipWord(int i) {
        Matcher word = WORD.matcher(text).region(i, text.length());
        if (!word.lookingAt()) {
            return i + 1;
        }
        int end = word.end();
        boolean quote =
                end < text.length()
                        && (text.charAt(end) == Scan.SINGLE_QUOTE
                                || text.charAt(end) == Scan.DOUBLE_QUOTE);
        if (quote && PREFIXES.contains(word.group().toLowerCase(Locale.ROOT))) {
            return string(end, i);
        }
        return end;
    }

    /**
     * Records a line comment, unless it is a directive or the encoding line.
     *
     * @param i where its {@code #} is
     * @return where it ends
     */
    private int lineComment(int i) {
        int end = scan.lineEnd(i);
        String body = text.substring(i + 1, end).strip();
        boolean encoding = scan.line(i) <= 2 && ENCODING.matcher(body).find();
        if (encoding || DIRECTIVE.matcher(body).lookingAt()) {
            scan.blank(i, end);
        } else {
            scan.comment(i, end, true, false, body);
        }
        return end;
    }

    /**
     * Skips a string, or records it if it is a docstring.
     *
     * @param open where its opening quote is
     * @param start where it starts, at its prefix if it has one
     * @return where it ends
     */
    private int string(int open, int start) {
        char quote = text.charAt(open);
        String prefix = text.substring(start, open).toLowerCase(Locale.ROOT);
        boolean fields = prefix.contains("f") || prefix.contains("t");
        String triple = String.valueOf(quote).repeat(3);
        boolean multiline = text.startsWith(triple, open);
        int bodyStart = open + (multiline ? 3 : 1);
        int j = bodyStart;
        while (j < text.length()) {
            char c = text.charAt(j);
            if (c == Scan.BACKSLASH) {
                j += 2;
            } else if (multiline ? text.startsWith(triple, j) : c == quote || c == '\n') {
                break;
            } else if (fields && c == '{') {
                j = j + 1 < text.length() && text.charAt(j + 1) == '{' ? j + 2 : skipField(j + 1);
            } else {
                j++;
            }
        }
        int bodyEnd = Math.min(j, text.length());
        boolean closed = bodyEnd < text.length() && text.charAt(bodyEnd) != '\n';
        int end = closed ? bodyEnd + (multiline ? 3 : 1) : bodyEnd;
        CommentKind kind = fields || prefix.contains("b") ? null : docKind(start, end);
        if (kind != null) {
            docKinds.put(start, kind);
            String body = text.substring(bodyStart, bodyEnd);
            scan.comment(start, end, false, true, body.replaceAll("(?m)^[ \\t]+", "").strip());
        } else {
            scan.blank(bodyStart, bodyEnd);
        }
        return end;
    }

    /**
     * Skips a replacement field of an f-string, which may hold strings of its own.
     *
     * @param i where its expression starts, after its opening brace
     * @return where it ends, after its closing brace
     */
    private int skipField(int i) {
        int depth = 0;
        int j = i;
        while (j < text.length()) {
            char c = text.charAt(j);
            if (c == Scan.SINGLE_QUOTE || c == Scan.DOUBLE_QUOTE) {
                j = string(j, j);
            } else if (Character.isJavaIdentifierStart(c)) {
                j = skipWord(j);
            } else if (c == '}' && depth == 0) {
                return j + 1;
            } else if (c == ':' && depth == 0) {
                return skipFormat(j + 1);
            } else {
                depth += "([{".indexOf(c) >= 0 ? 1 : ")]}".indexOf(c) >= 0 ? -1 : 0;
                j++;
            }
        }
        return j;
    }

    /**
     * Skips the format of a replacement field, such as {@code '>10}. Its quotes are plain text, and
     * it may hold fields of its own.
     *
     * @param i where the format starts, after its colon
     * @return where the field ends, after its closing brace
     */
    private int skipFormat(int i) {
        int j = i;
        while (j < text.length() && text.charAt(j) != '}') {
            j = text.charAt(j) == '{' ? skipField(j + 1) : j + 1;
        }
        return Math.min(j + 1, text.length());
    }

    /**
     * What kind of doc a string is, if it is a docstring: a statement of its own that comes first
     * in the module, or right after the header of a class or function.
     *
     * @param start where the string starts
     * @param end where it ends
     * @return a type doc for a module or a class, a member doc for a function, or null if the
     *     string is not a docstring
     */
    private CommentKind docKind(int start, int end) {
        String rest = text.substring(end, scan.lineEnd(end)).strip();
        if (!rest.isEmpty() && rest.charAt(0) != HASH && rest.charAt(0) != ';') {
            return null;
        }
        char before = scan.lastCode(start);
        if (before == 0) {
            return CommentKind.TYPE_DOC;
        }
        String header = before == ':' ? headerOf(start) : null;
        if (header == null) {
            return null;
        }
        return "def".equals(header) ? CommentKind.MEMBER_DOC : CommentKind.TYPE_DOC;
    }

    /**
     * The header of the class or function whose body a docstring opens.
     *
     * @param start where the docstring starts
     * @return the header's keyword, {@code def} or {@code class}, or null if it opens no body
     */
    private String headerOf(int start) {
        String code = scan.code();
        Matcher matcher = HEADER.matcher(code).region(0, start);
        int from = -1;
        String keyword = null;
        while (matcher.find()) {
            from = matcher.end();
            keyword = matcher.group(1);
        }
        if (keyword == null) {
            return null;
        }
        int depth = 0;
        for (int i = from; i < start; i++) {
            char c = code.charAt(i);
            if (c == ':' && depth == 0) {
                return scan.nextCode(i + 1) == start ? keyword : null;
            }
            depth += "([{".indexOf(c) >= 0 ? 1 : ")]}".indexOf(c) >= 0 ? -1 : 0;
        }
        return null;
    }

    /**
     * A docstring's words, with each section, field or doctest as a tag.
     *
     * @param words the docstring as written
     * @return the words
     */
    static String docstring(String words) {
        String[] lines = words.split("\\R", -1);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            Matcher field = FIELD.matcher(line);
            boolean underlined = i + 1 < lines.length && UNDERLINE.matcher(lines[i + 1]).matches();
            if (underlined && NUMPY_SECTION.matcher(line).matches()) {
                out.add(tag(line));
                i++;
            } else if (GOOGLE_SECTION.matcher(line).matches()) {
                out.add(tag(line.substring(0, line.indexOf(':'))));
            } else if (field.matches()) {
                out.add((tag(field.group(1)) + field.group(2) + " " + field.group(3)).strip());
            } else if (line.startsWith(DOCTEST)) {
                out.add("@example " + line);
            } else {
                out.add(line);
            }
        }
        return String.join("\n", out).strip();
    }

    /**
     * A section's name as a tag.
     *
     * @param name the name, such as {@code See Also}
     * @return the tag, such as {@code @seealso}
     */
    private static String tag(String name) {
        return "@" + name.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }
}
