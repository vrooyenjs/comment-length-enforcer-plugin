import { Component } from '@angular/core';

/** One. Two. Three. Four. Five. Six. Seven. */
@Component({
  selector: 'app-hero',
  template: `<!-- This is no longer shown. --><p>Hero</p>`,
})
export class HeroComponent {
  /** The hero's home page. */
  home = 'https://example.com/heroes // a link, not a comment';
}
