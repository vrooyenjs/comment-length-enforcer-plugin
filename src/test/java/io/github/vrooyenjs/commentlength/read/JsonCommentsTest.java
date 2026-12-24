package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Covers how the comments of JSON files, such as Azure ARM templates, are read. */
class JsonCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("azuredeploy.json");

    /** The words of the one comment that most tests expect. */
    private static final String ONE = "One.";

    @Test
    void armTemplateCommentsAreRead() {
        String text =
                """
                {
                  "$schema": "https://schema.management.azure.com/schemas/t.json#",
                  // Names the account,
                  // with a prefix.
                  "variables": { "name": "[concat('st', uniqueString(resourceGroup().id))]" },
                  "resources": [
                    {
                      /*
                       * The storage account.
                       */
                      "type": "Microsoft.Storage/storageAccounts", // The type.
                      "apiVersion": "2023-01-01"
                    }
                  ]
                }
                """;

        assertThat(Syntax.JSONC.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(3, CommentKind.OTHER, "Names the account,\nwith a prefix."),
                        tuple(8, CommentKind.OTHER, "The storage account."),
                        tuple(11, CommentKind.OTHER, "The type."));
    }

    @Test
    void stringsHoldNoComments() {
        String text =
                """
                {
                  "url": "https://example.com/a/*b*/",
                  "quote": "say \\"// not one\\"",
                  "slash": "\\\\" // One.
                }
                """;

        assertThat(Syntax.JSONC.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(4, ONE));
    }

    @Test
    void plainJsonHasNoComments() {
        assertThat(Syntax.JSONC.read(FILE, "{\"a\": [1, 2], \"b\": \"/\"}\n")).isEmpty();
    }

    @Test
    void anUnclosedBlockCommentRunsToTheEnd() {
        assertThat(Syntax.JSONC.read(FILE, "{}\n/* One."))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(2, ONE));
    }

    @Test
    void jsonAndJsoncHaveTheJsoncSyntax() {
        assertThat(Syntax.DEFAULTS)
                .containsEntry("json", Syntax.JSONC)
                .containsEntry("jsonc", Syntax.JSONC);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"a\": \"b \\\" // c\"} // One.",
                "{\"a\": \"b\\\\\"} // One.",
                "{\"https://a\": \"/* b\"} /* One. */",
                "{\"a\": \"it's\"} // One.",
                "{\"a\": \"\"} // One.",
                "// One.\n{}"
            })
    void theCommentAfterAStringIsRead(String text) {
        assertThat(Syntax.JSONC.read(FILE, text))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }
}
