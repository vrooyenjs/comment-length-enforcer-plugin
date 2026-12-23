package io.github.vrooyenjs.commentlength;

import io.github.vrooyenjs.commentlength.rule.KindLimits;
import io.github.vrooyenjs.commentlength.rule.Limit;

/** The limits of one kind of comment, as set in the pom. A limit not set keeps its default. */
public class LimitSettings {

    /** The most sentences before a warning, or null. */
    Integer softSentences;

    /** The most sentences before a failure, or null. */
    Integer hardSentences;

    /** The most words before a warning, or null. */
    Integer softWords;

    /** The most words before a failure, or null. */
    Integer hardWords;

    /** Makes settings with no limit set; Maven sets the fields. */
    public LimitSettings() {
        super();
    }

    /**
     * The limits of settings over their defaults.
     *
     * @param settings the settings, or null for none
     * @param defaults the defaults
     * @return the limits
     */
    static KindLimits over(LimitSettings settings, KindLimits defaults) {
        return settings == null
                ? defaults
                : new KindLimits(
                        limit(defaults.sentences(), settings.softSentences, settings.hardSentences),
                        limit(defaults.words(), settings.softWords, settings.hardWords));
    }

    /**
     * A limit over its default. A soft limit set alone raises the hard default to it. A hard limit
     * set alone lowers the soft default to it.
     *
     * @param defaults the default limit
     * @param soft the soft limit, or null
     * @param hard the hard limit, or null
     * @return the limit
     */
    private static Limit limit(Limit defaults, Integer soft, Integer hard) {
        int most = hard != null ? hard : Math.max(defaults.hard(), soft == null ? 0 : soft);
        return new Limit(soft != null ? soft : Math.min(defaults.soft(), most), most);
    }
}
