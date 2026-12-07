import { TestBed } from '@angular/core/testing';
import { CalendarDayFeatureComponent } from './calendar-day-feature.component';

it('separates date swipes and cancelled or incomplete drags from opening details', () => {
  const f = TestBed.createComponent(CalendarDayFeatureComponent);
  f.componentRef.setInput('title', 'Featured entry');
  f.componentRef.setInput('actionLabel', 'Open details');
  f.detectChanges();
  const area: HTMLElement = f.nativeElement.querySelector('.swipe-area');
  area.setPointerCapture = vi.fn();
  const shift = vi.spyOn(f.componentInstance.shift, 'emit');
  const open = vi.spyOn(f.componentInstance.openDetails, 'emit');
  const send = (type: string, x: number, y = 0) =>
    area.dispatchEvent(new PointerEvent(type, { pointerId: 1, isPrimary: true, clientX: x, clientY: y }));
  area.click();
  send('pointerdown', 100); send('pointerup', 85);
  send('pointerdown', 100); send('pointerup', 40, 100);
  send('pointerdown', 100); send('pointercancel', 100); send('pointerup', 20);
  expect(shift).not.toHaveBeenCalled();
  send('pointerdown', 100); send('pointerup', 20);
  send('pointerdown', 20); send('pointerup', 100);
  expect(shift.mock.calls).toEqual([[1], [-1]]);
  expect(open).not.toHaveBeenCalled();
  f.nativeElement.querySelector('button').click();
  expect(open).toHaveBeenCalledOnce();
});
