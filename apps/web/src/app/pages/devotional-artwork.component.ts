import { Component, input, signal } from '@angular/core';

@Component({
  selector: 'app-devotional-artwork',
  standalone: true,
  template: `
    @if (src(); as url) {
      @if (failedUrl() !== url) {
        <img [src]="url" alt="" decoding="async" (error)="failedUrl.set(url)">
      }
    }
  `,
  styles: [`
    :host { display: block; }
    img {
      display: block; margin-inline: auto; width: auto; max-width: 100%;
      height: var(--preferred-art-height, auto); max-height: var(--art-height, clamp(160px, 32vh, 280px));
      object-fit: contain;
      mask-image: linear-gradient(to right, transparent, black 7.5%, black 92.5%, transparent),
                  linear-gradient(to bottom, transparent, black 7.5%, black 92.5%, transparent);
      mask-composite: intersect;
    }
  `],
})
export class DevotionalArtworkComponent {
  readonly src = input<string | null | undefined>();
  protected readonly failedUrl = signal<string | null>(null);
}
