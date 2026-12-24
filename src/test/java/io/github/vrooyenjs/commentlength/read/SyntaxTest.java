package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Covers how each syntax reads the comment blocks of a file's text. */
class SyntaxTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("a");

    @Test
    void javaBlocksHaveTheirKindTheirLineAndTheirWords() {
        String text =
                """
                /** A class. */
                record A(int b) {
                    /**
                     * A method.
                     *
                     * @return one
                     */
                    int c() {
                        // A line,
                        // and the next one.
                        return 1; /* A block. */
                    }
                }
                """;

        assertThat(Syntax.JAVA.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(1, CommentKind.TYPE_DOC, "A class."),
                        tuple(3, CommentKind.MEMBER_DOC, "A method.\n\n@return one"),
                        tuple(9, CommentKind.OTHER, "A line,\nand the next one."),
                        tuple(11, CommentKind.OTHER, "A block."));
    }

    @Test
    void aPackageDocIsATypeDoc() {
        assertThat(Syntax.JAVA.read(FILE, "/** A package. */\npackage a;\n"))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.TYPE_DOC);
    }

    @Test
    void textThatIsNotJavaIsRefused() {
        assertThatThrownBy(() -> Syntax.JAVA.read(FILE, "class {"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void markupCommentsAreReadWithTheirLines() {
        assertThat(Syntax.MARKUP.read(FILE, "<a>\n  <!-- One.\n       Two. -->\n</a>\n"))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(2, "One.\nTwo."));
    }

    @Test
    void blockCommentsLoseTheirStars() {
        assertThat(Syntax.SLASH_STAR.read(FILE, "a {}\n/*\n * Red.\n */\n"))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(2, "Red."));
    }

    @Test
    void hashLinesThatFollowEachOtherAreOneBlock() {
        assertThat(
                        Syntax.HASH.read(
                                FILE, "#!/usr/bin/perl\n# One,\n# two.\nuse strict;\n# Three.\n"))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(2, "One,\ntwo."), tuple(5, "Three."));
    }

    @Test
    void powershellHasBlockAndLineComments() {
        assertThat(Syntax.POWERSHELL.read(FILE, "<#\n.SYNOPSIS\nFour.\n#>\n# Five.\n"))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(1, CommentKind.TYPE_DOC, "Four."),
                        tuple(5, CommentKind.OTHER, "Five."));
    }

    @Test
    void angularShellAndPowerShellTypesHaveASyntax() {
        assertThat(Syntax.DEFAULTS)
                .containsEntry("ts", Syntax.TYPESCRIPT)
                .containsEntry("js", Syntax.TYPESCRIPT)
                .containsEntry("scss", Syntax.JAVA_TEXT)
                .containsEntry("sh", Syntax.SHELL)
                .containsEntry("bash", Syntax.SHELL)
                .containsEntry("psm1", Syntax.POWERSHELL);
    }

    @Test
    void pythonAndCSharpTypesHaveASyntax() {
        assertThat(Syntax.DEFAULTS)
                .containsEntry("py", Syntax.PYTHON)
                .containsEntry("pyi", Syntax.PYTHON)
                .containsEntry("cs", Syntax.CSHARP)
                .containsEntry("csx", Syntax.CSHARP);
    }

    @Test
    void javaTextHasBlockAndLineComments() {
        assertThat(Syntax.JAVA_TEXT.read(FILE, "/* One. */\n// Two,\n// three.\nint c = 1;\n"))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(1, "One."), tuple(2, "Two,\nthree."));
    }

    @Test
    void noneReadsNothing() {
        assertThat(Syntax.NONE.read(FILE, "{\"a\": 1}")).isEmpty();
    }

    @Test
    void theTypeIsThePartAfterTheLastDot() {
        assertThat(Syntax.typeOf(Path.of(".gitignore"))).isEqualTo("gitignore");
        assertThat(Syntax.typeOf(Path.of("lombok.config"))).isEqualTo("config");
        assertThat(Syntax.typeOf(Path.of("Makefile"))).isEqualTo("Makefile");
    }

    @Test
    void commonProjectFilesHaveASyntax() {
        assertThat(Syntax.DEFAULTS)
                .containsEntry("gitattributes", Syntax.HASH)
                .containsEntry("editorconfig", Syntax.HASH)
                .containsEntry("LICENSE", Syntax.NONE)
                .containsEntry("mvnw", Syntax.NONE)
                .containsEntry("cmd", Syntax.NONE);
    }

    @ParameterizedTest
    @CsvSource({
        "App.csproj, MARKUP",
        "Directory.Build.props, MARKUP",
        "App.sln, NONE",
        "App.vcxproj, MARKUP",
        "App.vcxproj.filters, NONE",
        "CMakeLists.txt, NONE",
        "Makefile, HASH",
        "pyproject.toml, HASH",
        "setup.cfg, HASH",
        "MANIFEST.in, NONE",
        "Cargo.lock, NONE",
        "composer.json, JSONC",
        ".npmrc, HASH",
        "build.gradle.kts, JAVA_TEXT",
        "Database.sqlproj, MARKUP",
        "DESCRIPTION, NONE"
    })
    void theProjectFilesOfCommonLanguagesHaveASyntax(String name, Syntax syntax) {
        assertThat(Syntax.DEFAULTS).containsEntry(Syntax.typeOf(Path.of(name)), syntax);
    }
}
