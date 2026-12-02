/** WhatsApp message sent to a customer by the official Pluz account. */
export interface CustomerNotification {
  id: number;
  appointmentId: number;
  recipientName: string;
  kind: string;
  kindLabel: string;
  body: string;
  sentAt: string;
}
