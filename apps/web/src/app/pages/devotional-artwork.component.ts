import { Component, input, signal } from '@angular/core';

@Component({
  selector: 'app-devotional-artwork',
  standalone: true,
  template: `
    @if (src(); as url) {
      @if (failedUrl() !== url) {
        <img #painting [src]="url" alt="" decoding="async"
          (load)="painting.style.setProperty('--art-aspect', (painting.naturalWidth / painting.naturalHeight).toString())"
          (error)="failedUrl.set(url)">
      }
    }
  `,
  styles: [`
    :host { display: block; }
    img {
      display: block; margin-inline: auto; width: auto; max-width: 100%;
      /* Both bounds apply to the painting, so the feather stays on its edges,
         even for a wide image in a narrow reader. */
      width: min(var(--art-width, 100%), calc(var(--preferred-art-height) * var(--art-aspect)));
      height: auto; max-height: var(--art-height, clamp(160px, 32vh, 280px));
      object-fit: contain;
      mask-image: linear-gradient(to right, transparent, black 4.5%, black 95.5%, transparent),
                  linear-gradient(to bottom, transparent, black 4.5%, black 95.5%, transparent);
      mask-composite: intersect;
    }
  `],
})
export class DevotionalArtworkComponent {
  readonly src = input<string | null | undefined>();
  protected readonly failedUrl = signal<string | null>(null);
}
