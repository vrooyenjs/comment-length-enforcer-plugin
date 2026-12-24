package io.github.vrooyenjs.commentlength.read;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The comment blocks of a project: every file that git does not ignore, read in the syntax of its
 * type. A binary or empty file of an unknown type holds no comments, so it is skipped.
 *
 * @param blocks the blocks, file by file
 * @param unknownTypes one file of each type that has no syntax, from the root
 */
public record ProjectComments(List<CommentBlock> blocks, List<Path> unknownTypes) {

    /** How many bytes at the start of a file show whether it is binary, as in git. */
    private static final int START = 8000;

    /**
     * Copies the lists, so that the result cannot change.
     *
     * @param blocks the blocks
     * @param unknownTypes the files of unknown types
     */
    public ProjectComments {
        blocks = List.copyOf(blocks);
        unknownTypes = List.copyOf(unknownTypes);
    }

    /**
     * Reads the comments of a project.
     *
     * @param root the project's folder, which holds its {@code .gitignore}
     * @param syntaxes the syntax of each file type
     * @return the blocks, and the files of types with no syntax
     * @throws IOException if a file cannot be read
     * @throws IllegalStateException if a Java file is not valid Java
     */
    public static ProjectComments read(Path root, Map<String, Syntax> syntaxes) throws IOException {
        List<CommentBlock> blocks = new ArrayList<>();
        Map<String, Path> unknown = new TreeMap<>();
        for (Path file : GitIgnore.of(root).files(root)) {
            String type = Syntax.typeOf(file);
            Syntax syntax = syntaxes.get(type);
            if (syntax == null) {
                if (!unknown.containsKey(type) && hasText(file)) {
                    unknown.put(type, root.relativize(file));
                }
            } else if (syntax != Syntax.NONE) {
                blocks.addAll(syntax.read(file, textOf(file)));
            }
        }
        return new ProjectComments(blocks, new ArrayList<>(unknown.values()));
    }

    /**
     * Whether a file holds text: it is not empty, and no byte near its start is zero.
     *
     * @param file the file
     * @return true if it holds text
     * @throws IOException if it cannot be read
     */
    private static boolean hasText(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] start = in.readNBytes(START);
            for (byte b : start) {
                if (b == 0) {
                    return false;
                }
            }
            return start.length > 0;
        }
    }

    /**
     * A file's text, as UTF-8 if it is valid UTF-8 and else as ISO-8859-1, which reads any bytes.
     * Older files, such as Java properties files, are often ISO-8859-1.
     *
     * @param file the file
     * @return its text
     * @throws IOException if it cannot be read
     */
    static String textOf(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        try {
            return StandardCharsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, StandardCharsets.ISO_8859_1);
        }
    }
}
