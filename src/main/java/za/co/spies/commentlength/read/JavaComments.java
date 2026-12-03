package za.co.spies.commentlength.read;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.PackageDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.comments.Comment;
import com.github.javaparser.ast.comments.LineComment;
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
     * The comment blocks of a Java file. Line comments on lines that follow each other are one
     * block.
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
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                file
                                                        + " is not valid Java: "
                                                        + result.getProblems()));
        List<Comment> comments = new ArrayList<>(unit.getAllComments());
        comments.sort(Comparator.comparingInt(JavaComments::lineOf));
        List<CommentBlock> blocks = new ArrayList<>();
        int lastLine = -1;
        for (Comment comment : comments) {
            int line = lineOf(comment);
            String words = wordsOf(comment);
            if (comment instanceof LineComment && line == lastLine + 1) {
                CommentBlock run = blocks.removeLast();
                blocks.add(
                        new CommentBlock(file, run.line(), run.kind(), run.text() + "\n" + words));
            } else {
                blocks.add(new CommentBlock(file, line, kindOf(comment), words));
            }
            lastLine = comment instanceof LineComment ? line : -1;
        }
        return blocks;
    }

    /**
     * The line a comment starts on.
     *
     * @param comment the comment
     * @return the line, from 1
     */
    private static int lineOf(Comment comment) {
        return comment.getBegin().orElseThrow().line;
    }

    /**
     * What kind of comment this is.
     *
     * @param comment the comment
     * @return a doc comment on a type or a package, on a member, or any other comment
     */
    private static CommentKind kindOf(Comment comment) {
        if (!comment.isJavadocComment()) {
            return CommentKind.OTHER;
        }
        Node node = comment.getCommentedNode().orElse(null);
        return node instanceof TypeDeclaration<?>
                        || node instanceof PackageDeclaration
                        || node instanceof CompilationUnit
                ? CommentKind.TYPE_DOC
                : CommentKind.MEMBER_DOC;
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
