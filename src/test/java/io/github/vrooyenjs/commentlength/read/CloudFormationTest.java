package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Covers how AWS CloudFormation templates with the {@code .template} type are read. */
class CloudFormationTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("stack.template");

    @Test
    void aYamlTemplateIsReadAsYaml() {
        String text =
                """
                AWSTemplateFormatVersion: "2010-09-09"
                # The bucket for logs.
                Resources:
                  Logs:
                    Type: AWS::S3::Bucket
                    Properties:
                      BucketName: !Sub "${AWS::StackName}-logs #1" # Per stack.
                """;

        assertThat(Syntax.CLOUDFORMATION.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(2, "The bucket for logs."), tuple(7, "Per stack."));
    }

    @Test
    void aJsonTemplateIsReadAsJson() {
        String text =
                """
                \uFEFF  {
                  "AWSTemplateFormatVersion": "2010-09-09",
                  "Description": "Logs # not a comment",
                  "Resources": {}
                }
                """;

        assertThat(Syntax.CLOUDFORMATION.read(FILE, text)).isEmpty();
    }

    @Test
    void templateHasTheCloudFormationSyntax() {
        assertThat(Syntax.DEFAULTS).containsEntry("template", Syntax.CLOUDFORMATION);
    }
}
