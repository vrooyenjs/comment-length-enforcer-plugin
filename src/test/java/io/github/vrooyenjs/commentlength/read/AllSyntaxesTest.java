package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Covers the edge cases that every syntax must handle the same way. */
class AllSyntaxesTest {

    /** The syntax that reads no comments, which has no sample. */
    private static final String NO_COMMENTS = "NONE";

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("a");

    /** A short text in each syntax with a run of line comments and a comment after code. */
    private static final Map<Syntax, String> SAMPLES =
            Map.ofEntries(
                    Map.entry(
                            Syntax.JAVA,
                            "/** A type. */\nclass A {\n    // One,\n    // two.\n"
                                    + "    int b; // Three.\n}\n"),
                    Map.entry(
                            Syntax.MARKUP,
                            "<a>\n  <!-- One,\n       two. -->\n</a> <!-- Three. -->\n"),
                    Map.entry(Syntax.SLASH_STAR, "a {}\n/*\n * One.\n */\nb {} /* Two. */\n"),
                    Map.entry(Syntax.HASH, "# One,\n# two.\na=1\n# Three.\n"),
                    Map.entry(
                            Syntax.POWERSHELL,
                            "<#\n.SYNOPSIS\nOne.\n#>\n# Two,\n# three.\n$a = 1 # Four.\n"),
                    Map.entry(
                            Syntax.SHELL,
                            "#!/bin/sh\n# One.\nset -e\n# Two.\nf() {\n  echo hi # Three.\n}\n"),
                    Map.entry(
                            Syntax.TYPESCRIPT,
                            "/** One. */\nexport class A {\n  // Two,\n  // three.\n"
                                    + "  b = 1; // Four.\n}\n"),
                    Map.entry(
                            Syntax.PYTHON,
                            "\"\"\"One.\"\"\"\n# Two,\n# three.\ndef f():\n"
                                    + "    \"\"\"Four.\"\"\"\n    return 1  # Five.\n"),
                    Map.entry(
                            Syntax.CSHARP,
                            "/// <summary>One.</summary>\npublic class A\n{\n    // Two,\n"
                                    + "    // three.\n    int b; // Four.\n}\n"),
                    Map.entry(Syntax.YAML, "# One,\n# two.\na: |\n  # not\nb: c # Three.\n"),
                    Map.entry(
                            Syntax.JAVA_TEXT,
                            "/* One. */\n// Two,\n// three.\ndef a = 1 // Four.\n"),
                    Map.entry(
                            Syntax.JSONC, "{\n  // One,\n  // two.\n  \"a\": 1 /* Three. */\n}\n"),
                    Map.entry(Syntax.HCL, "# One,\n// two.\na = \"b\" # Three.\n"),
                    Map.entry(Syntax.BICEP, "// One,\n// two.\nvar a = 'b' /* Three. */\n"),
                    Map.entry(Syntax.CLOUDFORMATION, "# One,\n# two.\nResources: {} # Three.\n"));

    @TempDir private Path folder;

    /**
     * The blocks of a syntax's sample, after a change to its text.
     *
     * @param syntax the syntax
     * @param text the changed text
     * @return the blocks
     */
    private static List<CommentBlock> read(Syntax syntax, String text) {
        return syntax.read(FILE, text);
    }

    @ParameterizedTest
    @EnumSource(Syntax.class)
    void anEmptyOrBlankTextHasNoComments(Syntax syntax) {
        assertThat(read(syntax, "")).isEmpty();
        assertThat(read(syntax, " \n\t\n  ")).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Syntax.class, names = NO_COMMENTS, mode = EnumSource.Mode.EXCLUDE)
    void eachSampleHasComments(Syntax syntax) {
        assertThat(read(syntax, SAMPLES.get(syntax))).hasSizeGreaterThan(1);
    }

    @ParameterizedTest
    @EnumSource(value = Syntax.class, names = NO_COMMENTS, mode = EnumSource.Mode.EXCLUDE)
    void windowsAndOldMacLineEndsGiveTheSameBlocks(Syntax syntax) {
        String sample = SAMPLES.get(syntax);
        List<CommentBlock> expected = read(syntax, sample);
        assertThat(read(syntax, sample.replace("\n", "\r\n"))).isEqualTo(expected);
        assertThat(read(syntax, sample.replace('\n', '\r'))).isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(value = Syntax.class, names = NO_COMMENTS, mode = EnumSource.Mode.EXCLUDE)
    void aByteOrderMarkChangesNothing(Syntax syntax) {
        String sample = SAMPLES.get(syntax);
        assertThat(read(syntax, "\uFEFF" + sample)).isEqualTo(read(syntax, sample));
    }

    @ParameterizedTest
    @EnumSource(value = Syntax.class, names = NO_COMMENTS, mode = EnumSource.Mode.EXCLUDE)
    void aLastLineWithNoLineBreakGivesTheSameBlocks(Syntax syntax) {
        String sample = SAMPLES.get(syntax);
        assertThat(read(syntax, sample.stripTrailing())).isEqualTo(read(syntax, sample));
    }

    @Test
    void aShebangAfterAByteOrderMarkIsNotAComment() {
        assertThat(read(Syntax.PYTHON, "\uFEFF#!/usr/bin/env python3\nx = 1\n")).isEmpty();
        assertThat(read(Syntax.SHELL, "\uFEFF#!/bin/sh\necho hi\n")).isEmpty();
    }

    @Test
    void aFileThatIsNotUtf8IsReadAsIso88591() throws IOException {
        Path latin = folder.resolve("a.properties");
        Files.write(latin, "# Caf\u00e9.\n".getBytes(StandardCharsets.ISO_8859_1));
        Path utf8 = folder.resolve("b.properties");
        Files.writeString(utf8, "# Caf\u00e9 \u2013 ok.\n");
        assertThat(ProjectComments.textOf(latin)).isEqualTo("# Caf\u00e9.\n");
        assertThat(ProjectComments.textOf(utf8)).isEqualTo("# Caf\u00e9 \u2013 ok.\n");
    }
}
