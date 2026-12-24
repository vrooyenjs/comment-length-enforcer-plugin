package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Covers how the comments of HCL files, such as Terraform files, are read. */
class HclCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("main.tf");

    /** The words of the one comment that some tests expect. */
    private static final String ONE = "One.";

    @Test
    void eachCommentStyleIsRead() {
        String text =
                """
                # Makes the bucket,
                // with logs.
                resource "aws_s3_bucket" "logs" {
                  /*
                   * Unique per account.
                   */
                  bucket = "logs-${var.env}" # The name.
                }
                """;

        assertThat(Syntax.HCL.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(1, CommentKind.OTHER, "Makes the bucket,\nwith logs."),
                        tuple(4, CommentKind.OTHER, "Unique per account."),
                        tuple(7, CommentKind.OTHER, "The name."));
    }

    @Test
    void stringsAndTemplatesHoldNoComments() {
        String text =
                """
                a = "https://example.com/#top"
                b = "${join("/*", ["x", "y"])} # not one */"
                c = "$${literal} %%{literal} # not one"
                d = "say \\"# not one\\""
                e = "%{ if var.on }# not one%{ endif }" # One.
                """;

        assertThat(Syntax.HCL.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(5, ONE));
    }

    @Test
    void heredocsHoldNoComments() {
        String text =
                """
                user_data = <<-EOT
                  #!/bin/bash
                  # not one
                  echo "// nor this"
                  EOT
                policy = <<EOF
                /* not one */
                EOF
                # One.
                """;

        assertThat(Syntax.HCL.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(9, ONE));
    }

    @Test
    void linterAndScannerDirectivesAreSkipped() {
        String text =
                """
                # tflint-ignore: terraform_unused_declarations
                #tfsec:ignore:aws-s3-enable-bucket-logging
                # trivy:ignore:AVD-AWS-0089
                # checkov:skip=CKV_AWS_18: Logs go elsewhere.
                // kics-scan ignore-line
                # One.
                variable "env" {}
                """;

        assertThat(Syntax.HCL.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(6, ONE));
    }

    @Test
    void anUnclosedHeredocOrStringRunsToTheEnd() {
        assertThat(Syntax.HCL.read(FILE, "a = <<EOT\n# not one\n")).isEmpty();
        assertThat(Syntax.HCL.read(FILE, "a = \"${b")).isEmpty();
    }

    @Test
    void terraformTypesHaveTheHclSyntax() {
        assertThat(Syntax.DEFAULTS)
                .containsEntry("tf", Syntax.HCL)
                .containsEntry("tfvars", Syntax.HCL)
                .containsEntry("hcl", Syntax.HCL)
                .containsEntry("tofu", Syntax.HCL);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "a = \"${b(\"c # d\", { e = \"}\" })} # f\" # One.",
                "a = \"$${b} # c\" # One.",
                "a = \"%{ if b }# c%{ endif }\" // One.",
                "a = \"\" # One.",
                "a = \"b \\\" # c\" # One.",
                "a = b / c # One.",
                "a = 1 << 2 # One.",
                "a = \"${<<EOT\n# no \"\nEOT\n}\" # One.",
                "a = <<-EOT\n  # no\n  EOTX\n  EOT\n# One.",
                "#One."
            })
    void theCommentAfterAStringOrATemplateIsRead(String text) {
        assertThat(Syntax.HCL.read(FILE, text)).extracting(CommentBlock::text).containsExactly(ONE);
    }
}
