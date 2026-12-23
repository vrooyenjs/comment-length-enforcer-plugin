package io.github.vrooyenjs.commentlength.read;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The comment blocks of a project: every file that git does not ignore, read in the syntax of its
 * type.
 *
 * @param blocks the blocks, file by file
 * @param unknownTypes one file of each type that has no syntax, from the root
 */
public record ProjectComments(List<CommentBlock> blocks, List<Path> unknownTypes) {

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
                unknown.putIfAbsent(type, root.relativize(file));
            } else if (syntax != Syntax.NONE) {
                blocks.addAll(syntax.read(file, Files.readString(file)));
            }
        }
        return new ProjectComments(blocks, new ArrayList<>(unknown.values()));
    }
}
