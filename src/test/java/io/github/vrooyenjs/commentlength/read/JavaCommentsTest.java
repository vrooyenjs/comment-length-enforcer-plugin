package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Covers how the comments and Javadoc of Java files are read. */
class JavaCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("A.java");

    /** The words of the one comment that some tests expect. */
    private static final String ONE = "One.";

    /**
     * The blocks of a Java text.
     *
     * @param text the text
     * @return the blocks
     */
    private static List<CommentBlock> read(String text) {
        return Syntax.JAVA.read(FILE, text);
    }

    @Test
    void aCommentAfterCodeStandsAloneAndABlankLineEndsARun() {
        String text =
                """
                class A {
                    int a; // One.
                    // Two,
                    // three.

                    // Four.
                    int b; // Five.
                    // Six.
                }
                """;
        assertThat(read(text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(
                        tuple(2, ONE),
                        tuple(3, "Two,\nthree."),
                        tuple(6, "Four."),
                        tuple(7, "Five."),
                        tuple(8, "Six."));
    }

    @Test
    void aBlockCommentAndTheLineCommentAfterItAreTwoBlocks() {
        assertThat(read("class A {\n    /* One. */\n    // Two.\n}\n"))
                .extracting(CommentBlock::text)
                .containsExactly(ONE, "Two.");
    }

    @Test
    void twoCommentsOnOneLineAreReadInTheirOrder() {
        assertThat(read("class A {\n    /* One. */ int a; /* Two. */\n}\n"))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(2, ONE), tuple(2, "Two."));
    }

    @Test
    void eachKindOfTypeTakesATypeDocAndEachMemberAMemberDoc() {
        String text =
                """
                /** A. */
                class A {
                    /** B. */
                    static final int B = 1;
                    /** C. */
                    A() {}
                    /** D. */
                    void d() {}
                    /** E. */
                    enum E {
                        /** F. */
                        F
                    }
                    /** G. */
                    @interface G {
                        /** H. */
                        int h() default 0;
                    }
                    /** I. */
                    interface I {
                        /** J. */
                        void j();
                    }
                    /** K. */
                    record K(int k) {}
                }
                """;
        assertThat(read(text))
                .extracting(CommentBlock::text, CommentBlock::kind)
                .containsExactly(
                        tuple("A.", CommentKind.TYPE_DOC),
                        tuple("B.", CommentKind.MEMBER_DOC),
                        tuple("C.", CommentKind.MEMBER_DOC),
                        tuple("D.", CommentKind.MEMBER_DOC),
                        tuple("E.", CommentKind.TYPE_DOC),
                        tuple("F.", CommentKind.MEMBER_DOC),
                        tuple("G.", CommentKind.TYPE_DOC),
                        tuple("H.", CommentKind.MEMBER_DOC),
                        tuple("I.", CommentKind.TYPE_DOC),
                        tuple("J.", CommentKind.MEMBER_DOC),
                        tuple("K.", CommentKind.TYPE_DOC));
    }

    @Test
    void aDocBeforeTheAnnotationsOfAMemberIsItsDoc() {
        String text =
                "class A {\n    /** One. */\n    @Deprecated\n    @Override\n    void a() {}\n}\n";
        assertThat(read(text))
                .extracting(CommentBlock::line, CommentBlock::kind)
                .containsExactly(tuple(2, CommentKind.MEMBER_DOC));
    }

    @Test
    void aDocBeforeAnImportIsADocOnlyIfItIsOnThePackage() {
        assertThat(read("/** One. */\npackage a;\nimport b.C;\nclass A {}\n"))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.TYPE_DOC);
        assertThat(read("/** One. */\nimport b.C;\nclass A {}\n"))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.OTHER);
    }

    @Test
    void aModuleDocIsATypeDoc() {
        assertThat(read("/** One. */\nmodule a.b {}\n"))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.TYPE_DOC);
    }

    @Test
    void aDocInsideAMethodOrOnALocalVariableIsAnotherComment() {
        String text =
                """
                class A {
                    void a() {
                        /** One. */
                        int b = 1;
                        Runnable r = () -> {
                            /** Two. */
                            System.out.println(b);
                        };
                    }
                }
                """;
        assertThat(read(text))
                .extracting(CommentBlock::text, CommentBlock::kind)
                .containsExactly(tuple(ONE, CommentKind.OTHER), tuple("Two.", CommentKind.OTHER));
    }

    @Test
    void aDocWithNothingAfterItIsAnotherComment() {
        assertThat(read("class A {}\n/** One. */\n"))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.OTHER);
    }

    @Test
    void aBannerOrAnEmptyCommentIsNotADoc() {
        assertThat(read("/*** One. ***/\nclass A {\n    /**/\n    int a;\n}\n"))
                .extracting(CommentBlock::kind, CommentBlock::text)
                .containsExactly(tuple(CommentKind.OTHER, "One. **"), tuple(CommentKind.OTHER, ""));
    }

    @Test
    void stringsTextBlocksAndCharactersHoldNoComments() {
        String text =
                """
                class A {
                    String a = "// not one /* nor this */";
                    String b = \"""
                        // not one
                        /* nor this */
                        \""";
                    char c = '/';
                    int d = 4 / 2; // One.
                }
                """;
        assertThat(read(text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(8, ONE));
    }

    @Test
    void aLicenseHeaderIsAnotherCommentAndKeepsItsLines() {
        String text =
                """
                /*
                 * Licensed under MIT.
                 */
                package a;

                /** One. */
                class A {}
                """;
        assertThat(read(text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(1, CommentKind.OTHER, "Licensed under MIT."),
                        tuple(6, CommentKind.TYPE_DOC, ONE));
    }

    @Test
    void wordsKeepTheirLettersAndTheirParagraphs() {
        String text = "/**\n * Caf\u00e9 \u2013 na\u00efve.\n *\n * Two.\n */\nclass A {}\n";
        assertThat(read(text))
                .extracting(CommentBlock::text)
                .containsExactly("Caf\u00e9 \u2013 na\u00efve.\n\nTwo.");
    }

    @Test
    void tabsBeforeALineCommentStillFillTheLine() {
        assertThat(read("class A {\n\t// One,\n\t// two.\n}\n"))
                .extracting(CommentBlock::text)
                .containsExactly("One,\ntwo.");
    }
}
