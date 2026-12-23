package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the comment blocks of a TypeScript or JavaScript file, such as an Angular component. It
 * skips strings, template literals and regular expressions, so that a {@code //} in a URL is not a
 * comment. It also reads the comments in an Angular component's inline {@code template} and {@code
 * styles}.
 */
final class TypeScriptComments {

    /** The words that may come before a declaration without changing what it declares. */
    private static final Set<String> MODIFIERS =
            Set.of(
                    "export",
                    "default",
                    "declare",
                    "abstract",
                    "public",
                    "private",
                    "protected",
                    "static",
                    "readonly",
                    "async",
                    "override",
                    "accessor",
                    "const");

    /** The words after which a slash starts a regular expression, not a division. */
    private static final Set<String> REGEX_AFTER =
            Set.of(
                    "return",
                    "typeof",
                    "instanceof",
                    "in",
                    "of",
                    "new",
                    "delete",
                    "void",
                    "throw",
                    "case",
                    "do",
                    "else",
                    "yield",
                    "await");

    /** The characters after which a slash starts a regular expression, not a division. */
    private static final String REGEX_AFTER_CHARS = "(,=:[!&|?{};+-*%<>~^";

    /** A word of code. */
    private static final Pattern WORD = Pattern.compile("[A-Za-z_$][\\w$]*");

    /** The start of a type's declaration: a class, interface, enum, type alias or namespace. */
    private static final Pattern TYPE_DECLARATION =
            Pattern.compile(
                    "(?:class|interface|enum)\\b(?!\\s*[:?(=,;])"
                            + "|type\\s+[\\w$]+\\s*[=<]"
                            + "|(?:namespace|module)\\s+(?:[\\w$.]+|'[^']*'|\"[^\"]*\")\\s*\\{");

    /** A tag that makes a doc comment the doc of its whole file. */
    private static final Pattern FILE_TAG =
            Pattern.compile("(?m)^\\s*@(?:packageDocumentation|fileoverview|file|module)\\b");

    /** The code just before an Angular component's inline template. */
    private static final Pattern TEMPLATE_KEY = Pattern.compile("\\btemplate\\s*:\\s*$");

    /** The code just before one of an Angular component's inline styles. */
    private static final Pattern STYLES_KEY = Pattern.compile("\\bstyles\\s*:\\s*(?:\\[[^\\]]*)?$");

    /** An HTML comment. */
    private static final Pattern MARKUP_COMMENT = Pattern.compile("(?s)<!--(.*?)-->");

    /** A CSS comment. */
    private static final Pattern CSS_COMMENT = Pattern.compile("(?s)/\\*(.*?)\\*/");

    /** How far back to look for the key of an inline template or styles. */
    private static final int KEY_REACH = 400;

    /** A backtick, which opens and closes a template literal. */
    private static final char BACKTICK = '`';

    /** What {@link #previous} holds after a word or a literal. */
    private static final char WORD_TOKEN = 'a';

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /**
     * For each template literal that a {@code ${}} has left: where the literal starts, and how many
     * braces are open in the expression.
     */
    private final Deque<int[]> templates = new ArrayDeque<>();

    /** The last character of code, which decides what a slash means. */
    private char previous;

    /** The last word of code, which decides what a slash means. */
    private String previousWord = "";

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     */
    private TypeScriptComments(String text) {
        this.scan = new Scan(text);
        this.text = text;
    }

