package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Covers how the comments of PowerShell files are read. */
class PowerShellCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("a.ps1");

    /** The words of the one comment that most tests expect. */
    private static final String ONE = "One.";

    @Test
    void scriptHelpIsATypeDocAndFunctionHelpIsAMemberDoc() {
        String text =
                """
                #requires -Version 7
                <#
                    .SYNOPSIS
                    Deploys the app.

                    .PARAMETER Target
                    Where to deploy it.
                #>
                [CmdletBinding()]
                param([string] $Target)

                # Builds the app,
                # then copies it.
                function Publish-App {
                    <#
                    .SYNOPSIS
                    Copies the app.
                    #>
                    param()
                    Copy-Item $Path $Target # At once.
                }
                """;

        assertThat(Syntax.POWERSHELL.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(
                                2,
                                CommentKind.TYPE_DOC,
                                "Deploys the app.\n@parameter Target\nWhere to deploy it."),
                        tuple(12, CommentKind.OTHER, "Builds the app,\nthen copies it."),
                        tuple(15, CommentKind.MEMBER_DOC, "Copies the app."),
                        tuple(20, CommentKind.OTHER, "At once."));
    }

    @Test
    void helpRightAboveAFunctionIsTheFunctionsHelp() {
        String near = "# .SYNOPSIS\n# Gets one.\nfunction Get-One {}\n";
        String far = "<#\n.SYNOPSIS\nThe script.\n#>\n\n\nfunction Get-One {}\n";
        String atTheEnd = "function Get-One {\n  1\n  <#\n  .SYNOPSIS\n  Gets one.\n  #>\n}\n";

        assertThat(Syntax.POWERSHELL.read(FILE, near))
                .extracting(CommentBlock::kind, CommentBlock::text)
                .containsExactly(tuple(CommentKind.MEMBER_DOC, "Gets one."));
        assertThat(Syntax.POWERSHELL.read(FILE, far))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.TYPE_DOC);
        assertThat(Syntax.POWERSHELL.read(FILE, atTheEnd))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.MEMBER_DOC);
    }

    @Test
    void theDescriptionComesBeforeEveryOtherSection() {
        String help = ".SYNOPSIS\nOne.\n.EXAMPLE\nGet-One\n.DESCRIPTION Two.\nThree.\n.NOTES";

        assertThat(PowerShellComments.help(help))
                .isEqualTo("One.\nTwo.\nThree.\n@example\nGet-One\n@notes");
    }

    @Test
    void stringsHereStringsAndWordsHoldNoComments() {
        String text =
                """
                $a = 'it''s # not one'
                $b = "say `"# not one`" <# nor this #>"
                $c = @"
                # not one
                "@
                $d = @'
                <# not one #>
                '@
                Write-Output a#b `#c
                $e = 1 <# One. #> + 2
                """;

        assertThat(Syntax.POWERSHELL.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(10, ONE));
    }

    @Test
    void regionsAndTheSignatureBlockAreSkipped() {
        String text =
                """
                #region Setup
                $a = 1
                #endregion
                # One.

                # SIG # Begin signature block
                # MIIFuQYJKoZIhvcNAQcCoIIFqjCCBaYCAQExCzAJBgUrDgMCGgUAMGkGCisGAQQB
                # SIG # End signature block
                """;

        assertThat(Syntax.POWERSHELL.read(FILE, text))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }

    @Test
    void anUnclosedBlockOrHereStringRunsToTheEnd() {
        assertThat(Syntax.POWERSHELL.read(FILE, "$a = 1\n<# One."))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
        assertThat(Syntax.POWERSHELL.read(FILE, "$a = @'\n# not one\n")).isEmpty();
        assertThat(Syntax.POWERSHELL.read(FILE, "# SIG # Begin signature block\n# AAAA\n"))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "$a = \"b $(\"c # d\") e\" # One.",
                "$a = \"b $($c.Replace(\"(\", ' # ')) e\" # One.",
                "$a = \"b $( # One.\n c) d\"",
                "$a = \"b $(@{ c = \"$(\"# d\")\" }) # e\" # One.",
                "$a = \"b `$(\" # One.",
                "$a = \"b \"\"# c\"\" d\" # One.",
                "$a = 'b ''# c'' $(' # One.",
                "$a = \"$b # c\" # One.",
                "$a = @'\n\"$( # no\n'@ # One.",
                "$a = $b.Length#c # One.",
                "#Requires -Version 7\n$a = 1 # One.",
                "$a = \"$\" # One."
            })
    void theCommentAfterNestedQuotesIsRead(String text) {
        assertThat(Syntax.POWERSHELL.read(FILE, text))
                .extracting(CommentBlock::text)
                .containsExactly(ONE);
    }

    @Test
    void aDirectiveHasNoSpaceAfterItsMarker() {
        assertThat(
                        Syntax.POWERSHELL.read(
                                FILE, "# Requires a sign-in.\n$a = 1\n# Region two is slow.\n"))
                .extracting(CommentBlock::text)
                .containsExactly("Requires a sign-in.", "Region two is slow.");
    }
}
