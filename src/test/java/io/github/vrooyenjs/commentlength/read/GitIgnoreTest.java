package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Covers the rules of a {@code .gitignore} file, with lines like those of the root one. */
class GitIgnoreTest {

    /** Rules with each kind of line that the root file uses. */
    private static final GitIgnore RULES =
            GitIgnore.parse(
                    List.of(
                            "# A comment",
                            "",
                            "target/",
                            "!**/src/main/**/target/",
                            ".idea/*",
                            "*.iml",
                            "/nbproject/private/",
                            "build/"));

    /** The name of a file that git does not ignore. */
    private static final String POM = "pom.xml";

    @TempDir private Path root;

    @Test
    void aFolderRuleMatchesAtAnyDepthButNotAFile() {
        assertThat(RULES.ignores("target", true)).isTrue();
        assertThat(RULES.ignores("game/target", true)).isTrue();
        assertThat(RULES.ignores("build", false)).isFalse();
    }

    @Test
    void aNegatedRuleIncludesAPathAgain() {
        assertThat(RULES.ignores("game/src/main/java/target", true)).isFalse();
    }

    @Test
    void starsMatchWithinOneName() {
        assertThat(RULES.ignores(".idea/workspace.xml", false)).isTrue();
        assertThat(RULES.ignores(".idea", true)).isFalse();
        assertThat(RULES.ignores("game/game.iml", false)).isTrue();
        assertThat(RULES.ignores("game/pom.xml", false)).isFalse();
    }

    @Test
    void aSlashAnchorsARuleToTheRoot() {
        assertThat(RULES.ignores("nbproject/private", true)).isTrue();
        assertThat(RULES.ignores("game/nbproject/private", true)).isFalse();
    }

    @Test
    void theFilesAreThoseGitDoesNotIgnore() throws IOException {
        Files.writeString(root.resolve(".gitignore"), "target/\n*.log\n");
        Files.createDirectories(root.resolve("game/target"));
        Files.createDirectories(root.resolve(".git"));
        Files.writeString(root.resolve("game/target/a.xml"), "");
        Files.writeString(root.resolve(".git/config"), "");
        Files.writeString(root.resolve("game/b.log"), "");
        Files.writeString(root.resolve("game/pom.xml"), "");

        assertThat(GitIgnore.of(root).files(root))
                .containsExactly(root.resolve(".gitignore"), root.resolve("game/pom.xml"));
    }

    @Test
    void aFolderWithNoFileHasNoRules() throws IOException {
        assertThat(GitIgnore.of(root).ignores("target", true)).isFalse();
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            quoteCharacter = '"',
            textBlock =
                    """
                    *.py[cod]   | a/b.pyc  | true
                    *.py[cod]   | b.py     | false
                    *.py[cod]   | b.pyx    | false
                    [Bb]in      | Bin      | true
                    v[0-9]      | v7       | true
                    v[0-9]      | vx       | false
                    v[!0-9]     | vx       | true
                    v[^0-9]     | v7       | false
                    a[!b]c      | a/c      | false
                    a[+-0]c     | a/c      | false
                    a[]]        | a]       | true
                    a[b-]       | a-       | true
                    a[\\]b]     | a]       | true
                    a[&&b]      | a&       | true
                    a[z-a]      | am       | false
                    a[!z-a]     | am       | true
                    a[b         | a[b      | false
                    a[b         | ab       | false
                    \\#x        | #x       | true
                    \\!x        | !x       | true
                    a\\*        | a*       | true
                    a\\*        | ab       | false
                    a\\[b]      | a[b]     | true
                    a\\         | a\\      | false
                    a.b         | axb      | false
                    a/**/b      | a/c/d/b  | true
                    a/**        | a/c/d    | true
                    a?c         | a/c      | false
                    """)
    void aGlobMatchesTheFilesThatGitMatches(String rule, String path, boolean ignored) {
        assertThat(GitIgnore.parse(List.of(rule)).ignores(path, false)).isEqualTo(ignored);
    }

    @Test
    void anEscapedSpaceAtTheEndOfARuleStays() {
        GitIgnore rules = GitIgnore.parse(List.of("a\\  ", "b  ", "c\\\\ "));
        assertThat(rules.ignores("a ", false)).isTrue();
        assertThat(rules.ignores("a", false)).isFalse();
        assertThat(rules.ignores("b", false)).isTrue();
        assertThat(rules.ignores("c\\", false)).isTrue();
    }

    /**
     * Makes a symbolic link, or skips the test where the system does not allow one.
     *
     * @param link the link
     * @param target what it points to
     */
    private static void link(Path link, Path target) {
        try {
            Files.createSymbolicLink(link, target);
        } catch (IOException e) {
            assumeTrue(false, "This system does not allow symbolic links: " + e.getMessage());
        }
    }

    @Test
    void symbolicLinksAreNotFollowed(@TempDir Path outside) throws IOException {
        Files.writeString(outside.resolve("secret.txt"), "secret");
        Files.writeString(root.resolve(POM), "");
        link(root.resolve("A.java"), outside.resolve("secret.txt"));
        link(root.resolve("folder"), outside);

        assertThat(GitIgnore.of(root).files(root)).containsExactly(root.resolve(POM));
    }

    @Test
    void aRootThatIsALinkIsRead(@TempDir Path outside) throws IOException {
        Files.writeString(outside.resolve(POM), "");
        Path project = root.resolve("project");
        link(project, outside);

        assertThat(GitIgnore.of(project).files(project)).containsExactly(project.resolve(POM));
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void aJunctionOutOfTheRootIsNotEntered(@TempDir Path outside) throws Exception {
        Files.writeString(outside.resolve("secret.txt"), "secret");
        Files.writeString(root.resolve(POM), "");
        Process process =
                new ProcessBuilder(
                                "cmd",
                                "/c",
                                "mklink",
                                "/J",
                                root.resolve("folder").toString(),
                                outside.toString())
                        .redirectErrorStream(true)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .start();
        assertThat(process.waitFor()).isZero();

        assertThat(GitIgnore.of(root).files(root)).containsExactly(root.resolve(POM));
    }
}
