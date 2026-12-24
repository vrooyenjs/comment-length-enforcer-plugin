package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Covers how the comments and XML doc comments of C# files are read. */
class CSharpCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("A.cs");

    /** The words of the one comment that a test expects. */
    private static final String ONE = "One.";

    @Test
    void aDocOnATypeIsATypeDocAndOnAMemberAMemberDoc() {
        String text =
                """
                namespace Heroes;

                /// <summary>A hero.</summary>
                [Serializable]
                public sealed partial class Hero
                {
                    /// <summary>
                    /// Saves the hero to <see cref="M:Store.Put(System.String)"/>.
                    /// </summary>
                    /// <param name="name">The name.</param>
                    /// <returns>True if it saved.</returns>
                    public bool Save(string name)
                    {
                        // Save it,
                        // then check it.
                        return Store.Put(name); /* At once. */
                    }

                    /** <summary>The power.</summary> */
                    public int Power { get; set; }
                }

                /// <summary>A pair.</summary>
                public readonly record struct Pair(int A, int B);
                """;

        assertThat(Syntax.CSHARP.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(3, CommentKind.TYPE_DOC, "A hero."),
                        tuple(
                                7,
                                CommentKind.MEMBER_DOC,
                                "Saves the hero to Put.\n@param name The name.\n"
                                        + "@returns True if it saved."),
                        tuple(14, CommentKind.OTHER, "Save it,\nthen check it."),
                        tuple(16, CommentKind.OTHER, "At once."),
                        tuple(19, CommentKind.MEMBER_DOC, "The power."),
                        tuple(23, CommentKind.TYPE_DOC, "A pair."));
    }

    @Test
    void remarksCountAndOtherElementsAreTags() {
        assertThat(
                        CSharpComments.doc(
                                "<summary>Adds.</summary>\n<remarks>Fast.\n<code>a // b.</code>"
                                        + "</remarks>\n<example>Add(1, 2)</example>\n"
                                        + "<inheritdoc/>\nAlso <c>this</c>."))
                .isEqualTo(
                        "Adds.\n\nFast.\n<pre>a // b.</pre>\n\nAlso <c>this</c>.\n"
                                + "@example Add(1, 2)\n@inheritdoc");
    }

    @Test
    void stringsAndCharactersHoldNoComments() {
        String text =
                """
                var a = "b // c \\" d" + @"e // f "" g
                // h" + 'i' + '\\'' + '"';
                var j = $"k {L("// m")} {{// n}}" + $@"o {p} // q";
                var r = \"""
                    // s "" t
                    \""";
                var u = $$\"""{"v"}{{w}} // x\""";
                var y = @class; // One.
                """;

        assertThat(Syntax.CSHARP.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(8, ONE));
    }

    @Test
    void preprocessorLinesAreSkippedButNotTheCommentsAfterThem() {
        String text =
                """
                #region It's "here"
                #if DEBUG // One.
                #endif
                """;

        assertThat(Syntax.CSHARP.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(tuple(2, CommentKind.OTHER, ONE));
    }

    @Test
    void fourSlashesAreNotADocAndADocAtTheEndIsATypeDoc() {
        assertThat(Syntax.CSHARP.read(FILE, "int a;\n//// One.\n/// Two.\n"))
                .extracting(CommentBlock::kind, CommentBlock::text)
                .containsExactly(tuple(CommentKind.TYPE_DOC, "One.\nTwo."));
        assertThat(Syntax.CSHARP.read(FILE, "int a;\n//// One.\n"))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.OTHER);
    }

    @Test
    void anUnclosedStringOrCommentRunsToTheEnd() {
        assertThat(Syntax.CSHARP.read(FILE, "var a = @\"\n// not one\n")).isEmpty();
        assertThat(Syntax.CSHARP.read(FILE, "var a = \"\"\"\n// not one\n")).isEmpty();
        assertThat(Syntax.CSHARP.read(FILE, "var a = $\"{b\n// not one\n")).isEmpty();
        assertThat(Syntax.CSHARP.read(FILE, "var a = \"b\n/* One."))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }

    @Test
    void aCommentOfThreeStarsIsNotADoc() {
        assertThat(Syntax.CSHARP.read(Path.of("A.cs"), "/***/\nclass A {}\n"))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.OTHER);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "#region See https://example.com\n// One.",
                "#error Use // here\n// One.",
                "#  warning It's // here\n// One.",
                "#endregion // here\n// One.",
                "#nullable enable // One.",
                "var a = \"\"; // One.",
                "var a = $\"{b switch { \"//\" => '}', _ => $\"{c}//\" }}\"; // One.",
                "var a = $@\"\\{b}\"\"//\n//\"; // One.",
                "var a = $$\"\"\"{//} {{b}} \"\" \"\"\"; // One.",
                "var a = '\\\\'; // One.",
                "var @class = 1; // One."
            })
    void theCommentAfterAStringOrADirectiveIsRead(String text) {
        assertThat(Syntax.CSHARP.read(FILE, text))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }
}
