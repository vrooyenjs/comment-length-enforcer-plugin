package za.co.spies.commentlength.read;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** How a file type writes its comments, and how to read them. */
public enum Syntax {
    /** Java, read with JavaParser. */
    JAVA,
    /** {@code <!-- -->}, as in XML and HTML. */
    MARKUP,
    /** Block comments between a slash-star and a star-slash, as in CSS. */
    SLASH_STAR,
    /** Whole lines after {@code #}, as in properties files and shell scripts. */
    HASH,
    /** {@code <# #>} and whole lines after {@code #}, as in PowerShell. */
    POWERSHELL,
    /** Java line and block comments read as text, for Java snippets and Groovy. */
    JAVA_TEXT,
    /** No comments to read, as in JSON. */
    NONE;

    /** The syntax of each file type that a project has unless it says otherwise. */
    public static final Map<String, Syntax> DEFAULTS =
            Map.ofEntries(
                    Map.entry("java", JAVA),
                    Map.entry("xml", MARKUP),
                    Map.entry("html", MARKUP),
                    Map.entry("css", SLASH_STAR),
                    Map.entry("properties", HASH),
                    Map.entry("config", HASH),
                    Map.entry("gitignore", HASH),
                    Map.entry("pl", HASH),
                    Map.entry("ps1", POWERSHELL),
                    Map.entry("jsh", JAVA_TEXT),
                    Map.entry("groovy", JAVA_TEXT),
                    Map.entry("json", NONE),
                    Map.entry("txt", NONE),
                    Map.entry("md", NONE));

    /** An XML or HTML comment. */
    private static final Pattern MARKUP_COMMENT = Pattern.compile("(?s)<!--(.*?)-->");

    /** A CSS or Java block comment. */
    private static final Pattern SLASH_STAR_COMMENT = Pattern.compile("(?s)/\\*(.*?)\\*/");

    /** A PowerShell block comment. */
    private static final Pattern POWERSHELL_COMMENT = Pattern.compile("(?s)<#(.*?)#>");

    /**
     * The comment blocks of a file in this syntax.
     *
     * @param file the file
     * @param text its text
     * @return the blocks
     * @throws IllegalStateException if a Java file is not valid Java
     */
    public List<CommentBlock> read(Path file, String text) {
        return switch (this) {
            case JAVA -> JavaComments.read(file, text);
            case MARKUP -> enclosed(file, text, MARKUP_COMMENT);
            case SLASH_STAR -> enclosed(file, text, SLASH_STAR_COMMENT);
            case HASH -> runs(file, text, "#");
            case POWERSHELL ->
                    both(enclosed(file, text, POWERSHELL_COMMENT), runs(file, text, "#"));
            case JAVA_TEXT ->
                    both(enclosed(file, text, SLASH_STAR_COMMENT), runs(file, text, "//"));
            case NONE -> List.of();
        };
    }

    /**
     * A file's type: the part of its name after the last dot, or the whole name if it has none.
     *
     * @param file the file
     * @return for example {@code xml} for {@code pom.xml}, or {@code gitignore}
     */
    public static String typeOf(Path file) {
        String name = Objects.toString(file.getFileName(), "");
        return name.substring(name.lastIndexOf('.') + 1);
    }

    /**
     * The comments that open and close with a marker.
     *
     * @param file the file
     * @param text its text
     * @param comment the comment, with its words as group 1
     * @return the blocks
     */
    private static List<CommentBlock> enclosed(Path file, String text, Pattern comment) {
        List<CommentBlock> blocks = new ArrayList<>();
        Matcher matcher = comment.matcher(text);
        while (matcher.find()) {
            int line =
                    1
                            + (int)
                                    text.substring(0, matcher.start())
                                            .chars()
                                            .filter(c -> c == '\n')
                                            .count();
            String words = matcher.group(1).replaceAll("(?m)^\\s*\\*? ?", "").strip();
            blocks.add(new CommentBlock(file, line, CommentKind.OTHER, words));
        }
        return blocks;
    }

    /**
     * The comments that fill whole lines after a marker; lines that follow each other are one
     * block. A {@code #!} line and a {@code #>} block end are not comments.
     *
     * @param file the file
     * @param text its text
     * @param marker the marker at the start of each line
     * @return the blocks
     */
    private static List<CommentBlock> runs(Path file, String text, String marker) {
        List<CommentBlock> blocks = new ArrayList<>();
        String[] lines = text.split("\\R", -1);
        StringBuilder run = new StringBuilder();
        int start = 0;
        for (int i = 0; i <= lines.length; i++) {
            String line = i < lines.length ? lines[i].strip() : "";
            if (line.startsWith(marker) && !line.startsWith("#!") && !line.startsWith("#>")) {
                if (run.isEmpty()) {
                    start = i + 1;
                }
                run.append(line.substring(marker.length()).strip()).append('\n');
            } else if (!run.isEmpty()) {
                blocks.add(
                        new CommentBlock(file, start, CommentKind.OTHER, run.toString().strip()));
                run.setLength(0);
            }
        }
        return blocks;
    }

    /**
     * Two lists of blocks as one.
     *
     * @param first the first
     * @param second the second
     * @return both
     */
    private static List<CommentBlock> both(List<CommentBlock> first, List<CommentBlock> second) {
        List<CommentBlock> blocks = new ArrayList<>(first);
        blocks.addAll(second);
        return blocks;
    }
}
