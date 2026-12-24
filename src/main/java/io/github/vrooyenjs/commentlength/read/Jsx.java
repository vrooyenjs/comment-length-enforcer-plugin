package io.github.vrooyenjs.commentlength.read;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One JSX element, as in React, while a scanner reads it. Its text holds no strings and no
 * comments. The scanner reads the code in its braces.
 */
final class Jsx {

    /** The start of an opening tag, with its name as group 1. A fragment has no name. */
    private static final Pattern OPENING =
            Pattern.compile("<(?:([A-Za-z_$][\\w$.:-]*)(?=[\\s/<>])(?!\\s+extends\\b)|(?=>))");

    /** The character that opens a tag. */
    private static final char OPEN = '<';

    /** The character that closes a tag. */
    private static final char CLOSE = '>';

    /** The text. */
    private final String text;

    /** How many elements are open. */
    private int depth;

    /** True inside an opening tag, and false in the text of an element. */
    private boolean tag = true;

    /**
     * Starts an element, inside its opening tag.
     *
     * @param text the text
     */
    Jsx(String text) {
        this.text = text;
    }

    /**
     * Whether a {@code <} where a value can start opens an element, not the type parameters of a
     * function. A tag that ends right after its name needs a closing tag.
     *
     * @param text the text
     * @param i where the {@code <} is
     * @return true if it opens an element
     */
    static boolean opens(String text, int i) {
        Matcher opening = OPENING.matcher(text).region(i, text.length());
        if (!opening.lookingAt()) {
            return false;
        }
        String name = opening.group(1) == null ? "" : opening.group(1);
        return !text.startsWith(">", opening.end())
                || text.indexOf("</" + name, opening.end()) >= 0;
    }

    /**
     * Whether the scanner is inside an opening tag, where a comment may be.
     *
     * @return true inside an opening tag
     */
    boolean inTag() {
        return tag;
    }

    /**
     * Whether the element has ended.
     *
     * @return true after its last tag
     */
    boolean ended() {
        return !tag && depth == 0;
    }

    /**
     * Skips one part of a tag or of the text.
     *
     * @param i where it starts
     * @return where the next one starts
     */
    int step(int i) {
        char c = text.charAt(i);
        if (!tag) {
            if (text.startsWith("</", i)) {
                depth--;
                return after(CLOSE, i);
            }
            tag = c == OPEN;
            return i + 1;
        }
        if (text.startsWith("/>", i)) {
            tag = false;
            return i + 2;
        }
        if (c == CLOSE) {
            tag = false;
            depth++;
            return i + 1;
        }
        if (c == OPEN) {
            return after(CLOSE, i);
        }
        return c == Scan.SINGLE_QUOTE || c == Scan.DOUBLE_QUOTE ? after(c, i + 1) : i + 1;
    }

    /**
     * The place after the next one of a character.
     *
     * @param c the character
     * @param from where to look from
     * @return the place after it, or the length of the text if there is none
     */
    private int after(char c, int from) {
        int at = text.indexOf(c, from);
        return at < 0 ? text.length() : at + 1;
    }
}
