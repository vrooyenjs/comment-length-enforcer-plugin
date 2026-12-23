package io.github.vrooyenjs.commentlength.read;

/** What kind of comment a block is, which decides the limits that apply to it. */
public enum CommentKind {
    /**
     * The doc of a type or a whole file: a Java class, record, enum, interface or package; a
     * TypeScript class, interface, enum, type alias or namespace; a C# class, struct, interface,
     * enum, record, delegate or namespace; a Python module or class docstring; a PowerShell
     * script's help; or the comment that opens a shell script.
     */
    TYPE_DOC,
    /**
     * The doc of a member: a Java, TypeScript or C# method, constructor, field or enum constant, a
     * TypeScript function or property, a C# property or event, a Python function's docstring, a
     * PowerShell function's help, or the comment right above a shell function.
     */
    MEMBER_DOC,
    /** Any other comment, in any file type. */
    OTHER
}
