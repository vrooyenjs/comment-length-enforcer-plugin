package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Covers how the comments of YAML files are read. */
class YamlCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("a.yml");

    @Test
    void wholeLineCommentsJoinAndTrailingOnesStandAlone() {
        String text =
                """
                # yaml-language-server: $schema=https://example.com/schema.json
                # Builds the app,
                # then tests it.
                on: push
                jobs:
                  build:
                    runs-on: ubuntu-latest # The cheapest.
                """;

        assertThat(Syntax.YAML.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(2, CommentKind.OTHER, "Builds the app,\nthen tests it."),
                        tuple(7, CommentKind.OTHER, "The cheapest."));
    }

    @Test
    void quotedStringsAndWordsHoldNoComments() {
        String text =
                """
                a: 'it''s # not one'
                b: "say \\"# not one\\""
                c: color#red
                d: it's # One.
                e: [ 'x # y', "z" ] # Two.
                f: "two
                  lines # not one"
                """;

        assertThat(Syntax.YAML.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(4, "One."), tuple(5, "Two."));
    }

    @Test
    void blockScalarsHoldNoComments() {
        String text =
                """
                run: | # One.
                  # not one
                  echo hi

                  # nor this
                steps:
                  - >-
                    # not one
                  # Two.
                """;

        assertThat(Syntax.YAML.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(1, "One."), tuple(9, "Two."));
    }

    @Test
    void cloudFormationTagsAndAnchorsComeBeforeAQuotedString() {
        String text =
                """
                Resources:
                  Topic:
                    Type: AWS::SNS::Topic
                    Properties:
                      TopicName: !Sub "${AWS::StackName}-alerts #1"
                      DisplayName: &name !Join ['', ['a #', !Ref Env]]
                      KmsMasterKeyId: !!str 'alias/x # y' # One.
                      Tags:
                        - Key: Script
                          Value: !Sub |
                            # not one
                """;

        assertThat(Syntax.YAML.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(7, "One."));
    }

    @Test
    void yamlAndYmlHaveTheYamlSyntax() {
        assertThat(Syntax.DEFAULTS)
                .containsEntry("yaml", Syntax.YAML)
                .containsEntry("yml", Syntax.YAML);
    }
}
