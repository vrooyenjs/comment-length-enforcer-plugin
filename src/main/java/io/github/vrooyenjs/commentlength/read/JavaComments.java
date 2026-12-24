package io.github.vrooyenjs.commentlength.read;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.Position;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.PackageDeclaration;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.comments.Comment;
import com.github.javaparser.ast.comments.LineComment;
import com.github.javaparser.ast.modules.ModuleDeclaration;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Reads the comment blocks of a Java file, with JavaParser. */
final class JavaComments {

    /** Not instantiable. */
    private JavaComments() {
        throw new AssertionError("No instances.");
    }

    /**
     * The comment blocks of a Java file. Line comments that fill lines that follow each other are
     * one block. A line comment after code on its line stands alone.
     *
     * @param file the file
     * @param text its text
     * @return the blocks, in the order of the file
     * @throws IllegalStateException if the text is not valid Java
     */
    static List<CommentBlock> read(Path file, String text) {
        JavaParser parser =
                new JavaParser(
                        new ParserConfiguration()
                                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_25));
        ParseResult<CompilationUnit> result = parser.parse(text);
        CompilationUnit unit =
                result.getResult()
                        .filter(parsed -> result.isSuccessful())
                        .orElseThrow(() ->
                                new IllegalStateException(
                                        file + " is not valid Java: " + result.getProblems()));
        String[] lines = text.split("\n", -1);
        List<Comment> comments = new ArrayList<>(unit.getAllComments());
        comments.sort(
                Comparator.comparingInt(JavaComments::lineOf)
                        .thenComparingInt(comment -> beginOf(comment).column));
        List<CommentBlock> blocks = new ArrayList<>();
        int lastRunLine = -1;
        for (Comment comment : comments) {
            int line = lineOf(comment);
            String words = wordsOf(comment);
            boolean fillsLine = comment instanceof LineComment && startsLine(lines, comment);
            if (fillsLine && line == lastRunLine + 1) {
                CommentBlock run = blocks.removeLast();
                blocks.add(
                        new CommentBlock(file, run.line(), run.kind(), run.text() + "\n" + words));
            } else {
                blocks.add(new CommentBlock(file, line, kindOf(comment), words));
            }
            lastRunLine = fillsLine ? line : -1;
        }
        return blocks;
    }

    /**
     * Where a comment starts.
     *
     * @param comment the comment
     * @return its first character
     */
    private static Position beginOf(Comment comment) {
        return comment.getBegin().orElseThrow();
    }

    /**
     * The line a comment starts on.
     *
     * @param comment the comment
     * @return the line, from 1
     */
    private static int lineOf(Comment comment) {
        return beginOf(comment).line;
    }

    /**
     * Whether only space comes before a comment on its line.
     *
     * @param lines the lines of the file
     * @param comment the comment
     * @return true if no code is before it on its line
     */
    private static boolean startsLine(String[] lines, Comment comment) {
        Position begin = beginOf(comment);
        String line = lines[begin.line - 1];
        return line.substring(0, Math.min(begin.column - 1, line.length())).isBlank();
    }

    /**
     * What kind of comment this is. A doc counts only on a type, a package, a module or a member.
     * One that starts with more than two stars, such as a banner, is another comment.
     *
     * @param comment the comment
     * @return a doc comment on a type or a package, on a member, or any other comment
     */
    private static CommentKind kindOf(Comment comment) {
        if (!comment.isJavadocComment() || comment.getContent().startsWith("*")) {
            return CommentKind.OTHER;
        }
        Node node = comment.getCommentedNode().orElse(null);
        if (node instanceof TypeDeclaration<?>
                || node instanceof PackageDeclaration
                || node instanceof CompilationUnit unit && unit.getPackageDeclaration().isPresent()
                || node instanceof ModuleDeclaration) {
            return CommentKind.TYPE_DOC;
        }
        return node instanceof BodyDeclaration<?> ? CommentKind.MEMBER_DOC : CommentKind.OTHER;
    }

    /**
     * A comment's words, without the star at the start of each line.
     *
     * @param comment the comment
     * @return the words
     */
    private static String wordsOf(Comment comment) {
        return comment.getContent().replaceAll("(?m)^\\s*\\*? ?", "").strip();
    }
}
