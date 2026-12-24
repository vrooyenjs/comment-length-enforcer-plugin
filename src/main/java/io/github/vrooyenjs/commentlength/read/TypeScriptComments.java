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
 * styles}. In a file that may hold JSX, as in React, it skips the text of elements.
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

    /** The words whose condition in parentheses a statement follows, not a division. */
    private static final Set<String> CONDITION_AFTER = Set.of("if", "while", "for", "with");

    /** The file types that may hold JSX. In others, such as {@code ts}, a tag is a type. */
    private static final Set<String> JSX_TYPES = Set.of("tsx", "jsx", "js");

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

    /** The brace that opens an expression in an element. */
    private static final char OPEN_BRACE = '{';

    /** What {@link #previous} holds after a word. */
    private static final char WORD_TOKEN = 'a';

    /** What {@link #previous} holds after a literal. */
    private static final char LITERAL_TOKEN = Scan.DOUBLE_QUOTE;

    /** The scan of the text. */
    private final Scan scan;

    /** The text. */
    private final String text;

    /** True if the file may hold JSX. */
    private final boolean jsxFile;

    /** The expressions in braces that the scanner is in, in a template literal or an element. */
    private final Deque<Expression> expressions = new ArrayDeque<>();

    /** For each open parenthesis, whether it holds the condition of a statement. */
    private final Deque<Boolean> conditions = new ArrayDeque<>();

    /** True if the last closed parenthesis held the condition of a statement. */
    private boolean conditionEnded;

    /** The elements that are open, with the inner one first. */
    private final Deque<Jsx> elements = new ArrayDeque<>();

    /** True in a tag or the text of the inner element, and false in code. */
    private boolean inElement;

    /** The last character of code, which decides what a slash means. */
    private char previous;

    /** The last word of code, which decides what a slash means. */
    private String previousWord = "";

    /**
     * Starts a reader of a text.
     *
     * @param text the text
     * @param jsxFile true if the file may hold JSX
     */
    private TypeScriptComments(String text, boolean jsxFile) {
        this.scan = new Scan(text);
        this.text = text;
        this.jsxFile = jsxFile;
    }

    /** An expression in braces, inside a template literal or an element. */
    private static final class Expression {

        /** Where the template literal starts; not used in an element. */
        private final int start;

        /** True in an element, and false in a template literal. */
        private final boolean inElement;

        /** How many braces are open in the expression. */
        private int braces;

        /**
         * Starts an expression.
         *
         * @param start where the template literal starts
         * @param inElement true in an element, and false in a template literal
         */
        private Expression(int start, boolean inElement) {
            this.start = start;
            this.inElement = inElement;
        }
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
        TypeScriptComments reader =
                new TypeScriptComments(text, JSX_TYPES.contains(Syntax.typeOf(file)));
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
        boolean commentMayStart = !inElement || elements.element().inTag();
        if (c == '/' && next == '/' && commentMayStart) {
            return lineComment(i);
        }
        if (c == '/' && next == '*' && commentMayStart) {
            return scan.docComment(i);
        }
        return inElement ? elementStep(i, c) : codeStep(i, c);
    }

    /**
     * Scans one part of an element. A brace opens an expression.
     *
     * @param i where it starts
     * @param c its first character
     * @return where the next one starts
     */
    private int elementStep(int i, char c) {
        if (c == OPEN_BRACE) {
            expressions.push(new Expression(i, true));
            inElement = false;
            return code(i + 1, c);
        }
        Jsx element = elements.element();
        int end = element.step(i);
        if (element.ended()) {
            elements.pop();
            inElement = false;
            return code(end, LITERAL_TOKEN);
        }
        return end;
    }

    /**
     * Scans one token of code that is not a comment.
     *
     * @param i where it starts
     * @param c its first character
     * @return where the next one starts
     */
    private int codeStep(int i, char c) {
        if (c == '\'' || c == '"') {
            return code(quoted(i, c), c);
        }
        if (c == BACKTICK) {
            return template(i + 1, i);
        }
        if (c == '/' && regexMayStart()) {
            return code(regex(i), LITERAL_TOKEN);
        }
        if (c == '<' && jsxFile && regexMayStart() && Jsx.opens(text, i)) {
            elements.push(new Jsx(text));
            inElement = true;
            return i + 1;
        }
        if (Character.isJavaIdentifierStart(c)) {
            Matcher word = WORD.matcher(text).region(i, text.length());
            if (word.lookingAt()) {
                previousWord = previous == '.' ? "" : word.group();
                return code(word.end(), WORD_TOKEN);
            }
        }
        if (!expressions.isEmpty() && (c == '{' || c == '}')) {
            Expression open = expressions.peek();
            if (c == '}' && open.braces == 0) {
                expressions.pop();
                inElement = open.inElement;
                return inElement ? i + 1 : template(i + 1, open.start);
            }
            open.braces += c == '{' ? 1 : -1;
        }
        parenthesis(c);
        return Character.isWhitespace(c) ? i + 1 : code(i + 1, c);
    }

    /**
     * Notes whether a parenthesis opens or closes the condition of a statement.
     *
     * @param c a character of code
     */
    private void parenthesis(char c) {
        switch (c) {
            case '(' ->
                    conditions.push(
                            previous == WORD_TOKEN && CONDITION_AFTER.contains(previousWord));
            case ')' -> conditionEnded = !conditions.isEmpty() && conditions.pop();
            default -> {
                // Other characters do not matter here.
            }
        }
    }

    /**
     * Notes the last character of a token of code.
     *
     * @param end where the token ends
     * @param last its last character, {@code a} for a word, or a quote for a literal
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
                || previous == ')' && conditionEnded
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
                return code(j + 1, LITERAL_TOKEN);
            }
            if (c == '$' && j + 1 < text.length() && text.charAt(j + 1) == '{') {
                scan.blank(i, j);
                expressions.push(new Expression(start, false));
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
