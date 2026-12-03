package za.co.spies.commentlength.rule;

/**
 * The limits for one kind of comment.
 *
 * @param sentences the limit on sentences
 * @param words the limit on words
 */
public record KindLimits(Limit sentences, Limit words) {}
