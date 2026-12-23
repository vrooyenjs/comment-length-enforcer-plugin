package io.github.vrooyenjs.commentlength.read;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The rules of the root {@code .gitignore} file, so that the checks read the same files as git. It
 * reads comments, {@code !}, a trailing or leading {@code /}, {@code *}, {@code ?} and {@code **};
 * the {@code .git} folder is always skipped.
 */
public final class GitIgnore {

    /** The rules, in the order of the file: the last rule that matches a path decides. */
    private final List<Rule> rules;

    /**
     * Holds the rules.
     *
     * @param rules the rules, in the order of the file
     */
    private GitIgnore(List<Rule> rules) {
        this.rules = List.copyOf(rules);
    }

    /**
     * One line of the file.
     *
     * @param pattern the paths it matches, from the root, with {@code /}
     * @param negated true if the line starts with {@code !}, which includes the path again
     * @param foldersOnly true if the line ends with {@code /}
     */
    private record Rule(Pattern pattern, boolean negated, boolean foldersOnly) {}

    /**
     * The rules of the {@code .gitignore} file in a folder; none if it has no such file.
     *
     * @param root the folder
     * @return the rules
     * @throws IOException if the file cannot be read
     */
    public static GitIgnore of(Path root) throws IOException {
        Path file = root.resolve(".gitignore");
        return parse(Files.exists(file) ? Files.readAllLines(file) : List.of());
    }

    /**
     * The rules of the lines of a {@code .gitignore} file.
     *
     * @param lines the lines
     * @return the rules
     */
    public static GitIgnore parse(List<String> lines) {
        List<Rule> rules = new ArrayList<>();
        for (String raw : lines) {
            String line = raw.stripTrailing();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            boolean negated = line.startsWith("!");
            String glob = negated ? line.substring(1) : line;
            boolean foldersOnly = glob.endsWith("/");
            glob = foldersOnly ? glob.substring(0, glob.length() - 1) : glob;
            boolean anchored = glob.contains("/");
            glob = glob.startsWith("/") ? glob.substring(1) : glob;
            String regex = (anchored ? "" : "(?:.*/)?") + regexOf(glob);
            rules.add(new Rule(Pattern.compile(regex), negated, foldersOnly));
        }
        return new GitIgnore(rules);
    }

    /**
     * Whether git ignores a path.
     *
     * @param path the path from the root, with {@code /}
     * @param folder true if the path is a folder
     * @return true if the last rule that matches it ignores it
     */
    public boolean ignores(String path, boolean folder) {
        boolean ignored = false;
        for (Rule rule : rules) {
            if ((folder || !rule.foldersOnly()) && rule.pattern().matcher(path).matches()) {
                ignored = !rule.negated();
            }
        }
        return ignored;
    }

    /**
     * The files under a root that git does not ignore. An ignored folder is not entered.
     *
     * @param root the root, which holds the {@code .gitignore} file
     * @return the files, sorted
     * @throws IOException if a folder cannot be read
     */
    public List<Path> files(Path root) throws IOException {
        List<Path> files = new ArrayList<>();
        Files.walkFileTree(
                root,
                new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult preVisitDirectory(
                            Path folder, BasicFileAttributes attributes) {
                        String path = pathOf(root, folder);
                        boolean skipped =
                                folder.endsWith(".git") || !path.isEmpty() && ignores(path, true);
                        return skipped ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                        if (!ignores(pathOf(root, file), false)) {
                            files.add(file);
                        }
                        return FileVisitResult.CONTINUE;
                    }
                });
        files.sort(null);
        return files;
    }

    /**
     * A path from the root, with {@code /}.
     *
     * @param root the root
     * @param path the path
     * @return for example {@code game/pom.xml}; empty for the root
     */
    private static String pathOf(Path root, Path path) {
        return root.relativize(path).toString().replace('\\', '/');
    }

    /**
     * A glob as a regular expression: {@code **} for any folders, {@code *} and {@code ?} within
     * one name.
     *
     * @param glob the glob
     * @return the regular expression
     */
    private static String regexOf(String glob) {
        StringBuilder regex = new StringBuilder();
        int at = 0;
        while (at < glob.length()) {
            char c = glob.charAt(at);
            if (glob.startsWith("**/", at)) {
                regex.append("(?:.*/)?");
                at += 3;
            } else if (glob.startsWith("**", at)) {
                regex.append(".*");
                at += 2;
            } else {
                regex.append(
                        switch (c) {
                            case '*' -> "[^/]*";
                            case '?' -> "[^/]";
                            default -> Pattern.quote(String.valueOf(c));
                        });
                at++;
            }
        }
        return regex.toString();
    }
}
