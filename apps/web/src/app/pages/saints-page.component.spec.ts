import { TestBed } from '@angular/core/testing';
import { SaintsPageComponent } from './saints-page.component';
import { SaintSummary } from '../core/api/sanctuary-api.service';

it('renders only transfer notes in the dated previews and keeps feast labels in search', () => {
  const fixture = TestBed.createComponent(SaintsPageComponent);
  const andrew: SaintSummary = { id: 'a', slug: 'andrew', name: 'Saint Andrew', summary: '', imageUrl: null,
    feastMonth: 11, feastDay: 30, feastLabel: 'The Thirtieth Day of November' };
  const note = 'Observed this year: January 3, 2027';
  const epiphany = { ...andrew, id: 'e', slug: 'epiphany', name: 'Epiphany', feastLabel: note, observanceNote: note };
  const inputs = { selectedDate: '2027-01-06', todayDate: '2026-11-30', selectedDateLabel: 'January 6, 2027',
    selectedDateDayNumber: 6, saintsCountLabel: '', saintsView: 'day', weekdayLabels: [], calendarDays: [],
    apiErrorCopy: '', todaySaints: [andrew], selectedSaints: [epiphany], todayPreviewLabel: '',
    selectedPreviewLabel: '', previewTodayTitle: 'Today', previewSelectedTitle: 'Selected',
    noSaintsCopy: '', selectedSameAsTodayCopy: '' };
  for (const [name, value] of Object.entries(inputs)) fixture.componentRef.setInput(name, value);
  fixture.detectChanges();
  fixture.componentRef.setInput('selectedSaintHeadline', epiphany);
  fixture.detectChanges();
  const feature = fixture.nativeElement.querySelector('.devotional-feature') as HTMLElement;
  const open = vi.spyOn(fixture.componentInstance.openSaint, 'emit');
  feature.querySelector('app-devotional-artwork')!.dispatchEvent(new MouseEvent('click', { bubbles: true }));
  expect(open).not.toHaveBeenCalled();
  feature.querySelector('button')!.click();
  expect(open).toHaveBeenCalledWith(epiphany);
  expect(feature.textContent).toContain(epiphany.name);
  const previews = fixture.nativeElement.querySelectorAll('.preview-item__body');
  expect(previews[0].textContent).toContain(andrew.name);
  expect(previews[0].textContent).not.toContain(andrew.feastLabel);
  expect(previews[1].textContent).toContain(note);
  fixture.componentRef.setInput('mode', 'list');
  fixture.componentRef.setInput('saintResults', [andrew]);
  fixture.detectChanges();
  expect(fixture.nativeElement.querySelector('.content-tag').textContent).toContain(andrew.feastLabel);
});