    /**
     * The comment blocks of a TypeScript or JavaScript file. A {@code /** *}{@code /} doc before a
     * class, interface, enum, type alias or namespace is a type doc, as is one before the imports
     * or one with a {@code @packageDocumentation} tag. A doc before anything else is a member doc.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     */
    static List<CommentBlock> read(Path file, String text) {
        TypeScriptComments reader = new TypeScriptComments(text);
        reader.scanAll();
        List<CommentBlock> blocks = new ArrayList<>();
        for (List<RawComment> run : reader.scan.runs()) {
            RawComment first = run.getFirst();
            String words = Scan.words(run);
            CommentKind kind = first.doc() ? reader.kindOf(first.end(), words) : CommentKind.OTHER;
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
        if (c == '\'' || c == '"') {
            return code(quoted(i, c), c);
        }
        if (c == BACKTICK) {
            return template(i + 1, i);
        }
        if (c == '/' && regexMayStart()) {
            return code(regex(i), WORD_TOKEN);
        }
        if (Character.isJavaIdentifierStart(c)) {
            Matcher word = WORD.matcher(text).region(i, text.length());
            if (word.lookingAt()) {
                previousWord = word.group();
                return code(word.end(), WORD_TOKEN);
            }
        }
        if (!templates.isEmpty() && (c == '{' || c == '}')) {
            int[] open = templates.peek();
            if (c == '}' && open[1] == 0) {
                templates.pop();
                return template(i + 1, open[0]);
            }
            open[1] += c == '{' ? 1 : -1;
        }
        return Character.isWhitespace(c) ? i + 1 : code(i + 1, c);
    }

    /**
     * Notes the last character of a token of code.
     *
     * @param end where the token ends
     * @param last its last character, or {@code a} for a word or a literal
     * @return where the token ends
     */
    private int code(int end, char last) {
        previous = last;
        if (last != WORD_TOKEN) {
            previousWord = "";
        }
        return end;
    }

    /**
     * Whether a slash here starts a regular expression: only where a value can start.
     *
     * @return true if it does
     */
    private boolean regexMayStart() {
        return previous == 0
                || REGEX_AFTER_CHARS.indexOf(previous) >= 0
                || previous == WORD_TOKEN && REGEX_AFTER.contains(previousWord);
    }

    /**
     * Records a line comment, unless it is a {@code ///} directive such as {@code <reference>}.
     *
     * @param i where its marker starts
     * @return where it ends
     */
    private int lineComment(int i) {
        int end = scan.lineEnd(i);
        String body = text.substring(i + 2, end);
        if (body.startsWith("/") && body.substring(1).strip().startsWith("<")) {
            scan.blank(i, end);
        } else {
            scan.comment(i, end, true, false, body.strip());
        }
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
     * Skips a string in quotes.
     *
     * @param i where its opening quote is
     * @param quote the quote
     * @return where it ends
     */
    private int quoted(int i, char quote) {
        int j = i + 1;
        while (j < text.length() && text.charAt(j) != quote && text.charAt(j) != '\n') {
            j += text.charAt(j) == '\\' ? 2 : 1;
        }
        scan.blank(i + 1, j);
        return Math.min(j + 1, text.length());
    }

    /**
     * Skips a regular expression literal and its flags. A slash with no closing slash on its line
     * is a division after all.
     *
     * @param i where its opening slash is
     * @return where it ends
     */
    private int regex(int i) {
        boolean inClass = false;
        int j = i + 1;
        while (j < text.length()) {
            char c = text.charAt(j);
            if (c == Scan.NEWLINE) {
                return i + 1;
            }
            if (c == Scan.BACKSLASH) {
                j += 2;
                continue;
            }
            if (c == '/' && !inClass) {
                break;
            }
            if (c == '[' || c == ']') {
                inClass = c == '[';
            }
            j++;
        }
        scan.blank(i + 1, j);
        j++;
        while (j < text.length() && Character.isLetter(text.charAt(j))) {
            j++;
        }
        return Math.min(j, text.length());
    }

    /**
     * Skips a part of a template literal, up to its closing backtick or the next {@code ${}}.
     *
     * @param i where the part starts
     * @param start where the literal's opening backtick is
     * @return where the part ends
     */
    private int template(int i, int start) {
        int j = i;
        while (j < text.length()) {
            char c = text.charAt(j);
            if (c == Scan.BACKSLASH) {
                j += 2;
                continue;
            }
            if (c == BACKTICK) {
                scan.blank(i, j);
                inline(start, j);
                return code(j + 1, WORD_TOKEN);
            }
            if (c == '$' && j + 1 < text.length() && text.charAt(j + 1) == '{') {
                scan.blank(i, j);
                templates.push(new int[] {start, 0});
                return code(j + 2, '{');
            }
            j++;
        }
        scan.blank(i, j);
        return j;
    }

    /**
     * Records the comments of a template literal that is an Angular component's inline template or
     * one of its inline styles.
     *
     * @param start where the literal's opening backtick is
     * @param end where its closing backtick is
     */
    private void inline(int start, int end) {
        String before = scan.code().substring(Math.max(0, start - KEY_REACH), start);
        Pattern comment;
        if (TEMPLATE_KEY.matcher(before).find()) {
            comment = MARKUP_COMMENT;
        } else if (STYLES_KEY.matcher(before).find()) {
            comment = CSS_COMMENT;
        } else {
            return;
        }
        Matcher matcher = comment.matcher(text).region(start + 1, end);
        while (matcher.find()) {
            scan.comment(
                    matcher.start(),
                    matcher.end(),
                    false,
                    false,
                    Scan.blockWords(matcher.group(1)));
        }
    }

    /**
     * What kind of doc a doc comment is, from what it says and the code after it.
     *
     * @param end where the comment ends
     * @param words its words
     * @return a type doc or a member doc
     */
    private CommentKind kindOf(int end, String words) {
        if (FILE_TAG.matcher(words).find()) {
            return CommentKind.TYPE_DOC;
        }
        String code = scan.code();
        int at = skipDecorators(code, scan.nextCode(end));
        Matcher word = WORD.matcher(code);
        while (word.region(at, code.length()).lookingAt() && MODIFIERS.contains(word.group())) {
            at = scan.nextCode(word.end());
        }
        boolean imports =
                word.region(at, code.length()).lookingAt() && "import".equals(word.group());
        if (at >= code.length()
                || imports
                || TYPE_DECLARATION.matcher(code).region(at, code.length()).lookingAt()) {
            return CommentKind.TYPE_DOC;
        }
        return CommentKind.MEMBER_DOC;
    }

    /**
     * Skips the decorators before a declaration, such as {@code @Component({...})} or
     * {@code @Input()}.
     *
     * @param code the code
     * @param from where the first may start
     * @return where the declaration starts
     */
    private int skipDecorators(String code, int from) {
        int at = from;
        while (at < code.length() && code.charAt(at) == '@') {
            at++;
            while (at < code.length()
                    && (Character.isJavaIdentifierPart(code.charAt(at))
                            || code.charAt(at) == '.')) {
                at++;
            }
            at = scan.nextCode(at);
            if (at < code.length() && code.charAt(at) == '(') {
                int depth = 0;
                do {
                    char c = code.charAt(at);
                    depth += c == '(' ? 1 : c == ')' ? -1 : 0;
                    at++;
                } while (depth > 0 && at < code.length());
                at = scan.nextCode(at);
            }
        }
        return at;
    }
}
