package io.github.vrooyenjs.commentlength;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.vrooyenjs.commentlength.read.CommentKind;
import io.github.vrooyenjs.commentlength.read.Syntax;
import io.github.vrooyenjs.commentlength.rule.KindLimits;
import io.github.vrooyenjs.commentlength.rule.Limit;
import io.github.vrooyenjs.commentlength.rule.Rules;
import io.github.vrooyenjs.commentlength.rule.Severity;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Covers how the settings of the pom change the rules and the syntaxes. */
class CheckMojoSettingsTest {

    /** The goal, with no settings. */
    private final CheckMojo mojo = new CheckMojo();

    @Test
    void withNoSettingsTheRulesAndSyntaxesAreTheDefaults() {
        assertThat(mojo.rules()).isEqualTo(Rules.DEFAULTS);
        assertThat(mojo.allSyntaxes()).isEqualTo(Syntax.DEFAULTS);
    }

    @Test
    void aHardLimitSetAloneLowersTheSoftDefault() {
        LimitSettings typeDoc = new LimitSettings();
        typeDoc.hardSentences = 4;
        typeDoc.hardWords = 100;
        mojo.typeDoc = typeDoc;

        assertThat(mojo.rules().kinds().get(CommentKind.TYPE_DOC))
                .isEqualTo(new KindLimits(new Limit(4, 4), new Limit(100, 100)));
    }

    @Test
    void aSoftLimitSetAloneRaisesTheHardDefault() {
        LimitSettings memberDoc = new LimitSettings();
        memberDoc.softSentences = 8;
        memberDoc.softWords = 20;
        mojo.memberDoc = memberDoc;

        assertThat(mojo.rules().kinds().get(CommentKind.MEMBER_DOC))
                .isEqualTo(new KindLimits(new Limit(8, 8), new Limit(20, 90)));
    }

    @Test
    void aFileTypeHasLimitsOverThoseOfOtherComments() {
        LimitSettings other = new LimitSettings();
        other.hardSentences = 4;
        mojo.other = other;
        FileTypeLimits xml = new FileTypeLimits();
        xml.type = "xml";
        xml.softSentences = 10;
        mojo.fileTypes = List.of(xml);

        Rules rules = mojo.rules();

        assertThat(rules.kinds().get(CommentKind.OTHER).sentences()).isEqualTo(new Limit(4, 4));
        assertThat(rules.otherByType().get("xml"))
                .isEqualTo(new KindLimits(new Limit(10, 10), Limit.NONE));
    }

    @Test
    void aFileTypeNeedsItsType() {
        mojo.fileTypes = List.of(new FileTypeLimits());

        assertThatThrownBy(mojo::rules)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Each <fileType> needs a <type>.");
    }

    @Test
    void aWordListCanWarnOrHaveItsOwnWords() {
        WordListSettings notes = new WordListSettings();
        notes.pattern = "TODO";
        WordListSettings history = new WordListSettings();
        history.severity = Severity.WARN;
        mojo.sourceNotes = notes;
        mojo.historyWords = history;

        Rules rules = mojo.rules();

        assertThat(rules.wordLists().get(0).words().pattern()).isEqualTo("TODO");
        assertThat(rules.wordLists().get(0).severity()).isEqualTo(Severity.FAIL);
        assertThat(rules.wordLists().get(1).severity()).isEqualTo(Severity.WARN);
    }

    @Test
    void aSyntaxSettingMustNameASyntax() {
        mojo.syntaxes = Map.of("toml", "NOPE");

        assertThatThrownBy(mojo::allSyntaxes).isInstanceOf(IllegalArgumentException.class);
    }
}
