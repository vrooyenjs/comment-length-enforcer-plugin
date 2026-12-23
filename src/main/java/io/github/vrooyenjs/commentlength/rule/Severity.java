package io.github.vrooyenjs.commentlength.rule;

/** What a break of a rule does to the build. */
public enum Severity {
    /** Logs a warning; the build goes on. */
    WARN,
    /** Fails the build. */
    FAIL
}
