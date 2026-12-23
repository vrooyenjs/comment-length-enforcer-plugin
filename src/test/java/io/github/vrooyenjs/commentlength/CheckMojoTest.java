package io.github.vrooyenjs.commentlength;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Covers how the check goal runs: what it logs, and when it fails the build. */
class CheckMojoTest {

    /** The name of the Java file of most tests. */
    private static final String A_JAVA = "A.java";

    /** A doc comment over the hard limit of 6 sentences. */
    private static final String SEVEN =
            "/** One. Two. Three. Four. Five. Six. Seven. */\nclass A {}\n";

    /** The line for a clean project of one block. */
    private static final String ONE_CLEAN =
            "INFO Checked comment blocks: 1. Soft breaks: 0. Hard breaks: 0.";

    /** A log that keeps its lines, each with its level. */
    private static final class KeptLog extends SystemStreamLog {

        /** The lines, in order. */
        private final List<String> lines = new ArrayList<>();

        @Override
        public void info(CharSequence content) {
            lines.add("INFO " + content);
        }

        @Override
        public void warn(CharSequence content) {
            lines.add("WARN " + content);
        }

        @Override
        public void error(CharSequence content) {
            lines.add("ERROR " + content);
        }
    }

    @TempDir private Path root;

    /** The log of the goal. */
    private final KeptLog log = new KeptLog();

    /** The goal, set to check the root. */
    private final CheckMojo mojo = new CheckMojo();

    /** Points the goal at the root and the log. */
    @BeforeEach
    void setUp() {
        mojo.setLog(log);
        mojo.root = root.toFile();
    }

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
    void aSkippedCheckSaysSo() throws Exception {
        mojo.skip = true;

        mojo.execute();

        assertThat(log.lines).containsExactly("INFO Comment check skipped.");
    }

    @Test
    void aCleanProjectPasses() throws Exception {
        write(A_JAVA, "/** Short. */\nclass A {}\n");

        mojo.execute();

        assertThat(log.lines).containsExactly(ONE_CLEAN);
    }

    @Test
    void aSoftBreakOnlyWarns() throws Exception {
        write(A_JAVA, "/** One. Two. Three. Four. Five. */\nclass A {}\n");

        mojo.execute();

        assertThat(log.lines)
                .containsExactly(
                        "WARN A.java:1 has 5 sentences; the soft limit is 4.",
                        "INFO Checked comment blocks: 1. Soft breaks: 1. Hard breaks: 0.");
    }

    @Test
    void aHardBreakIsListedAndFailsTheBuild() throws IOException {
        write("src/A.java", SEVEN);

        assertThatThrownBy(mojo::execute)
                .isInstanceOf(MojoFailureException.class)
                .hasMessage("Comment breaks over a hard limit: 1. Each is listed above.");
        assertThat(log.lines).contains("ERROR src/A.java:1 has 7 sentences; the hard limit is 6.");
    }

    @Test
    void withoutFailOnViolationAHardBreakIsAWarning() throws Exception {
        write(A_JAVA, SEVEN);
        mojo.failOnViolation = false;

        mojo.execute();

        assertThat(log.lines)
                .containsExactly(
                        "WARN A.java:1 has 7 sentences; the hard limit is 6.",
                        "INFO Checked comment blocks: 1. Soft breaks: 0. Hard breaks: 1.");
    }

    @Test
    void aFileTypeWithNoSyntaxFailsTheBuild() throws IOException {
        write("a.toml", "# One.\n");

        assertThatThrownBy(mojo::execute).isInstanceOf(MojoFailureException.class);
        assertThat(log.lines)
                .contains("ERROR a.toml has a file type with no syntax. Set one in <syntaxes>.");
    }

    @Test
    void aSyntaxSetInThePomReadsItsFileType() throws Exception {
        write("a.toml", "# One.\n");
        mojo.syntaxes = Map.of("toml", " hash ");

        mojo.execute();

        assertThat(log.lines).containsExactly(ONE_CLEAN);
    }

    @Test
    void aFileThatIsNotValidJavaStopsTheCheck() throws IOException {
        write(A_JAVA, "class {");

        assertThatThrownBy(mojo::execute)
                .isInstanceOf(MojoExecutionException.class)
                .hasMessageStartingWith("The comment check cannot run:");
    }
}
