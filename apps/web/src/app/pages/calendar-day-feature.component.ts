import { Component, input, output } from '@angular/core';
import { DevotionalArtworkComponent } from './devotional-artwork.component';

@Component({
  selector: 'app-calendar-day-feature',
  standalone: true,
  imports: [DevotionalArtworkComponent],
  template: `
    <div class="swipe-area" (pointerdown)="start($event)" (pointerup)="finish($event)"
         (pointercancel)="cancel()" (lostpointercapture)="cancel()" (dragstart)="$event.preventDefault()">
      <app-devotional-artwork [src]="imageUrl()" />
      <strong>{{ title() }}</strong>
    </div>
    <button type="button" (click)="openDetails.emit()">{{ actionLabel() }} ↗</button>
  `,
  styles: [`
    :host { display: grid; justify-items: center; gap: .25rem; }
    .swipe-area { width: 100%; min-width: 0; display: grid; gap: .65rem; touch-action: pan-y pinch-zoom; }
    strong { font-size: clamp(1.4rem, 4vw, 2rem); overflow-wrap: anywhere; }
    button { min-height: 44px; padding: 0 1rem; background: none; border: 0; color: #97e3f0; font: inherit; cursor: pointer; }
    button:hover { text-decoration: underline; }
    button:focus-visible { outline: 2px solid currentColor; outline-offset: 2px; }
  `],
})
export class CalendarDayFeatureComponent {
  readonly title = input.required<string>();
  readonly imageUrl = input<string | null>();
  readonly actionLabel = input.required<string>();
  readonly shift = output<-1 | 1>();
  readonly openDetails = output<void>();
  private origin?: { id: number; x: number; y: number };

  protected start(event: PointerEvent): void {
    if (!event.isPrimary || event.button !== 0) { this.cancel(); return; }
    this.origin = { id: event.pointerId, x: event.clientX, y: event.clientY };
    (event.currentTarget as HTMLElement).setPointerCapture(event.pointerId);
  }

  protected finish(event: PointerEvent): void {
    const start = this.origin;
    this.cancel();
    if (!start || start.id !== event.pointerId) return;
    const dx = event.clientX - start.x;
    if (Math.abs(dx) >= 48 && Math.abs(dx) > Math.abs(event.clientY - start.y)) {
      this.shift.emit(dx < 0 ? 1 : -1);
    }
  }

  protected cancel(): void { this.origin = undefined; }
}
