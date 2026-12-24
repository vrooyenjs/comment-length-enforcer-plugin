package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Covers how the comments of shell scripts, such as Bash, are read. */
class ShellCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("a.sh");

    /** The words of the one comment that a test expects. */
    private static final String ONE = "One.";

    @Test
    void theHeaderIsATypeDocAndAFunctionCommentIsAMemberDoc() {
        String text =
                """
                #!/usr/bin/env bash
                # Deploys the app.
                set -euo pipefail

                # Copies the app.
                # Arguments:
                #   The target.
                deploy() {
                  # Copy it,
                  # then check it.
                  cp app "$1" # At once.
                }

                # Cleans up.
                function clean {
                  rm -rf target
                }
                """;

        assertThat(Syntax.SHELL.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(2, CommentKind.TYPE_DOC, "Deploys the app."),
                        tuple(
                                5,
                                CommentKind.MEMBER_DOC,
                                "Copies the app.\n@arguments \nThe target."),
                        tuple(9, CommentKind.OTHER, "Copy it,\nthen check it."),
                        tuple(11, CommentKind.OTHER, "At once."),
                        tuple(14, CommentKind.MEMBER_DOC, "Cleans up."));
    }

    @Test
    void aCommentWithABlankLineBeforeAFunctionIsNotItsDoc() {
        assertThat(Syntax.SHELL.read(FILE, "a=1\n# One.\n\nf() { :; }\n"))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.OTHER);
    }

    @Test
    void stringsParametersAndWordsHoldNoComments() {
        String text =
                """
                echo 'a # b' "c # \\" d" $'e # \\' f'
                echo $# ${#name} ${name#prefix} $((16#ff)) a#b \\# c
                echo done # One.
                """;

        assertThat(Syntax.SHELL.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(3, ONE));
    }

    @Test
    void hereDocsHoldNoComments() {
        String text =
                """
                cat <<EOF <<-'END'
                # not one
                EOF
                \t# nor this
                \tEND
                cat <<< "# not one"
                # One.
                """;

        assertThat(Syntax.SHELL.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(7, ONE));
    }

    @Test
    void shellCheckDirectivesAreSkipped() {
        assertThat(Syntax.SHELL.read(FILE, "a=1\n# shellcheck disable=SC2086\n# One.\n"))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }

    @Test
    void anUnclosedHereDocOrStringRunsToTheEnd() {
        assertThat(Syntax.SHELL.read(FILE, "cat <<EOF\n# not one\n")).isEmpty();
        assertThat(Syntax.SHELL.read(FILE, "echo 'a\n# not one\n")).isEmpty();
        assertThat(Syntax.SHELL.read(FILE, "echo << # One.\n"))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "a=\"$(echo \"b # c\")\" # One.",
                "a=\"$(echo \"$(echo \"b # c\")\" 'd\")')\" # One.",
                "a=\"${b:-\"c # d\"}\" # One.",
                "a=\"${b//\\\"/ # }\" # One.",
                "a=\"$(cat <<'EOF'\nit's # no\nEOF\n)\" # One.",
                "a=\"$(\n  b # One.\n)\"",
                "a=\"$((1 + (2 * 3))) # c\" # One.",
                "a=$((1 << 2))\nb=1 # One.",
                "((a <<= 1))\nb=1 # One.",
                "((a); b) # One.",
                "a=${b}#c # One.",
                "a={}#c # One.",
                "a=\"$b # c\" # One.",
                "a=\"$\" # One.",
                "a='\\' # One.",
                "a=(b\n  # One.\n)",
                "[[ $a =~ ^#b ]] # One.",
                "f() { b;} # One."
            })
    void theCommentAfterNestedQuotesAndArithmeticIsRead(String text) {
        assertThat(Syntax.SHELL.read(FILE, text))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }
}
