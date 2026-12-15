import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { HomePageComponent, chooseSaint, localDay, sleepMediaUrlAllowed } from './home-page.component';
import { SanctuaryApiService, SaintSummary } from '../core/api/sanctuary-api.service';
const saint = (slug: string): SaintSummary => ({ id: slug, slug, name: slug, feastMonth: 1, feastDay: 1, feastLabel: '', summary: '', imageUrl: 'https://example.org/saint.jpg' });
describe('Web Home carousel', () => {
  beforeEach(() => {
    localStorage.removeItem('sanctuary.web.featured-saint');
    TestBed.configureTestingModule({ imports: [HomePageComponent], providers: [{ provide: SanctuaryApiService, useValue: { getLiturgicalDay: (date: string) => of({date, rosaryPrayerSlug: 'rosary_joyful_mysteries'}), listSaints: () => of([]), getSleepStories: () => of([]) } }] });
  });
  afterEach(() => { localStorage.removeItem('sanctuary.web.featured-saint'); });
  it('names the Daily Practices shelf in the selected language', () => {
    const fixture = TestBed.createComponent(HomePageComponent);
    for (const [language, heading] of [['en', 'Daily Practices'], ['es', 'Prácticas diarias'], ['pl', 'Codzienne praktyki']]) {
      fixture.componentRef.setInput('currentLanguage', language);
      fixture.detectChanges();
      expect(fixture.componentInstance.shelves().map(shelf => shelf.title)).toContain(heading);
    }
    fixture.destroy();
  });
  it('requires HTTPS for remote sleep media', () => {
    expect(sleepMediaUrlAllowed('https://example.org/sleep-media/token')).toBe(true);
    expect(sleepMediaUrlAllowed('http://example.org/audio.mp3')).toBe(false);
    expect(sleepMediaUrlAllowed('javascript:alert(1)')).toBe(false);
  });
  it('links the daily mysteries directly but keeps the shelf for browsing, in each language', () => {
    const fixture = TestBed.createComponent(HomePageComponent);
    const c = fixture.componentInstance;
    let direct = ''; let browsed = 0;
    c.openRosaryPrayer.subscribe(slug => direct = slug); c.openRosaries.subscribe(() => browsed++);
    for (const [language, label] of [['en', 'Joyful Mysteries'], ['es', 'Misterios gozosos'], ['pl', 'Tajemnice radosne']]) {
      fixture.componentRef.setInput('currentLanguage', language); fixture.detectChanges();
      const slide = c.slides().find(card => card.action === 'rosary')!;
      expect(slide.label).toBe(label);
      c.openSlide(slide); expect(direct).toBe('rosary_joyful_mysteries');
    }
    c.openAction(c.shelves()[1].cards[0].action!); expect(browsed).toBe(1);
    fixture.destroy();
  });
  it('offers browsing rather than linking yesterday’s mysteries when the calendar date is wrong', () => {
    TestBed.overrideProvider(SanctuaryApiService, {useValue: {
      listSaints: () => of([]), getSleepStories: () => of([]),
      getLiturgicalDay: () => of({date: '2001-05-01', rosaryPrayerSlug: 'rosary_sorrowful_mysteries'})
    }});
    const fixture = TestBed.createComponent(HomePageComponent); fixture.detectChanges();
    const c = fixture.componentInstance;
    let browsed = false; c.openRosaries.subscribe(() => browsed = true);
    const slide = c.slides().find(card => card.action === 'rosary')!;
    expect(slide.title).toBe('Rosary'); expect(c.slideButton(slide)).toBe('Browse');
    c.openSlide(slide); expect(browsed).toBe(true); fixture.destroy();
  });
  it('rejects missing photos and avoids the prior saint when possible', () => {
    expect(chooseSaint([{ ...saint('bad'), imageUrl: null }])).toBeNull();
    expect(chooseSaint([saint('one'), saint('two')], 'one')?.slug).toBe('two');
  });
  it('persists a daily selection and changes after local midnight', () => {
    const fixture = TestBed.createComponent(HomePageComponent); fixture.detectChanges();
    const c = fixture.componentInstance;
    c.refreshSaint(new Date(2026, 10, 30, 23, 59));
    const first = c.saint()!.slug;
    c.refreshSaint(new Date(2026, 10, 30, 23, 59, 59)); expect(c.saint()!.slug).toBe(first);
    c.refreshSaint(new Date(2026, 11, 1, 0, 0)); expect(c.saint()!.slug).not.toBe(first);
    expect(localDay(new Date(2026, 11, 1, 0, 0))).toBe('2026-12-1');
    fixture.destroy();
  });
  it('retains the same saint after recreating Home, including a cached live catalog record', () => {
    const saved = saint('live-only');
    localStorage.setItem('sanctuary.web.featured-saint', JSON.stringify({ day: localDay(new Date()), saint: saved }));
    const fixture = TestBed.createComponent(HomePageComponent); fixture.detectChanges();
    expect(fixture.componentInstance.saint()?.slug).toBe('live-only');
    fixture.destroy();
    const second = TestBed.createComponent(HomePageComponent); second.detectChanges();
    expect(second.componentInstance.saint()?.slug).toBe('live-only'); second.destroy();
  });
  it('wraps seven slides and preserves shelf destinations with non-playable placeholders', () => {
    const fixture = TestBed.createComponent(HomePageComponent); fixture.detectChanges();
    const c = fixture.componentInstance; expect(c.slides().length).toBe(7);
    c.move(-1); expect(c.page()).toBe(6); c.move(1); expect(c.page()).toBe(0);
    let opened = false; c.openDaily.subscribe(() => opened = true);
    const root = fixture.nativeElement as HTMLElement;
    (root.querySelector('.shelf-card') as HTMLButtonElement).click(); expect(opened).toBe(true);
    expect(root.querySelectorAll('.placeholder').length).toBe(0);
    expect(root.querySelectorAll('button.placeholder').length).toBe(0);
    c.select(1); fixture.detectChanges();
    let openedSaint = ''; c.openSaint.subscribe(s => openedSaint = s.slug);
    (root.querySelector('.hero-link') as HTMLButtonElement).click(); expect(openedSaint).toBe(c.saint()!.slug);
    expect(root.querySelector('.label.gold')?.textContent).toContain('From the Saints Calendar');
    expect(root.querySelector('.saint-artwork img')).not.toBeNull();
    expect(root.querySelector('.saint-artwork button')).toBeNull();
    expect(root.querySelector('.saint-slide .hero-caption button')?.textContent).toContain('Open details');
    fixture.destroy();
  });
  it('does not open a destination from the click synthesized after a swipe', () => {
    const fixture = TestBed.createComponent(HomePageComponent); fixture.detectChanges();
    const c = fixture.componentInstance; let opened = false; c.openDaily.subscribe(() => opened = true);
    c.startSwipe({ clientX: 200, clientY: 40 } as PointerEvent);
    c.endSwipe({ clientX: 90, clientY: 45 } as PointerEvent);
    expect(c.page()).toBe(1); c.openSlide(c.actions()[0]); expect(opened).toBe(false);
    fixture.destroy();
  });
  it('does not page on vertical scrolling or a cancelled touch', () => {
    const fixture=TestBed.createComponent(HomePageComponent);fixture.detectChanges();const c=fixture.componentInstance;
    c.startSwipe({clientX:200,clientY:40} as PointerEvent);c.endSwipe({clientX:180,clientY:240} as PointerEvent);expect(c.page()).toBe(0);
    c.startSwipe({clientX:200,clientY:40} as PointerEvent);c.cancelSwipe();c.endSwipe({clientX:50,clientY:40} as PointerEvent);expect(c.page()).toBe(0);fixture.destroy();
  });
  it('combines legacy catalogs in one shelf and preserves passage references', () => {
    const scripture = { id: 'bible', slug: 'bible', title: 'The Good Shepherd', kind: 'scripture', scriptureReference: 'Psalm 23', bibleTranslation: 'Approved test translation', imageUrl: 'https://example.org/cover.jpg', audioUrl: 'https://example.org/audio.mp3' };
    TestBed.overrideProvider(SanctuaryApiService, { useValue: { getLiturgicalDay: () => of(null), listSaints: () => of([]), getSleepStories: () => of([scripture]) } });
    const fixture = TestBed.createComponent(HomePageComponent); fixture.componentRef.setInput('isAuthenticated', true); fixture.detectChanges();
    expect(fixture.componentInstance.stories()).toEqual([]);
    expect(fixture.componentInstance.scripture().length).toBe(1);
    expect(fixture.componentInstance.sleepCatalogs().length).toBe(1);
    expect(fixture.componentInstance.sleepCatalogs()[0].title).toBe('Bible Stories for Sleep');
    const headings = [...(fixture.nativeElement as HTMLElement).querySelectorAll('h2')].map(el => el.textContent);
    expect(headings).not.toContain('Sleep Stories');
    expect(headings).not.toContain('Sleep Scripture');
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Psalm 23');
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('Approved test translation');
    fixture.destroy();
  });
  it('shows guest previews, opens summary with all unlock actions, and dismisses to Home without fetching protected detail', () => {
    const item = {id:'one',slug:'one',title:'Garden preview',description:'A peaceful walk',imageUrl:'https://example.org/cover.jpg',audioUrl:'',availability:'coming_soon'};
    const list = vi.fn((_lang: string, kind: string, preview: boolean) => of(kind === 'scripture' ? [] : [item]));
    const detail = vi.fn(() => of({...item,transcript:'PRIVATE'}));
    TestBed.overrideProvider(SanctuaryApiService,{useValue:{getLiturgicalDay: () => of(null), listSaints:()=>of([]),getSleepStories:list,sleepStoryDetail:detail}});
    const fixture=TestBed.createComponent(HomePageComponent); fixture.detectChanges();
    expect(list).toHaveBeenCalledWith('en','story',true);
    const c=fixture.componentInstance; c.openSleep(item); fixture.detectChanges();
    const el=fixture.nativeElement as HTMLElement;
    expect(el.querySelector('.sleep-detail')?.textContent).toContain('A peaceful walk');
    expect(el.querySelector('.sleep-unlock')).toBeNull();
    el.querySelector<HTMLButtonElement>('.play-session')!.click();fixture.detectChanges();
    expect(el.querySelector('.sleep-unlock')?.textContent).toContain('Register');
    expect(detail).not.toHaveBeenCalled(); expect(el.querySelector('audio')).toBeNull(); expect(el.textContent).not.toContain('PRIVATE');
    el.querySelectorAll<HTMLButtonElement>('.sleep-unlock button')[2].click();fixture.detectChanges();expect(c.player()?.id).toBe('one'); expect(el.querySelector('.sleep-unlock')).toBeNull(); expect(detail).not.toHaveBeenCalled();
    let mode='';c.requireAccount.subscribe(value=>mode=value);
    c.openSleep(item);fixture.detectChanges();el.querySelector<HTMLButtonElement>('.play-session')!.click();fixture.detectChanges();el.querySelectorAll<HTMLButtonElement>('.sleep-unlock button')[0].click();expect(mode).toBe('login');expect(c.player()).toBeNull();
    c.openSleep(item);fixture.detectChanges();el.querySelector<HTMLButtonElement>('.play-session')!.click();fixture.detectChanges();el.querySelectorAll<HTMLButtonElement>('.sleep-unlock button')[1].click();expect(mode).toBe('register');
    fixture.componentRef.setInput('isAuthenticated',true);fixture.detectChanges();expect(list).toHaveBeenCalledWith('en','story',false);
    c.openSleep(item);fixture.detectChanges();expect(detail).toHaveBeenCalled();
    fixture.componentRef.setInput('isAuthenticated',false);fixture.detectChanges();expect(c.player()).toBeNull();fixture.destroy();
  });
  it('puts Back on the story header and edge-back dismisses only the top screen',()=>{
    const f=TestBed.createComponent(HomePageComponent);f.detectChanges();const c=f.componentInstance;
    c.openSleep({id:'one',slug:'one',title:'Edge story',imageUrl:'https://example.org/cover.jpg',audioUrl:''});f.detectChanges();
    const root=f.nativeElement as HTMLElement;expect(root.querySelector('.detail-back')?.getAttribute('aria-label')).toBe('Back');
    expect(root.querySelector('.sleep-detail header')?.textContent?.trim()).toBe('←');
    expect(root.querySelector('.sleep-detail header svg')).toBeNull();
    root.querySelector<HTMLButtonElement>('.play-session')!.click();f.detectChanges();
    const edge=(el:Element)=>{for(const [type,x] of [['pointerdown',1],['pointerup',60]] as const){const e=new Event(type,{bubbles:true});Object.assign(e,{clientX:x,clientY:80,pointerId:1,pointerType:'touch'});el.dispatchEvent(e);}};
    edge(root.querySelector('.unlock-overlay')!);f.detectChanges();expect(c.showSleepUnlock()).toBe(false);expect(c.player()?.id).toBe('one');
    edge(root.querySelector('.sleep-detail')!);f.detectChanges();expect(c.player()).toBeNull();f.destroy();
  });
  it('opens a member-only coming-soon screen with a transcript and no audio element', () => {
    const item = { id:'preview',slug:'preview',title:'Prepared story',imageUrl:'https://example.org/cover.jpg',audioUrl:'',availability:'coming_soon',description:'A peaceful story',transcript:'Complete script' };
    TestBed.overrideProvider(SanctuaryApiService, { useValue: { getLiturgicalDay: () => of(null), listSaints: () => of([]), getSleepStories: (_lang: string,kind: string) => of(kind === 'scripture' ? [] : [item]), sleepStoryDetail: () => of(item) } });
    const fixture=TestBed.createComponent(HomePageComponent); fixture.componentRef.setInput('isAuthenticated',true); fixture.detectChanges();
    fixture.componentInstance.openSleep(item); fixture.detectChanges();
    const root=fixture.nativeElement as HTMLElement;
    expect(root.querySelector('#sleep-text-heading')?.textContent?.trim()).toBe('Story text');
    expect(root.querySelector('.sleep-transcript')?.textContent).toBe('Complete script');
    expect(root.querySelector('.sleep-transcript')?.closest('details')).toBeNull();
    fixture.componentRef.setInput('currentLanguage','es'); fixture.detectChanges();
    fixture.componentInstance.player.set({...item, transcriptLanguage:'en'}); fixture.detectChanges();
    expect(root.querySelector('#sleep-text-heading')?.textContent).toContain('Texto de la historia · Inglés');
    expect(root.querySelector('.sleep-transcript')?.getAttribute('lang')).toBe('en');
    fixture.componentInstance.player.set({...item, kind:'scripture', transcriptLanguage:'es'}); fixture.detectChanges();
    expect(root.querySelector('#sleep-text-heading')?.textContent?.trim()).toBe('Texto bíblico');
    fixture.componentInstance.player.set({...item, transcript:'  '}); fixture.detectChanges();
    expect(root.querySelector('#sleep-text-heading')).toBeNull();
    expect(root.querySelector('.sleep-detail audio')).toBeNull(); fixture.destroy();
  });
  it('only offers published catalog records with HTTPS media for audio playback', () => {
    TestBed.overrideProvider(SanctuaryApiService, { useValue: { getLiturgicalDay: () => of(null), listSaints: () => of([]), sleepStoryDetail: () => of({ id: 'ready', slug: 'ready', title: 'Ready story', imageUrl: 'https://example.org/cover.jpg', audioUrl: 'https://example.org/audio.mp3', transcript: 'The full recording transcript.' }), getSleepStories: () => of([
      { id: 'ready', slug: 'ready', title: 'Ready story', imageUrl: 'https://example.org/cover.jpg', audioUrl: 'https://example.org/audio.mp3' },
      { id: 'invalid', title: 'Invalid', imageUrl: '', audioUrl: '' }
    ]) } });
    const fixture = TestBed.createComponent(HomePageComponent); fixture.componentRef.setInput('isAuthenticated', true); fixture.detectChanges();
    expect(fixture.componentInstance.stories().map(s => s.id)).toEqual(['ready']);
    const buttons = [...(fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('.shelf-card')];
    buttons.find(b => b.textContent?.includes('Ready story'))!.click(); fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).querySelector('audio')?.getAttribute('src')).toBe('https://example.org/audio.mp3');
    fixture.destroy();
  });
});
