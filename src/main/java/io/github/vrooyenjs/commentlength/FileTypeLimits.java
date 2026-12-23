package io.github.vrooyenjs.commentlength;

/** The limits of other comments in one file type, as set in the pom. */
public class FileTypeLimits extends LimitSettings {

    /** The file type, for example {@code xml}. */
    String type;

    /** Makes settings with no type and no limit set; Maven sets the fields. */
    public FileTypeLimits() {
        super();
    }
}
