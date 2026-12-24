package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Covers how the comments of a whole project are read. */
class ProjectCommentsTest {

    @TempDir private Path root;

    /**
     * Writes a file under the root.
     *
     * @param name its name
     * @param text its text
     * @throws IOException if it cannot be written
     */
    private void write(String name, String text) throws IOException {
        Path file = root.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    @Test
    void eachFileIsReadInTheSyntaxOfItsType() throws IOException {
        write("src/A.java", "/** A. */\nclass A {}\n");
        write("pom.xml", "<a><!-- B. --></a>\n");
        write("a.json", "{}\n");

        ProjectComments comments = ProjectComments.read(root, Syntax.DEFAULTS);

        assertThat(comments.blocks()).extracting(CommentBlock::text).containsExactly("B.", "A.");
        assertThat(comments.unknownTypes()).isEmpty();
    }

    @Test
    void aTypeWithNoSyntaxIsUnknownOnceAndIgnoredFilesAreSkipped() throws IOException {
        write(".gitignore", "target/\n");
        write("a.toml", "# One.\n");
        write("b/c.toml", "# Two.\n");
        write("target/d.bin", "");

        ProjectComments comments = ProjectComments.read(root, Syntax.DEFAULTS);

        assertThat(comments.unknownTypes()).containsExactly(Path.of("a.toml"));
    }

    @Test
    void binaryAndEmptyFilesOfUnknownTypesAreSkipped() throws IOException {
        write("a.png", "\u0089PNG\0\0");
        write(".gitkeep", "");

        assertThat(ProjectComments.read(root, Syntax.DEFAULTS).unknownTypes()).isEmpty();
    }

    @Test
    void aTextFileIsUnknownEvenAfterABinaryOneOfItsType() throws IOException {
        write("a.dat", "\0");
        write("b.dat", "Text.");

        assertThat(ProjectComments.read(root, Syntax.DEFAULTS).unknownTypes())
                .containsExactly(Path.of("b.dat"));
    }

    @Test
    void aKnownTypeIsReadEvenWithAZeroByte() throws IOException {
        write("a.properties", "# One.\nb=\0\n");

        assertThat(ProjectComments.read(root, Syntax.DEFAULTS).blocks())
                .extracting(CommentBlock::text)
                .containsExactly("One.");
    }
}
