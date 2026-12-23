package io.github.vrooyenjs.commentlength.rule;

import io.github.vrooyenjs.commentlength.read.CommentBlock;
import java.util.Optional;

/**
 * A soft and a hard limit on a count: over the soft one warns, over the hard one fails.
 *
 * @param soft the most before a warning; zero or more
 * @param hard the most before a failure; at least the soft limit
 */
public record Limit(int soft, int hard) {

    /** No limit at all. */
    public static final Limit NONE = new Limit(Integer.MAX_VALUE, Integer.MAX_VALUE);

    /**
     * Checks the limits.
     *
     * @param soft the most before a warning
     * @param hard the most before a failure
     * @throws IllegalArgumentException if the soft limit is negative or over the hard one
     */
    public Limit {
        if (soft < 0 || hard < soft) {
            throw new IllegalArgumentException(
                    "A limit needs 0 <= soft <= hard, but had " + soft + " and " + hard + ".");
        }
    }

    /**
     * Judges a count of a block against the limits.
     *
     * @param block the block
     * @param count how many it has
     * @param unit what is counted, for example {@code sentences}
     * @return a failure over the hard limit, a warning over the soft one, or empty
     */
    public Optional<Finding> judge(CommentBlock block, long count, String unit) {
        if (count > hard) {
            return Optional.of(
                    new Finding(
                            block,
                            Severity.FAIL,
                            "has " + count + " " + unit + "; the hard limit is " + hard + "."));
        }
        if (count > soft) {
            return Optional.of(
                    new Finding(
                            block,
                            Severity.WARN,
                            "has " + count + " " + unit + "; the soft limit is " + soft + "."));
        }
        return Optional.empty();
    }
}
