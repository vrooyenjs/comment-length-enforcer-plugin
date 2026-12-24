package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Covers how the comments of XML and HTML files are read. */
class MarkupCommentsTest {

    /** The words of the one comment that most tests expect. */
    private static final String ONE = "One.";

    /**
     * The blocks of a markup text.
     *
     * @param text the text
     * @return the blocks
     */
    private static List<CommentBlock> read(String text) {
        return Syntax.MARKUP.read(Path.of("a.html"), text);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "<a b=\"<!-- no -->\"/><!-- One. -->",
                "<a b = '<!-- no -->' c=\"it's > <!--\"><!-- One. --></a>",
                "<a\n  b=\"\n<!-- no -->\n\"\n><!-- One. --></a>",
                "<a><![CDATA[ <!-- no --> <b c=\" ]]><!-- One. --></a>",
                "<p>Don't</p><!-- One. --><p>Can't</p>",
                "<p title=it's><!-- One. --></p>",
                "<p title=\"open><!-- One. --></p>",
                "@if (a < b && c <d) { <!-- One. --> }",
                "<a <!-- One. --> >",
                "</a><!-- One. --><",
                "<!--One.-->"
            })
    void onlyARealCommentIsRead(String text) {
        assertThat(read(text)).extracting(CommentBlock::text).containsExactly(ONE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "a", "<", "<a", "<a b=", "<a b='", "<![CDATA[ <!-- no -->"})
    void aTextWithNoCommentHasNoBlocks(String text) {
        assertThat(read(text)).isEmpty();
    }

    @Test
    void aCommentWithNoEndRunsToTheEndOfTheFile() {
        assertThat(read("<a>\n<!-- One,\n<b/>\n"))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(2, "One,\n<b/>"));
    }

    @Test
    void aCommentHoldsTagsQuotesAndCdataAsWords() {
        assertThat(read("<!-- Don't <a b=\" <![CDATA[ --><!-- Two. -->"))
                .extracting(CommentBlock::text)
                .containsExactly("Don't <a b=\" <![CDATA[", "Two.");
    }

    @Test
    void commentsOnLinesThatFollowEachOtherAreTwoBlocks() {
        assertThat(read("<!-- One. -->\n<!-- Two. -->\n"))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(1, CommentKind.OTHER, ONE), tuple(2, CommentKind.OTHER, "Two."));
    }
}
