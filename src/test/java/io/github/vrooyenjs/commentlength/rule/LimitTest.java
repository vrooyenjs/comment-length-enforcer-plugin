package io.github.vrooyenjs.commentlength.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.vrooyenjs.commentlength.read.CommentBlock;
import io.github.vrooyenjs.commentlength.read.CommentKind;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Covers a soft and a hard limit: within, over the soft one, and over the hard one. */
class LimitTest {

    /** A block to judge. */
    private static final CommentBlock BLOCK =
            new CommentBlock(Path.of("A.java"), 1, CommentKind.OTHER, "A.");

    /** Four to warn after, six to fail after. */
    private static final Limit LIMIT = new Limit(4, 6);

    @Test
    void aCountWithinTheSoftLimitIsFine() {
        assertThat(LIMIT.judge(BLOCK, 4, "sentences")).isEmpty();
    }

    @Test
    void aCountOverTheSoftLimitWarns() {
        assertThat(LIMIT.judge(BLOCK, 6, "sentences"))
                .contains(
                        new Finding(BLOCK, Severity.WARN, "has 6 sentences; the soft limit is 4."));
    }

    @Test
    void aCountOverTheHardLimitFails() {
        assertThat(LIMIT.judge(BLOCK, 7, "sentences"))
                .contains(
                        new Finding(BLOCK, Severity.FAIL, "has 7 sentences; the hard limit is 6."));
    }

    @Test
    void aSoftLimitOverTheHardOneIsRefused() {
        assertThatThrownBy(() -> new Limit(5, 4)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Limit(-1, 4)).isInstanceOf(IllegalArgumentException.class);
    }
}
