package io.github.vrooyenjs.commentlength.rule;

import io.github.vrooyenjs.commentlength.read.CommentBlock;

/**
 * A break of a rule by one comment block.
 *
 * @param block the block
 * @param severity whether it warns or fails the build
 * @param why what is wrong, for example {@code has 7 sentences; the hard limit is 6.}
 */
public record Finding(CommentBlock block, Severity severity, String why) {}
