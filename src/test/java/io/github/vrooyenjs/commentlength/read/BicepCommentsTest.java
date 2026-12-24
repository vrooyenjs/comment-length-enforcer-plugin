package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Covers how the comments of Azure Bicep files are read. */
class BicepCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("main.bicep");

    /** The words of the one comment that some tests expect. */
    private static final String ONE = "One.";

    @Test
    void lineAndBlockCommentsAreRead() {
        String text =
                """
                // The prefix of each name,
                // kept short.
                @description('The prefix.')
                param prefix string

                /*
                 * The storage account.
                 */
                resource st 'Microsoft.Storage/storageAccounts@2023-01-01' = {
                  name: '${prefix}st' // Lower case.
                }
                """;

        assertThat(Syntax.BICEP.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(1, CommentKind.OTHER, "The prefix of each name,\nkept short."),
                        tuple(6, CommentKind.OTHER, "The storage account."),
                        tuple(10, CommentKind.OTHER, "Lower case."));
    }

    @Test
    void stringsAndTemplatesHoldNoComments() {
        String text =
                """
                var a = 'https://example.com/a/*b'
                var b = '${contains(tags, '//') ? '/*' : 'x'} // not one */'
                var c = 'it\\'s // not one'
                var d = '''
                  // not one
                  /* nor this */
                  '''
                var e = { f: '${a}' } // One.
                """;

        assertThat(Syntax.BICEP.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(8, ONE));
    }

    @Test
    void directivesAreNotComments() {
        String text =
                """
                #disable-next-line no-unused-params
                param unused string
                // One.
                """;

        assertThat(Syntax.BICEP.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(3, ONE));
    }

    @Test
    void anUnclosedStringRunsToTheEnd() {
        assertThat(Syntax.BICEP.read(FILE, "var a = '''\n// not one\n")).isEmpty();
        assertThat(Syntax.BICEP.read(FILE, "var a = '${b")).isEmpty();
    }

    @Test
    void bicepTypesHaveTheBicepSyntax() {
        assertThat(Syntax.DEFAULTS)
                .containsEntry("bicep", Syntax.BICEP)
                .containsEntry("bicepparam", Syntax.BICEP);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "var a = '${b('c // d', { e: '}' })} // f' // One.",
                "var a = '\\${b} // c' // One.",
                "var a = 'it\\'s // c' // One.",
                "var a = '' // One.",
                "var a = '''\n// no 'b' ${\n''' // One.",
                "var a = b / c // One.",
                "/* One. */ var a = 1"
            })
    void theCommentAfterAStringOrATemplateIsRead(String text) {
        assertThat(Syntax.BICEP.read(FILE, text))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }
}
