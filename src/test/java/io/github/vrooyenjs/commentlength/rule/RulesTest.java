package io.github.vrooyenjs.commentlength.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import io.github.vrooyenjs.commentlength.read.CommentBlock;
import io.github.vrooyenjs.commentlength.read.CommentKind;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Covers the rules: sentences and words for each kind and file type, and the word lists. */
class RulesTest {

    /** A Java file. */
    private static final String JAVA = "A.java";

    /** A CSS file. */
    private static final String CSS = "a.css";

    /** Limits that any sentence breaks, so that a finding tells the count. */
    private static final KindLimits NO_SENTENCES = new KindLimits(new Limit(0, 0), Limit.NONE);

    /**
     * A block of a kind in a file.
     *
     * @param file the file's name
     * @param kind the kind
     * @param text the text
     * @return the block
     */
    private static CommentBlock block(String file, CommentKind kind, String text) {
        return new CommentBlock(Path.of(file), 1, kind, text);
    }

    /**
     * The reasons of the default rules' findings on a block.
     *
     * @param block the block
     * @return the severity and reason of each finding
     */
    private static List<String> defaultsOn(CommentBlock block) {
        return Rules.DEFAULTS.check(block).stream()
                .map(finding -> finding.severity() + " " + finding.why())
                .toList();
    }

    /**
     * Words, as many as asked.
     *
     * @param count how many
     * @return the words
     */
    private static String words(int count) {
        return String.join(" ", Collections.nCopies(count, "word"));
    }

    @Test
    void fiveSentencesWarnAndSevenFail() {
        assertThat(defaultsOn(block("a.xml", CommentKind.OTHER, "1. 2. 3. 4."))).isEmpty();
        assertThat(defaultsOn(block("a.xml", CommentKind.OTHER, "1. 2. 3. 4. 5!")))
                .containsExactly("WARN has 5 sentences; the soft limit is 4.");
        assertThat(defaultsOn(block("a.xml", CommentKind.OTHER, "1. 2. 3. 4. 5. 6. 7?")))
                .containsExactly("FAIL has 7 sentences; the hard limit is 6.");
    }

    @Test
    void codeAbbreviationsAndDecimalsAreNotSentenceEnds() {
        String text =
                "Uses {@link Foo#bar(int). Baz}, e.g. a rate of 1.5. See <pre>a. b. c.</pre>"
                        + " One. Two. Three.";

        assertThat(defaultsOn(block(JAVA, CommentKind.OTHER, text))).isEmpty();
    }

    @Test
    void aDocCountsOnlyItsDescription() {
        String doc = "Does one thing.\n@param a One. Two. Three. Four. Five. " + words(100);

        assertThat(defaultsOn(block(JAVA, CommentKind.MEMBER_DOC, doc))).isEmpty();
    }

    @Test
    void eachKindOfDocHasItsOwnWordLimits() {
        assertThat(defaultsOn(block(JAVA, CommentKind.MEMBER_DOC, words(61))))
                .containsExactly("WARN has 61 words; the soft limit is 60.");
        assertThat(defaultsOn(block(JAVA, CommentKind.MEMBER_DOC, words(91))))
                .containsExactly("FAIL has 91 words; the hard limit is 90.");
        assertThat(defaultsOn(block(JAVA, CommentKind.TYPE_DOC, words(91)))).isEmpty();
        assertThat(defaultsOn(block(JAVA, CommentKind.TYPE_DOC, words(151))))
                .containsExactly("FAIL has 151 words; the hard limit is 150.");
        assertThat(defaultsOn(block(JAVA, CommentKind.OTHER, words(500)))).isEmpty();
    }

    @Test
    void aFileTypeCanHaveLimitsOfItsOwnForOtherComments() {
        Rules rules =
                new Rules(
                        Rules.DEFAULTS.kinds(),
                        Map.of("xml", new KindLimits(new Limit(8, 10), Limit.NONE)),
                        List.of());
        String six = "1. 2. 3. 4. 5. 6.";

        assertThat(rules.check(block("pom.xml", CommentKind.OTHER, six))).isEmpty();
        assertThat(rules.check(block(CSS, CommentKind.OTHER, six)))
                .extracting(Finding::severity)
                .containsExactly(Severity.WARN);
        assertThat(rules.check(block("A.xml", CommentKind.MEMBER_DOC, six)))
                .extracting(Finding::severity)
                .containsExactly(Severity.WARN);
    }

    @Test
    void theWordListsFailByDefault() {
        assertThat(defaultsOn(block(CSS, CommentKind.OTHER, "Added in Phase 7.4.")))
                .containsExactly("FAIL names where a rule came from: \"Phase 7\".");
        assertThat(defaultsOn(block(CSS, CommentKind.OTHER, "It used to round down.")))
                .containsExactly("FAIL describes old code: \"used to\".");
        assertThat(defaultsOn(block(CSS, CommentKind.OTHER, "The id is used to find it.")))
                .isEmpty();
    }

