package io.github.vrooyenjs.commentlength.rule;

import io.github.vrooyenjs.commentlength.read.CommentBlock;
import io.github.vrooyenjs.commentlength.read.CommentKind;
import io.github.vrooyenjs.commentlength.read.Syntax;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The rules a project's comments must keep: the limits of each kind of comment, the limits of other
 * comments for each file type, and the word lists.
 *
 * @param kinds the limits of each kind of comment; every kind must be there
 * @param otherByType the limits of other comments in a file type, over those of their kind
 * @param wordLists the words that comments must not use
 */
public record Rules(
        Map<CommentKind, KindLimits> kinds,
        Map<String, KindLimits> otherByType,
        List<WordList> wordLists) {

    /** The defaults: soft limits a reader can take in at once, hard limits half again. */
    public static final Rules DEFAULTS =
            new Rules(
                    Map.of(
                            CommentKind.TYPE_DOC,
                            new KindLimits(new Limit(4, 6), new Limit(100, 150)),
                            CommentKind.MEMBER_DOC,
                            new KindLimits(new Limit(4, 6), new Limit(60, 90)),
                            CommentKind.OTHER,
                            new KindLimits(new Limit(4, 6), Limit.NONE)),
                    Map.of(),
                    List.of(WordList.SOURCE_NOTES, WordList.HISTORY_WORDS));

    /**
     * The end of a sentence: a full stop, question mark or exclamation mark before a space, with
     * any closing quotes and brackets between them.
     */
    private static final Pattern SENTENCE_END =
            Pattern.compile("[.!?][)\\]\"'\u2019\u201d]*(?=\\s|$)");

    /** A white space run, between words. */
    private static final Pattern SPACE = Pattern.compile("\\s+");

    /**
     * Copies the settings, and checks that every kind has limits.
     *
     * @param kinds the limits of each kind
     * @param otherByType the limits of other comments by file type
     * @param wordLists the word lists
     * @throws IllegalArgumentException if a kind has no limits
     */
    public Rules {
        kinds = Map.copyOf(kinds);
        otherByType = Map.copyOf(otherByType);
        wordLists = List.copyOf(wordLists);
        for (CommentKind kind : CommentKind.values()) {
            if (!kinds.containsKey(kind)) {
                throw new IllegalArgumentException("The rules need limits for " + kind + ".");
            }
        }
    }

    /**
     * Checks a block against every rule. In a doc comment, the limits count only its description,
     * the text before its first tag.
     *
     * @param block the block
     * @return each break, failures and warnings
     */
    public List<Finding> check(CommentBlock block) {
        KindLimits limits = limitsOf(block);
        String description = prose(descriptionOf(block));
        List<Finding> findings = new ArrayList<>();
        limits.sentences()
                .judge(block, SENTENCE_END.matcher(description).results().count(), "sentences")
                .ifPresent(findings::add);
        String words = description.strip();
        limits.words()
                .judge(block, words.isEmpty() ? 0 : SPACE.split(words).length, "words")
                .ifPresent(findings::add);
        String all = prose(block.text());
        for (WordList list : wordLists) {
            list.judge(block, all).ifPresent(findings::add);
        }
        return findings;
    }

    /**
     * The limits that apply to a block: those of its file type for another comment, if set, or else
     * those of its kind.
     *
     * @param block the block
     * @return the limits
     */
    private KindLimits limitsOf(CommentBlock block) {
        KindLimits byType =
                block.kind() == CommentKind.OTHER
                        ? otherByType.get(Syntax.typeOf(block.file()))
                        : null;
        return byType == null ? kinds.get(block.kind()) : byType;
    }

    /**
     * The part of a block that the limits count: a doc comment's text before its first tag, or all
     * of another comment.
     *
     * @param block the block
     * @return the text
     */
    private static String descriptionOf(CommentBlock block) {
        return block.kind() == CommentKind.OTHER
                ? block.text()
                : block.text().split("(?m)^\\s*@\\w+", 2)[0];
    }

    /**
     * A comment's prose: inline tags as one word, with no code blocks, HTML tags, abbreviations,
     * decimal points or dots in the middle of a sentence to count as sentence ends.
     *
     * @param text the comment's text
     * @return the prose
     */
    static String prose(String text) {
        return text.replaceAll("(?s)<pre>.*?</pre>", " ")
                .replaceAll("\\{@\\w+[^}]*}", "X")
                .replaceAll("</?[A-Za-z][^<>]*>", " ")
                .replaceAll("\\b(?:[Ee]\\.g|[Ii]\\.e|etc|vs|cf|approx|Mr|Mrs|Ms|Dr)\\.", "X")
                .replaceAll("\\.{3}(?=\\s+[a-z])", " ")
                .replaceAll("(\\d)\\.(\\d)", "$1$2");
    }
}
