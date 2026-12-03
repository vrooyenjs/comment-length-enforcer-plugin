package za.co.spies.commentlength;

import java.util.regex.Pattern;
import za.co.spies.commentlength.rule.Severity;
import za.co.spies.commentlength.rule.WordList;

/** A word list as set in the pom: its words and its severity. A value not set keeps its default. */
public class WordListSettings {

    /** The words, as a regular expression, or null. */
    String pattern;

    /** What a break does to the build, {@code WARN} or {@code FAIL}, or null. */
    Severity severity;

    /** Makes settings with no value set; Maven sets the fields. */
    public WordListSettings() {
        super();
    }

    /**
     * A word list with its settings over its defaults.
     *
     * @param settings the settings, or null for none
     * @param defaults the default list
     * @return the list
     * @throws java.util.regex.PatternSyntaxException if the pattern is not a regular expression
     */
    static WordList over(WordListSettings settings, WordList defaults) {
        return settings == null
                ? defaults
                : new WordList(
                        defaults.why(),
                        settings.pattern == null
                                ? defaults.words()
                                : Pattern.compile(settings.pattern),
                        settings.severity == null ? defaults.severity() : settings.severity);
    }
}
