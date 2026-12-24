package io.github.vrooyenjs.commentlength.rule;

import io.github.vrooyenjs.commentlength.read.CommentBlock;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Words that a comment must not use, with the severity of a break.
 *
 * @param why what the words do wrong, for example {@code describes old code}
 * @param words the words
 * @param severity what a break does to the build
 */
public record WordList(String why, Pattern words, Severity severity) {

    /** Words that name where a rule came from, which design docs and plans keep. */
    public static final WordList SOURCE_NOTES =
            new WordList(
                    "names where a rule came from",
                    acrossLines(
                            "\\b(?:Phase \\d|Milestone \\d|[Ss]ince (?:Phase|Milestone)"
                                    + "|[Aa]sked for by|[Dd]ecided (?:in|with|on))"),
                    Severity.FAIL);

    /** Words that describe code as it was, which version control keeps. */
    public static final WordList HISTORY_WORDS =
            new WordList(
                    "describes old code",
                    acrossLines(
                            "\\b(?:[Bb]efore,|[Bb]efore (?:Phase|Milestone|this|that)"
                                    + "|[Uu]ntil (?:Phase|Milestone|then)|no longer"
                                    + "|(?<!\\b(?:is|are|be|been) (?:(?:also|not|only) )?)used to|was removed"
                                    + "|were removed|went from|was \\d"
                                    + "|changed (?:in|from|after)"
                                    + "|the old (?:code|version|behaviou?r|implementation|logic|design"
                                    + "|approach|way|method|class|API)\\b)"),
                    Severity.FAIL);

    /**
     * A pattern whose spaces also match a line break, since a comment may break its lines anywhere.
     *
     * @param regex the regular expression, with plain spaces
     * @return the pattern
     */
    private static Pattern acrossLines(String regex) {
        return Pattern.compile(regex.replace(" ", "\\s{1,9}"));
    }

    /**
     * Finds the words in a block's prose.
     *
     * @param block the block
     * @param prose the block's prose
     * @return a finding with the words found, or empty
     */
    public Optional<Finding> judge(CommentBlock block, String prose) {
        Matcher matcher = words.matcher(prose);
        return matcher.find()
                ? Optional.of(
                        new Finding(
                                block,
                                severity,
                                why + ": \"" + matcher.group().replaceAll("\\s+", " ") + "\"."))
                : Optional.empty();
    }
}
