package io.github.vrooyenjs.commentlength;

import io.github.vrooyenjs.commentlength.read.CommentBlock;
import io.github.vrooyenjs.commentlength.read.CommentKind;
import io.github.vrooyenjs.commentlength.read.ProjectComments;
import io.github.vrooyenjs.commentlength.read.Syntax;
import io.github.vrooyenjs.commentlength.rule.Finding;
import io.github.vrooyenjs.commentlength.rule.KindLimits;
import io.github.vrooyenjs.commentlength.rule.Rules;
import io.github.vrooyenjs.commentlength.rule.Severity;
import io.github.vrooyenjs.commentlength.rule.WordList;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/**
 * Checks the comments of the project. It runs in {@code validate}, so that it fails first. It logs
 * each soft break as a warning, and lists each hard break before it fails the build.
 */
@Mojo(name = "check", defaultPhase = LifecyclePhase.VALIDATE, threadSafe = true)
public class CheckMojo extends AbstractMojo {

    /** True to skip the check. */
    @Parameter(property = "comment-length-enforcer.skip", defaultValue = "false")
    boolean skip;

    /** True to fail the build on a hard break; false to log it as a warning. */
    @Parameter(property = "comment-length-enforcer.failOnViolation", defaultValue = "true")
    boolean failOnViolation = true;

    /** The folder to check, which holds the {@code .gitignore} file. */
    @Parameter(defaultValue = "${project.basedir}", required = true)
    File root;

    /** The limits of the doc comment of a type or a package. */
    @Parameter LimitSettings typeDoc;

    /** The limits of the doc comment of a member. */
    @Parameter LimitSettings memberDoc;

    /** The limits of every other comment. */
    @Parameter LimitSettings other;

    /** The limits of other comments in a file type, over those of {@code other}. */
    @Parameter List<FileTypeLimits> fileTypes;

    /** The words that name where a rule came from. */
    @Parameter WordListSettings sourceNotes;

    /** The words that describe old code. */
    @Parameter WordListSettings historyWords;

    /** The syntax of each file type, over the defaults: for example {@code <toml>HASH</toml>}. */
    @Parameter Map<String, String> syntaxes;

    /** Makes the goal; Maven sets its parameters. */
    public CheckMojo() {
        super();
    }

    /**
     * Checks the comments, or says that the check is skipped.
     *
     * @throws MojoExecutionException if a setting is wrong or a file cannot be read
     * @throws MojoFailureException if a comment breaks a hard limit
     */
    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        if (skip) {
            getLog().info("Comment check skipped.");
            return;
        }
        long hardBreaks;
        try {
            hardBreaks = check(root.toPath(), rules(), allSyntaxes());
        } catch (IOException | IllegalArgumentException | IllegalStateException e) {
            throw new MojoExecutionException("The comment check cannot run: " + e.getMessage(), e);
        }
        if (hardBreaks > 0 && failOnViolation) {
            throw new MojoFailureException(
                    "Comment breaks over a hard limit: " + hardBreaks + ". Each is listed above.");
        }
    }

    /**
     * Checks the comments of a folder, and logs each break.
     *
     * @param folder the folder
     * @param rules the rules
     * @param types the syntax of each file type
     * @return the count of hard breaks
     * @throws IOException if a file cannot be read
     */
    private long check(Path folder, Rules rules, Map<String, Syntax> types) throws IOException {
        Consumer<CharSequence> fail = failOnViolation ? getLog()::error : getLog()::warn;
        ProjectComments comments = ProjectComments.read(folder, types);
        long hardBreaks = 0;
        long softBreaks = 0;
        for (Path file : comments.unknownTypes()) {
            fail.accept(nameOf(file) + " has a file type with no syntax. Set one in <syntaxes>.");
            hardBreaks++;
        }
        for (CommentBlock block : comments.blocks()) {
            for (Finding finding : rules.check(block)) {
                String line =
                        nameOf(folder.relativize(block.file()))
                                + ":"
                                + block.line()
                                + " "
                                + finding.why();
                if (finding.severity() == Severity.FAIL) {
                    fail.accept(line);
                    hardBreaks++;
                } else {
                    getLog().warn(line);
                    softBreaks++;
                }
            }
        }
        getLog().info(
                        "Checked comment blocks: "
                                + comments.blocks().size()
                                + ". Soft breaks: "
                                + softBreaks
                                + ". Hard breaks: "
                                + hardBreaks
                                + ".");
        return hardBreaks;
    }

    /**
     * A path with {@code /}, the same on each system.
     *
     * @param path the path from the root
     * @return the name
     */
    private static String nameOf(Path path) {
        return path.toString().replace('\\', '/');
    }

    /**
     * The rules: the defaults, with the settings over them.
     *
     * @return the rules
     * @throws IllegalArgumentException if a setting is wrong
     */
    Rules rules() {
        Map<CommentKind, KindLimits> kinds = new EnumMap<>(CommentKind.class);
        Map<CommentKind, KindLimits> defaults = Rules.DEFAULTS.kinds();
        kinds.put(
                CommentKind.TYPE_DOC,
                LimitSettings.over(typeDoc, defaults.get(CommentKind.TYPE_DOC)));
        kinds.put(
                CommentKind.MEMBER_DOC,
                LimitSettings.over(memberDoc, defaults.get(CommentKind.MEMBER_DOC)));
        kinds.put(CommentKind.OTHER, LimitSettings.over(other, defaults.get(CommentKind.OTHER)));
        Map<String, KindLimits> byType = new HashMap<>();
        for (FileTypeLimits limits : fileTypes == null ? List.<FileTypeLimits>of() : fileTypes) {
            if (limits.type == null) {
                throw new IllegalArgumentException("Each <fileType> needs a <type>.");
            }
            byType.put(limits.type, LimitSettings.over(limits, kinds.get(CommentKind.OTHER)));
        }
        return new Rules(
                kinds,
                byType,
                List.of(
                        WordListSettings.over(sourceNotes, WordList.SOURCE_NOTES),
                        WordListSettings.over(historyWords, WordList.HISTORY_WORDS)));
    }

    /**
     * The syntax of each file type: the defaults, with the settings over them.
     *
     * @return the syntaxes
     * @throws IllegalArgumentException if a setting names no syntax
     */
    Map<String, Syntax> allSyntaxes() {
        Map<String, Syntax> all = new HashMap<>(Syntax.DEFAULTS);
        if (syntaxes != null) {
            syntaxes.forEach((type, name) ->
                    all.put(type, Syntax.valueOf(name.strip().toUpperCase(Locale.ROOT))));
        }
        return all;
    }
}
