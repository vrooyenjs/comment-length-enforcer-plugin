package io.github.vrooyenjs.commentlength.read;

import java.nio.file.Path;

/**
 * One comment block of a file: a doc comment, a block comment, or a run of line comments.
 *
 * @param file the file that holds it
 * @param line the line it starts on, from 1
 * @param kind what kind of comment it is
 * @param text its words, without the comment markers
 */
public record CommentBlock(Path file, int line, CommentKind kind, String text) {}
