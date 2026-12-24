package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Covers how comments are read in Groovy, Jenkinsfiles, CSS and SCSS, outside their strings. */
class CStyleCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("Jenkinsfile");

    /** The words of the one comment that most tests expect. */
    private static final String ONE = "One.";

    @Test
    void markersInAJenkinsfilesStringsAreNotComments() {
        String text =
                """
                pipeline {
                  agent any
                  stages {
                    stage('Build') {
                      steps {
                        sh "mvn -B verify -Dout=target/*"
                        sh '''
                          // not a comment
                          curl https://example.com/a
                        '''
                        archiveArtifacts artifacts: 'target/*.jar, **/*.war'
                        junit "**/surefire-reports/*.xml" // One.
                      }
                    }
                  }
                }
                """;

        assertThat(Syntax.JAVA_TEXT.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(tuple(12, CommentKind.OTHER, ONE));
    }

    @Test
    void groovyStringsOfEachKindHoldNoComments() {
        String text =
                """
                def a = \"""
                  /* not one */
                \"""
                def b = $/C:\\dir\\/* not one/$
                def c = "say \\"/* not one\\""
                char d = '"' // One.
                /** Two. */
                """;

        assertThat(Syntax.JAVA_TEXT.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(6, ONE), tuple(7, "Two."));
    }

    @Test
    void cssStringsHoldNoComments() {
        String text =
                """
                a::before { content: "/*"; }
                b { background: url('x.png'); } /* One. */
                c::after { content: '*/'; }
                """;

        assertThat(Syntax.SLASH_STAR.read(Path.of("a.css"), text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(2, ONE));
    }

    @Test
    void cssHasNoLineComments() {
        assertThat(Syntax.SLASH_STAR.read(Path.of("a.css"), "a { color: red; } // not one\n"))
                .isEmpty();
    }

    @Test
    void anUnquotedScssUrlHoldsNoComment() {
        String text =
                """
                .a { background: url(https://example.com/a.png); }
                // One.
                """;

        assertThat(Syntax.JAVA_TEXT.read(Path.of("a.scss"), text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(2, ONE));
    }

    @Test
    void jenkinsfilesAndGradleFilesHaveTheJavaTextSyntax() {
        assertThat(Syntax.DEFAULTS)
                .containsEntry("Jenkinsfile", Syntax.JAVA_TEXT)
                .containsEntry("jenkinsfile", Syntax.JAVA_TEXT)
                .containsEntry("gradle", Syntax.JAVA_TEXT);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "def a = ~/\\/*x/ // One.",
                "if (a ==~ /https?:\\/\\/.*/) {} // One.",
                "a.replaceAll(/[\"']/, '') // One.",
                "def f() { return /it's/ } // One.",
                "def a = /C:\\\\/*/ // One.",
                "def a = b / c / '/*'.size() // One.",
                "def a = b(/* One. */ c)",
                "def a = / 2\n/* One. */",
                "a { font: 12px/1.5 'b'; margin: -$a/2; } // One."
            })
    void aSlashyStringHoldsNoComment(String text) {
        assertThat(Syntax.JAVA_TEXT.read(FILE, text))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }

    @Test
    void cssHasNoSlashyStrings() {
        assertThat(Syntax.SLASH_STAR.read(Path.of("a.css"), "a { b: /x/* One. */ }"))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }
}