    @Test
    void aWordListCanWarn() {
        WordList warn = new WordList("is vague", Pattern.compile("stuff"), Severity.WARN);
        Rules rules = new Rules(Rules.DEFAULTS.kinds(), Map.of(), List.of(warn));

        assertThat(rules.check(block(CSS, CommentKind.OTHER, "Some stuff.")))
                .extracting(Finding::severity, Finding::why)
                .containsExactly(tuple(Severity.WARN, "is vague: \"stuff\"."));
    }

    @Test
    void everyKindNeedsLimits() {
        assertThatThrownBy(() -> new Rules(Map.of(), Map.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    One                                     | 0
                    One.                                    | 1
                    One? Two! Three.                        | 3
                    Really?! Yes!!                          | 2
                    Wait... then go.                        | 1
                    Wait... Then go.                        | 2
                    See https://a.b/c?d=e.f and a.b.C.      | 1
                    Mr. A and Dr. B met Mrs. C and Ms. D.   | 1
                    E.g. one, i.e. two, cf. three.          | 1
                    It takes approx. 1.5 s, or 1.2.3.       | 1
                    (One.) "Two." 'Three.' Four.            | 4
                    If a < b. Then c > d.                   | 2
                    <p>One.</p> <b class="c">Two.</b>       | 2
                    Reads .gitignore and pom.xml.           | 1
                    {@code a. b. c} is one.                 | 1
                    """)
    void sentencesAreCounted(String text, int sentences) {
        Rules rules =
                new Rules(
                        Map.of(
                                CommentKind.TYPE_DOC, NO_SENTENCES,
                                CommentKind.MEMBER_DOC, NO_SENTENCES,
                                CommentKind.OTHER, NO_SENTENCES),
                        Map.of(),
                        List.of());

        assertThat(rules.check(block(CSS, CommentKind.OTHER, text)))
                .extracting(Finding::why)
                .isEqualTo(
                        sentences == 0
                                ? List.of()
                                : List.of("has " + sentences + " sentences; the hard limit is 0."));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "The id is used to find it.",
                "The id is\nused to find it.",
                "Ids are used to find it.",
                "It can be used to find it.",
                "It has been used to find it.",
                "It is only used to find it.",
                "They are also\nused to find it.",
                "The older one, and the threshold.",
                "It runs before the build.",
                "Reads until the end.",
                "It was a match.",
                "The phase 7 of the moon.",
                "It changed.",
                "Shows the test page in place of the main one.",
                "Swaps the old buffer for the new one.",
                "Returns the old value.",
                ""
            })
    void plainWordsAreNotInTheWordLists(String text) {
        assertThat(defaultsOn(block(CSS, CommentKind.OTHER, text))).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    It used to round.           | used to
                    This used to round.         | used to
                    It is no longer read.       | no longer
                    It is no_longer read.       | no longer
                    Before, it was read.        | Before,
                    Not so before_this one.     | before this
                    It was_removed.             | was removed
                    They were removed.          | were removed
                    The limit was 4.            | was 4
                    It went from 4 to 6.        | went from
                    It changed in May.          | changed in
                    Like the_old code.          | the old code
                    The old_way was slow, so the old way_goes. | the old way
                    Until then, wait.           | Until then
                    """)
    void historyWordsAreFoundEvenOverALineBreak(String text, String words) {
        assertThat(defaultsOn(block(CSS, CommentKind.OTHER, text.replace('_', '\n'))))
                .containsExactly("FAIL describes old code: \"" + words + "\".");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            textBlock =
                    """
                    Added in Phase_7.           | Phase 7
                    See Milestone 2.            | Milestone 2
                    Since Milestone X.          | Since Milestone
                    Asked for_by the team.      | Asked for by
                    As decided_on Monday.       | decided on
                    """)
    void sourceNotesAreFoundEvenOverALineBreak(String text, String words) {
        assertThat(defaultsOn(block(CSS, CommentKind.OTHER, text.replace('_', '\n'))))
                .containsExactly("FAIL names where a rule came from: \"" + words + "\".");
    }

    @Test
    void aWordListLooksPastTheFirstTagOfADoc() {
        assertThat(defaultsOn(block(JAVA, CommentKind.MEMBER_DOC, "One.\n@param a no longer b")))
                .containsExactly("FAIL describes old code: \"no longer\".");
    }

    @Test
    void sentencesAndWordsHaveLimitsOfTheirOwn() {
        String text = "One. ".repeat(7) + words(90);

        assertThat(defaultsOn(block(JAVA, CommentKind.MEMBER_DOC, text)))
                .containsExactly(
                        "FAIL has 7 sentences; the hard limit is 6.",
                        "FAIL has 97 words; the hard limit is 90.");
    }
}
