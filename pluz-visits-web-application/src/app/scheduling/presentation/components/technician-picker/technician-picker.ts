import { Component, computed, ElementRef, HostListener, inject, input, output, signal } from '@angular/core';
import { TechnicianSuggestion } from '../../../domain/model/technician-suggestion.entity';

/**
 * Listbox to choose the technician of an appointment. Options come ranked by the API
 * (language, distance to the customer, load) and each one says why it fits.
 */
@Component({
  selector: 'app-technician-picker',
  templateUrl: './technician-picker.html',
  styleUrl: './technician-picker.css',
})
export class TechnicianPicker {
  private readonly host = inject(ElementRef<HTMLElement>);

  readonly options = input<TechnicianSuggestion[] | undefined>(undefined);
  readonly selectedId = input<number | undefined>(undefined);
  readonly customerLanguage = input('');
  readonly disabled = input(false);
  readonly picked = output<number>();

  protected readonly open = signal(false);
  protected readonly selected = computed(() => this.options()?.find((o) => o.technicianId === this.selectedId()));

  protected toggle(): void {
    if (!this.disabled() && this.options()?.length) this.open.set(!this.open());
  }

  protected choose(option: TechnicianSuggestion): void {
    this.picked.emit(option.technicianId);
    this.open.set(false);
  }

  @HostListener('document:click', ['$event'])
  protected onDocumentClick(event: MouseEvent): void {
    if (this.open() && !this.host.nativeElement.contains(event.target as Node)) this.open.set(false);
  }

  @HostListener('keydown.escape')
  protected onEscape(): void {
    this.open.set(false);
  }
}
