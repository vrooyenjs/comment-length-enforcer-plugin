package za.co.spies.commentlength;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.junit.jupiter.api.Test;

/** Covers the check goal: what it says when it runs, and when it is skipped. */
class CheckMojoTest {

    /** A log that keeps its info lines. */
    private static final class KeptLog extends SystemStreamLog {

        /** The info lines, in order. */
        private final List<String> lines = new ArrayList<>();

        @Override
        public void info(CharSequence content) {
            lines.add(content.toString());
        }
    }

    @Test
    void theCheckSaysItRuns() {
        CheckMojo mojo = new CheckMojo();
        KeptLog log = new KeptLog();
        mojo.setLog(log);

        mojo.execute();

        assertThat(log.lines).containsExactly("Checking comments.");
    }

    @Test
    void aSkippedCheckSaysSo() {
        CheckMojo mojo = new CheckMojo();
        KeptLog log = new KeptLog();
        mojo.setLog(log);
        mojo.setSkip(true);

        mojo.execute();

        assertThat(log.lines).containsExactly("Comment check skipped.");
    }
}
