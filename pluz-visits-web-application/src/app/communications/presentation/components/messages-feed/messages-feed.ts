import { Component, input } from '@angular/core';
import { CustomerNotification } from '../../../domain/model/customer-notification.entity';
import { instantTime } from '../../../../shared/presentation/utils/format';

/** WhatsApp messages the customers received today, newest first. */
@Component({
  selector: 'app-messages-feed',
  template: `
    @for (m of messages().slice(0, limit()); track m.id) {
      <article class="msg">
        <header><strong>{{ m.recipientName }}</strong><span class="kind">{{ m.kindLabel }}</span><time class="num">{{ time(m.sentAt) }}</time></header>
        <p>{{ m.body }}</p>
      </article>
    } @empty {
      <p class="muted">Aún no se enviaron mensajes este día.</p>
    }
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: 10px; }
    .msg { padding: 10px 12px; border-radius: 2px 12px 12px 12px; background: #eef7ef; }
    header { display: flex; align-items: baseline; gap: 8px; margin-bottom: 4px; font-size: 13px; }
    .kind { color: var(--ink-3); font-size: 12px; flex: 1; }
    time { color: var(--ink-3); font-size: 12px; }
    p { font-size: 13.5px; line-height: 1.45; }
  `,
})
export class MessagesFeed {
  readonly messages = input<CustomerNotification[]>([]);
  readonly limit = input(8);
  protected readonly time = instantTime;
}
