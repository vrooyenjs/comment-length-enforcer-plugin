package za.co.spies.commentlength.read;

/** What kind of comment a block is, which decides the limits that apply to it. */
public enum CommentKind {
    /**
     * The doc of a type or a whole file: a Java class, record, enum, interface or package; a
     * TypeScript class, interface, enum, type alias or namespace; a PowerShell script's help; or
     * the comment that opens a shell script.
     */
    TYPE_DOC,
    /**
     * The doc of a member: a Java or TypeScript method, constructor, field or enum constant, a
     * TypeScript function or property, a PowerShell function's help, or the comment right above a
     * shell function.
     */
    MEMBER_DOC,
    /** Any other comment, in any file type. */
    OTHER
}
