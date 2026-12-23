package io.github.vrooyenjs.commentlength.read;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** Covers how the comments of TypeScript and JavaScript files, as in Angular, are read. */
class TypeScriptCommentsTest {

    /** The file the blocks are read from. */
    private static final Path FILE = Path.of("a.component.ts");

    @Test
    void anAngularComponentHasTypeAndMemberDocsPastItsDecorators() {
        String text =
                """
                import { Component, Input } from '@angular/core';

                /** Shows one hero. */
                @Component({
                  selector: 'app-hero',
                  template: '<p>(</p>',
                })
                export class HeroComponent {
                  /** The hero to show. */
                  @Input() hero?: Hero;

                  /**
                   * Saves the hero.
                   *
                   * @param force true to save it now
                   */
                  save(force: boolean): void {
                    // Save it,
                    // and then tell the user.
                    this.store.save(this.hero); // At once.
                  }
                }
                """;

        assertThat(Syntax.TYPESCRIPT.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(3, CommentKind.TYPE_DOC, "Shows one hero."),
                        tuple(9, CommentKind.MEMBER_DOC, "The hero to show."),
                        tuple(
                                12,
                                CommentKind.MEMBER_DOC,
                                "Saves the hero.\n\n@param force true to save it now"),
                        tuple(18, CommentKind.OTHER, "Save it,\nand then tell the user."),
                        tuple(20, CommentKind.OTHER, "At once."));
    }

    @Test
    void eachTypeDeclarationTakesATypeDoc() {
        String text =
                """
                /** One. */
                export interface Hero { name: string; }
                /** Two. */
                export const enum Color { Red }
                /** Three. */
                export type Id = string;
                /** Four. */
                declare namespace Heroes {}
                /** Five. */
                export abstract class Base {}
                /** Six. */
                export function six(): void {}
                /** Seven. */
                export const seven = 7;
                """;

        assertThat(Syntax.TYPESCRIPT.read(FILE, text))
                .extracting(CommentBlock::kind)
                .containsExactly(
                        CommentKind.TYPE_DOC,
                        CommentKind.TYPE_DOC,
                        CommentKind.TYPE_DOC,
                        CommentKind.TYPE_DOC,
                        CommentKind.TYPE_DOC,
                        CommentKind.MEMBER_DOC,
                        CommentKind.MEMBER_DOC);
    }

    @Test
    void aMemberNamedLikeAKeywordTakesAMemberDoc() {
        String text =
                """
                interface Shape {
                  /** One. */
                  type: string;
                  /** Two. */
                  class?: string;
                }
                """;

        assertThat(Syntax.TYPESCRIPT.read(FILE, text))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.MEMBER_DOC, CommentKind.MEMBER_DOC);
    }

    @Test
    void aFileDocIsATypeDoc() {
        assertThat(Syntax.TYPESCRIPT.read(FILE, "/** The app. */\nimport { a } from 'a';\n"))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.TYPE_DOC);
        assertThat(
                        Syntax.TYPESCRIPT.read(
                                FILE, "/**\n * The app.\n * @packageDocumentation\n */\nlet a;\n"))
                .extracting(CommentBlock::kind)
                .containsExactly(CommentKind.TYPE_DOC);
    }

    @Test
    void stringsTemplatesAndRegularExpressionsHoldNoComments() {
        String text =
                """
                const url = 'http://example.com/*';
                const other = "// not one";
                const shown = `a // b ${ c /* One. */ } d /* e */`;
                const pattern = /\\/\\/[/*]/g;
                const half = total / 2; // Two.
                const nested = `${ `${ x }` }`; /* Three. */
                """;

        assertThat(Syntax.TYPESCRIPT.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::text)
                .containsExactly(tuple(3, "One."), tuple(5, "Two."), tuple(6, "Three."));
    }

    @Test
    void aSlashAfterAKeywordStartsARegularExpression() {
        String text = "function f() {\n  return /a\\/\\/b/.test(s); // One.\n}\n";

        assertThat(Syntax.TYPESCRIPT.read(FILE, text))
                .extracting(CommentBlock::text)
                .containsExactly("One.");
    }

    @Test
    void anInlineTemplateAndInlineStylesHaveTheirComments() {
        String text =
                """
                @Component({
                  selector: 'app-a',
                  template: `
                    <!-- The list. -->
                    <ul></ul>
                  `,
                  styles: [`a {}`, `
                    /* The colors. */
                    ul { color: red; }
                  `],
                })
                export class A {
                  label = `<!-- not one -->`;
                }
                """;

        assertThat(Syntax.TYPESCRIPT.read(FILE, text))
                .extracting(CommentBlock::line, CommentBlock::kind, CommentBlock::text)
                .containsExactly(
                        tuple(4, CommentKind.OTHER, "The list."),
                        tuple(8, CommentKind.OTHER, "The colors."));
    }

    @Test
    void referenceDirectivesAndEmptyBlocksAreSkippedOrPlain() {
        String text = "/// <reference path=\"a.d.ts\" />\n/**/\n/*** One. */\nlet a;\n";

        assertThat(Syntax.TYPESCRIPT.read(FILE, text))
                .extracting(CommentBlock::kind, CommentBlock::text)
                .containsExactly(tuple(CommentKind.OTHER, ""), tuple(CommentKind.OTHER, "* One."));
    }

    @Test
    void anUnclosedCommentOrStringRunsToTheEnd() {
        assertThat(Syntax.TYPESCRIPT.read(FILE, "let a = 'b\n/* One."))
                .extracting(CommentBlock::text)
                .containsExactly("One.");
        assertThat(Syntax.TYPESCRIPT.read(FILE, "let a = `b // c")).isEmpty();
    }
}
