package io.github.vrooyenjs.commentlength.read;

/**
 * One comment as a scanner finds it, before line comments on lines that follow each other are
 * joined into one block.
 *
 * @param start where it starts in the text, at its first marker
 * @param end where it ends in the text, after its last marker
 * @param lineComment true for a comment that runs to the end of its line
 * @param doc true for a doc comment, such as {@code /** *}{@code /}
 * @param body its words, without the comment markers
 */
record RawComment(int start, int end, boolean lineComment, boolean doc, String body) {}
