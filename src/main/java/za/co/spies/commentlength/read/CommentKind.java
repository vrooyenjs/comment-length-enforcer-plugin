package za.co.spies.commentlength.read;

/** What kind of comment a block is, which decides the limits that apply to it. */
public enum CommentKind {
    /** The doc comment of a class, record, enum, interface or package. */
    TYPE_DOC,
    /** The doc comment of a method, constructor, field or enum constant. */
    MEMBER_DOC,
    /** Any other comment, in any file type. */
    OTHER
}
