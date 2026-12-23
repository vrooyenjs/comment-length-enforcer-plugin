package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
}
