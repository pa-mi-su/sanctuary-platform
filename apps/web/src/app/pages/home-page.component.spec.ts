import { TestBed } from '@angular/core/testing';
import { HomePageComponent } from './home-page.component';
import { vi } from 'vitest';
describe('Illustrated Home carousel', () => {
  afterEach(() => vi.useRealTimers());
  it('loops and pauses without losing the Learn entry points', () => {
    vi.useFakeTimers();
    const f = TestBed.createComponent(HomePageComponent);
    f.detectChanges();
    const c = f.componentInstance;
    expect(f.nativeElement.querySelector('.learning-feature img').getAttribute('src')).toBe(
      'learning/hero.jpg',
    );
    c.select(c.slides.length - 1);
    c.move(1);
    expect(c.page()).toBe(0);
    c.move(-1);
    expect(c.page()).toBe(c.slides.length - 1);
    c.select(0);
    vi.advanceTimersByTime(7000);
    expect(c.page()).toBe(1);
    c.paused.set(true);
    vi.advanceTimersByTime(14000);
    expect(c.page()).toBe(1);
    f.destroy();
    expect(vi.getTimerCount()).toBe(0);
  });
  it('opens learning from either placement and ignores vertical swipes', () => {
    const f = TestBed.createComponent(HomePageComponent);
    f.detectChanges();
    let opens = 0;
    f.componentInstance.openLearn.subscribe(() => opens++);
    f.componentInstance.open('learn');
    f.componentInstance.open('learn');
    expect(opens).toBe(2);
    const c = f.componentInstance;
    const target = f.nativeElement.querySelector('.featured-stage');
    c.beginSwipe({ clientX: 200, clientY: 200, target } as PointerEvent);
    c.endSwipe({ clientX: 180, clientY: 400 } as PointerEvent);
    expect(c.page()).toBe(0);
    c.beginSwipe({ clientX: 200, clientY: 200, target } as PointerEvent);
    c.endSwipe({ clientX: 80, clientY: 210 } as PointerEvent);
    expect(c.page()).toBe(1);
    f.destroy();
  });
});
