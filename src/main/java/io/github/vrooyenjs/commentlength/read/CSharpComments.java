package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the comment blocks of a C# file. It skips strings of each kind, verbatim, interpolated and
 * raw, and character literals and preprocessor lines, so that a {@code //} in a URL is not a
 * comment. A {@code ///} or {@code /** *}{@code /} comment is an XML doc comment.
 */
final class CSharpComments {

    /** The words that may come before a declaration without changing what it declares. */
    private static final Set<String> MODIFIERS =
            Set.of(
                    "public",
                    "private",
                    "protected",
                    "internal",
                    "file",
                    "static",
                    "abstract",
                    "sealed",
                    "partial",
                    "readonly",
                    "ref",
                    "unsafe",
                    "new",
                    "extern");

    /** A word of code. */
    private static final Pattern WORD = Pattern.compile("[A-Za-z_][\\w]*");

    /** The start of a type's declaration, or of a namespace. */
    private static final Pattern TYPE_DECLARATION =
            Pattern.compile("(?:class|struct|interface|enum|record|delegate|namespace)\\b");

    /** An inline reference that stands for a word, such as {@code <see cref="Name"/>}. */
    private static final Pattern REFERENCE =
            Pattern.compile(
                    "<(?:see|seealso|paramref|typeparamref)\\s+\\w+\\s*=\\s*\"([^\"]*)\"\\s*/>");

    /** An element of a doc comment, with its name, attributes and content as groups 1 to 3. */
    private static final Pattern ELEMENT =
            Pattern.compile("(?s)<(\\w+)([^>]*?)(?:/>|>(.*?)</\\1\\s*>)");

    /** The value of an element's attribute, such as the name of a parameter. */
    private static final Pattern ATTRIBUTE = Pattern.compile("\\w+\\s*=\\s*\"([^\"]*)\"");

    /** Two or more blank lines, which the words of a doc keep as one. */
    private static final Pattern BLANK_LINES = Pattern.compile("\\n[ \\t]*(?:\\n[ \\t]*)+\\n");

    /** The elements whose content is the description that the limits count. */
    private static final Set<String> DESCRIPTION = Set.of("summary", "remarks", "para");

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     */
    private CSharpComments(String text) {
        this.scan = new Scan(text);
        this.text = text;
    }

    /**
     * The comment blocks of a C# file. A doc comment before a class, struct, interface, enum,
     * record, delegate or namespace is a type doc, and one before anything else a member doc. In a
     * doc, the limits count only {@code <summary>} and {@code <remarks>}: each other element, such
     * as {@code <param>} or {@code <returns>}, is a tag.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text) {
        CSharpComments reader = new CSharpComments(text);
        reader.scanAll();
        List<CommentBlock> blocks = new ArrayList<>();
        for (List<RawComment> run : reader.scan.runs()) {
            RawComment first = run.getFirst();
            String words = Scan.words(run);
            CommentKind kind = CommentKind.OTHER;
            if (run.stream().anyMatch(RawComment::doc)) {
                kind = reader.kindOf(run.getLast().end());
                words = doc(words);
            }
            blocks.add(new CommentBlock(file, reader.scan.line(first.start()), kind, words));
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
        if (c == '/' && next == '/') {
            return lineComment(i);
        }
        if (c == '/' && next == '*') {
            return blockComment(i);
        }
        if (c == '#' && scan.startsLine(i)) {
            return directive(i);
        }
        if (c == Scan.SINGLE_QUOTE) {
            return character(i);
        }
        if (c == Scan.DOUBLE_QUOTE || (c == '$' || c == '@') && opensString(i)) {
            return string(i);
        }
        if (Character.isJavaIdentifierStart(c)) {
            Matcher word = WORD.matcher(text).region(i, text.length());
            return word.lookingAt() ? word.end() : i + 1;
        }
        return i + 1;
    }

    /**
     * Records a line comment. One that opens with exactly three slashes is a doc comment, and the
     * slashes of one that opens with more are not words.
     *
     * @param i where its marker starts
     * @return where it ends
     */
    private int lineComment(int i) {
        int end = scan.lineEnd(i);
        boolean doc = text.startsWith("///", i) && !text.startsWith("////", i);
        String body = text.substring(Math.min(i + (doc ? 3 : 2), end), end);
        scan.comment(i, end, true, doc, doc ? body.strip() : body.replaceFirst("^/+", "").strip());
        return end;
    }

    /**
     * Records a block comment. One that opens with exactly two stars is a doc comment.
     *
     * @param i where its marker starts
     * @return where it ends
     */
    private int blockComment(int i) {
        int close = text.indexOf("*/", i + 2);
        int end = close < 0 ? text.length() : close + 2;
        int bodyEnd = close < 0 ? text.length() : close;
        boolean doc =
                text.startsWith("/**", i)
                        && i + 3 <= bodyEnd
                        && (i + 3 == bodyEnd || text.charAt(i + 3) != '*');
        int bodyStart = Math.min(doc ? i + 3 : i + 2, bodyEnd);
        scan.comment(i, end, false, doc, Scan.blockWords(text.substring(bodyStart, bodyEnd)));
        return end;
    }

    /**
     * Skips a preprocessor line, such as {@code #region Name}, up to a comment after it.
     *
     * @param i where its {@code #} is
     * @return where it ends
     */
    private int directive(int i) {
        int end = scan.lineEnd(i);
        int comment = text.indexOf("//", i);
        int stop = comment >= 0 && comment < end ? comment : end;
        scan.blank(i, stop);
        return stop;
    }

    /**
     * Skips a character literal, such as {@code '"'} or {@code '\''}.
     *
     * @param i where its opening quote is
     * @return where it ends
     */
    private int character(int i) {
        int j = i + 1;
        while (j < text.length() && text.charAt(j) != '\'' && text.charAt(j) != '\n') {
            j += text.charAt(j) == Scan.BACKSLASH ? 2 : 1;
        }
        scan.blank(i + 1, j);
        return Math.min(j + 1, text.length());
    }

    /**
     * Whether a {@code $} or {@code @} opens a string, as in {@code $"..."} or {@code @"..."},
     * rather than a word such as {@code @class}.
     *
     * @param i where it is
     * @return true if it opens a string
     */
    private boolean opensString(int i) {
        int j = i;
        while (j < text.length() && (text.charAt(j) == '$' || text.charAt(j) == '@')) {
            j++;
        }
        return j < text.length() && text.charAt(j) == Scan.DOUBLE_QUOTE;
    }

    /**
     * Skips a string of any kind, from its {@code $} and {@code @} prefixes.
     *
     * @param i where it starts
     * @return where it ends
     */
    private int string(int i) {
        int dollars = 0;
        boolean verbatim = false;
        int open = i;
        while (text.charAt(open) != Scan.DOUBLE_QUOTE) {
            dollars += text.charAt(open) == '$' ? 1 : 0;
            verbatim |= text.charAt(open) == '@';
            open++;
        }
        int quotes = open;
        while (quotes < text.length() && text.charAt(quotes) == Scan.DOUBLE_QUOTE) {
            quotes++;
        }
        int end =
                quotes - open >= 3 && !verbatim
                        ? raw(open, quotes - open, dollars)
                        : quoted(open, verbatim, dollars > 0);
        scan.blank(open + 1, end - 1);
        return end;
    }

    /**
     * Skips a regular or verbatim string, and the holes of an interpolated one.
     *
     * @param open where its opening quote is
     * @param verbatim true if it opens with {@code @}, so that two quotes are one and lines may
     *     break
     * @param interpolated true if it opens with {@code $}, so that braces hold code
     * @return where it ends
     */
    private int quoted(int open, boolean verbatim, boolean interpolated) {
        int j = open + 1;
        while (j < text.length()) {
            char c = text.charAt(j);
            char next = j + 1 < text.length() ? text.charAt(j + 1) : 0;
            if (c == Scan.DOUBLE_QUOTE && verbatim && next == Scan.DOUBLE_QUOTE
                    || c == Scan.BACKSLASH && !verbatim
                    || interpolated && c == '{' && next == '{') {
                j += 2;
            } else if (c == Scan.DOUBLE_QUOTE) {
                return j + 1;
            } else if (c == '\n' && !verbatim) {
                return j;
            } else if (interpolated && c == '{') {
                j = hole(j + 1, 1);
            } else {
                j++;
            }
        }
        return j;
    }

    /**
     * Skips a raw string, which closes with as many quotes as it opens with.
     *
     * @param open where its first opening quote is
     * @param quotes how many quotes open it
     * @param dollars how many {@code $} open it, which is how many braces open a hole
     * @return where it ends
     */
    private int raw(int open, int quotes, int dollars) {
        String close = "\"".repeat(quotes);
        int j = open + quotes;
        while (j < text.length() && !text.startsWith(close, j)) {
            int braces = 0;
            while (dollars > 0 && j + braces < text.length() && text.charAt(j + braces) == '{') {
                braces++;
            }
            if (dollars > 0 && braces >= dollars) {
                j = hole(j + braces, dollars);
            } else {
                j += Math.max(braces, 1);
            }
        }
        return Math.min(j + quotes, text.length());
    }

    /**
     * Skips the code in a hole of an interpolated string, which may hold strings of its own.
     *
     * @param i where its code starts, after its opening braces
     * @param braces how many braces close it
     * @return where it ends, after its closing braces
     */
    private int hole(int i, int braces) {
        int depth = 0;
        int j = i;
        while (j < text.length()) {
            char c = text.charAt(j);
            if (c == Scan.DOUBLE_QUOTE || (c == '$' || c == '@') && opensString(j)) {
                j = string(j);
            } else if (c == Scan.SINGLE_QUOTE) {
                j = character(j);
            } else if (c == '}' && depth == 0) {
                return Math.min(j + braces, text.length());
            } else {
                depth += c == '{' ? 1 : c == '}' ? -1 : 0;
                j++;
            }
        }
        return j;
    }

    /**
     * What kind of doc a doc comment is, from the code after it.
     *
     * @param end where the comment ends
     * @return a type doc or a member doc
     */
    private CommentKind kindOf(int end) {
        String code = scan.code();
        int at = skipAttributes(code, scan.nextCode(end));
        Matcher word = WORD.matcher(code);
        while (word.region(at, code.length()).lookingAt() && MODIFIERS.contains(word.group())) {
            at = scan.nextCode(word.end());
        }
        return at >= code.length()
                        || TYPE_DECLARATION.matcher(code).region(at, code.length()).lookingAt()
                ? CommentKind.TYPE_DOC
                : CommentKind.MEMBER_DOC;
    }

    /**
     * Skips the attributes before a declaration, such as {@code [Serializable]}.
     *
     * @param code the code
     * @param from where the first may start
     * @return where the declaration starts
     */
    private int skipAttributes(String code, int from) {
        int at = from;
        while (at < code.length() && code.charAt(at) == '[') {
            int depth = 0;
            do {
                char c = code.charAt(at);
                depth += c == '[' ? 1 : c == ']' ? -1 : 0;
                at++;
            } while (depth > 0 && at < code.length());
            at = scan.nextCode(at);
        }
        return at;
    }

    /**
     * A doc comment's words: its summary and remarks first, then each other element as a tag, such
     * as {@code @param name} or {@code @returns}. A reference such as {@code <see cref="Name"/>}
     * becomes its name, and a {@code <code>} block is kept out of the count.
     *
     * @param xml the doc comment as written
     * @return the words
     */
    static String doc(String xml) {
        String text =
                REFERENCE
                        .matcher(xml)
                        .replaceAll(m -> Matcher.quoteReplacement(simpleName(m.group(1))))
                        .replaceAll("(?s)<code>(.*?)</code>", "<pre>$1</pre>");
        StringBuilder description = new StringBuilder();
        List<String> tags = new ArrayList<>();
        Matcher element = ELEMENT.matcher(text);
        int last = 0;
        while (element.find()) {
            description.append(text, last, element.start());
            last = element.end();
            String name = element.group(1).toLowerCase(Locale.ROOT);
            String content = element.group(3) == null ? "" : element.group(3).strip();
            if (DESCRIPTION.contains(name)) {
                description.append('\n').append(content).append('\n');
            } else if ("pre".equals(name) || "c".equals(name)) {
                description.append(element.group());
            } else {
                Matcher attribute = ATTRIBUTE.matcher(element.group(2));
                String about = attribute.find() ? attribute.group(1) + " " : "";
                tags.add(("@" + name + " " + about + content).strip());
            }
        }
        description.append(text.substring(last));
        String all = BLANK_LINES.matcher(description).replaceAll("\n\n").strip();
        return (all + "\n" + String.join("\n", tags)).strip();
    }

    /**
     * The last part of a reference, such as {@code Add} for {@code M:System.Math.Add}.
     *
     * @param reference the reference
     * @return its last part
     */
    private static String simpleName(String reference) {
        String name = reference.substring(reference.indexOf(':') + 1);
        int paren = name.indexOf('(');
        name = paren < 0 ? name : name.substring(0, paren);
        return name.substring(name.lastIndexOf('.') + 1);
    }
}
