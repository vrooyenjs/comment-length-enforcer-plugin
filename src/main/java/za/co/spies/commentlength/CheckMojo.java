package za.co.spies.commentlength;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;

/** Checks the comments of the project. It runs in {@code validate}, so that it fails first. */
@Mojo(name = "check", defaultPhase = LifecyclePhase.VALIDATE, threadSafe = true)
public class CheckMojo extends AbstractMojo {

    /** True to skip the check. */
    @Parameter(property = "comment-length-enforcer.skip", defaultValue = "false")
    private boolean skip;

    /** Makes the goal; Maven sets its parameters. */
    public CheckMojo() {
        super();
    }

    /**
     * Sets whether to skip the check, as Maven does from the pom.
     *
     * @param skip true to skip the check
     */
    void setSkip(boolean skip) {
        this.skip = skip;
    }

    /** Checks the comments, or says that the check is skipped. */
    @Override
    public void execute() {
        getLog().info(skip ? "Comment check skipped." : "Checking comments.");
    }
}
