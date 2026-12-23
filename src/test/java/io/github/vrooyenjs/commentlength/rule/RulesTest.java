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

/** Covers the rules: sentences and words for each kind and file type, and the word lists. */
class RulesTest {

    /** A Java file. */
    private static final String JAVA = "A.java";

    /** A CSS file. */
    private static final String CSS = "a.css";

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
}
