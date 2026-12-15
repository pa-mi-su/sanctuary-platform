import { TestBed } from '@angular/core/testing';
import { PrayerSummary } from '../core/api/sanctuary-api.service';
import { PrayersPageComponent } from './prayers-page.component';

it.each(['prayers', 'rosary'])('keeps the %s artwork in its own aspect ratio and the whole result tappable', mode => {
  const fixture = TestBed.createComponent(PrayersPageComponent);
  const prayer: PrayerSummary = { id: 'a', slug: 'a', title: 'Prayer', bodyPreview: '', category: '', imageUrl: '/art.jpg' };
  const withoutArt = { ...prayer, id: 'b', slug: 'b', imageUrl: null };
  for (const [name, value] of Object.entries({ mode, resultsLabel: '', apiErrorCopy: '', prayers: [prayer, withoutArt] })) {
    fixture.componentRef.setInput(name, value);
  }
  fixture.detectChanges();
  const [first, second] = fixture.nativeElement.querySelectorAll('.content-button') as NodeListOf<HTMLButtonElement>;
  const img = first.querySelector('img')!;
  Object.defineProperties(img, { naturalWidth: { value: 900 }, naturalHeight: { value: 600 } });
  img.dispatchEvent(new Event('load'));
  expect(img.style.getPropertyValue('--art-aspect')).toBe('1.5');
  expect(second.querySelector('.content-card__fallback')).not.toBeNull();
  const opened = vi.spyOn(fixture.componentInstance.openPrayer, 'emit');
  img.click();
  expect(opened).toHaveBeenCalledWith(prayer);
});
