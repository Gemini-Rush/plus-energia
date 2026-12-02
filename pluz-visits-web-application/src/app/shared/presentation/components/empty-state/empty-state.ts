import { Component, input } from '@angular/core';

@Component({
  selector: 'app-empty-state',
  styles: `
    :host { display: flex; flex-direction: column; align-items: center; gap: 6px; padding: 36px 16px; text-align: center; }
    strong { font-size: 15px; }
    p { color: var(--ink-3); max-width: 46ch; }
  `,
  template: `<strong>{{ title() }}</strong><p>{{ text() }}</p><ng-content />`,
})
export class EmptyState {
  readonly title = input.required<string>();
  readonly text = input('');
}
