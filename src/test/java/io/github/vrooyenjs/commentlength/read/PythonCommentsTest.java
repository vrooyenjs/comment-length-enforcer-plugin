package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Covers how the comments and docstrings of Python files are read. */
class PythonCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("a.py");

    /** The words of the one comment that a test expects. */
    private static final String ONE = "One.";

    @Test
    void moduleAndClassDocstringsAreTypeDocsAndFunctionDocstringsMemberDocs() {
        String text =
                """
                #!/usr/bin/env python3
                \"""Builds the app.\"""

                import os


                class Builder(Base, metaclass=Meta):
                    '''Builds things.'''

                    def build(self, target: dict[str, int] = {}) -> None:
                        \"""Builds a target.

                        Args:
                            target: The target.
                        \"""
                        # Build it,
                        # then check it.
                        os.build(target)  # At once.


                async def clean(
                    path,
                ):  # Cleans.
                    r\"""Cleans up.\"""
                """;

        assertThat(Syntax.PYTHON.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(2, CommentKind.TYPE_DOC, "Builds the app."),
                        tuple(8, CommentKind.TYPE_DOC, "Builds things."),
                        tuple(
                                11,
                                CommentKind.MEMBER_DOC,
                                "Builds a target.\n\n@args\ntarget: The target."),
                        tuple(16, CommentKind.OTHER, "Build it,\nthen check it."),
                        tuple(18, CommentKind.OTHER, "At once."),
                        tuple(23, CommentKind.OTHER, "Cleans."),
                        tuple(24, CommentKind.MEMBER_DOC, "Cleans up."));
    }

    @Test
    void aStringThatIsNotFirstInItsBodyIsNotADocstring() {
        String text =
                """
                import os
                \"""Not a docstring.\"""

                def f():
                    x = 1
                    \"""Nor this.\"""
                    if x:
                        \"""Nor this.\"""
                    return \"""Nor this.\""".strip()
                """;

        assertThat(Syntax.PYTHON.read(FILE, text)).isEmpty();
    }

    @Test
    void stringsAndFStringsHoldNoComments() {
        String text =
                """
                a = 'b # c' + "d # \\" e" + r'f # g' + b"h # i"
                j = f"{k['# l']:>{m}} {{# n}}" + rf'{o!r} # p'
                q = '''
                # r
                ''' + \"""
                # s
                \"""
                t = "u # v  # One.
                print(a)  # One.
                """;

        assertThat(Syntax.PYTHON.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(9, ONE));
    }

    @Test
    void directivesAndTheEncodingLineAreSkipped() {
        String text =
                """
                # -*- coding: utf-8 -*-
                import os  # noqa: F401
                x = []  # type: list[int]
                # pylint: disable=invalid-name
                # One.
                y = 1  # coding: the word is fine here
                """;

        assertThat(Syntax.PYTHON.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(5, ONE), tuple(6, "coding: the word is fine here"));
    }

    @Test
    void numpySphinxAndDoctestSectionsAreTags() {
        assertThat(
                        PythonComments.docstring(
                                "Adds.\n\nParameters\n----------\na : int\n    The first."))
                .isEqualTo("Adds.\n\n@parameters\na : int\n    The first.");
        assertThat(PythonComments.docstring("Adds.\n:param a: The first.\n:rtype: int"))
                .isEqualTo("Adds.\n@param a The first.\n@rtype int");
        assertThat(PythonComments.docstring("Adds.\n\nSee Also:\n    sub\n>>> add(1, 2)\n3"))
                .isEqualTo("Adds.\n\n@seealso\n    sub\n@example >>> add(1, 2)\n3");
    }

    @Test
    void anUnclosedStringRunsToTheEndOfItsLineOrTheFile() {
        assertThat(Syntax.PYTHON.read(FILE, "x = 1\n'''# not one\n")).isEmpty();
        assertThat(Syntax.PYTHON.read(FILE, "x = f'{y\n")).isEmpty();
        assertThat(Syntax.PYTHON.read(FILE, "x = 'a\\\n# not one'\ny = 'b\\\\'  # One.\n"))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "a = f\"{x:'>10}\"  # One.",
                "a = f\"{x:{'#'}>{w}}\"  # One.",
                "a = f\"{x!r:#x} {{ # }} {y['#']}\"  # One.",
                "a = f\"{x[1:2]:>{len('}')}}\"  # One.",
                "a = f\"{(lambda b: '#')(1)}\"  # One.",
                "a = rb'\\'#'  # One.",
                "a = 'b' '#c' \"#d\"  # One.",
                "a = '''b\n# no\n'''  # One.",
                "a = ''  # One.",
                "a = 'b\\\n# no'  # One.",
                "a = 1#One.",
                "b\"\"\"Not a doc.\"\"\"\n# One.",
                "def f():\n    f\"\"\"Not a doc.\"\"\"\n    # One."
            })
    void theCommentAfterAStringOfAnyKindIsRead(String text) {
        assertThat(Syntax.PYTHON.read(FILE, text))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }

    @Test
    void headersWithColonsAndCommentsStillTakeTheirDocstrings() {
        String text =
                """
                # One.
                '''Two.'''
                async def f[T: int](a: dict[str, int] = {'b': 1}) -> int:  # Three.
                    # Four.
                    R'''Five.'''
                class A(B, metaclass=C): "Six."
                """;

        assertThat(Syntax.PYTHON.read(FILE, text))
                .extracting(CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(CommentKind.OTHER, ONE),
                        tuple(CommentKind.TYPE_DOC, "Two."),
                        tuple(CommentKind.OTHER, "Three."),
                        tuple(CommentKind.OTHER, "Four."),
                        tuple(CommentKind.MEMBER_DOC, "Five."),
                        tuple(CommentKind.TYPE_DOC, "Six."));
    }
}
