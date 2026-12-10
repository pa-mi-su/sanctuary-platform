import { TestBed } from '@angular/core/testing';

import { NovenaDetail, SaintDetail } from '../core/api/sanctuary-api.service';
import { ContentDetailModalComponent } from './content-detail-modal.component';

describe('ContentDetailModalComponent', () => {
  const saint = {
    id: 'saint_francis_of_assisi',
    slug: 'saint-francis-of-assisi',
    name: 'Saint Francis of Assisi',
    feastMonth: 10,
    feastDay: 4,
    feastLabel: 'October 4',
    imageUrl: null,
    patronages: [],
    summary: 'A saint.',
    biography: 'A biography.',
  } as unknown as SaintDetail;
  const novena = {
    id: 'novena_our_lady_of_lourdes',
    slug: 'our-lady-of-lourdes-novena',
    title: 'Our Lady of Lourdes Novena',
    description: 'A novena.',
    imageUrl: null,
    intentions: [],
    days: [],
  } as unknown as NovenaDetail;

  it('shows the complete prayer without displaying its editorial source as a footer', () => {
    const fixture = TestBed.createComponent(ContentDetailModalComponent);
    const body = 'Holy Mary, Mother of God, pray for us sinners now and at the hour of our death.\n\nAmen.';
    const sourceTitle = 'Traditional Catholic Devotion to the Seven Sorrows of Mary';
    fixture.componentRef.setInput('prayerDetail', {
      slug: 'seven-sorrows', title: 'The Seven Sorrows', category: 'prayer', body, sourceTitle, tags: []
    });
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('.detail-copy')?.textContent).toBe(body);
    expect(root.textContent).not.toContain(sourceTitle);
  });

  it('reads by section without audio and follows only a published recording in the selected language', () => {
    const fixture = TestBed.createComponent(ContentDetailModalComponent);
    const prayer = { slug: 'rosary_joyful_mysteries', title: 'Rosario', body: 'Uno. Dos.', category: 'rosary',
      tags: [], readingSections: [{title:'Inicio',start:0,end:4},{title:'Final',start:5,end:9}] };
    fixture.componentRef.setInput('currentLanguage','es');
    fixture.componentRef.setInput('prayerDetail',prayer);
    fixture.detectChanges();
    const el = fixture.nativeElement;
    expect(el.querySelector('details')).toBeNull();
    expect(Array.from(el.querySelectorAll('h3'), (node: unknown) => (node as HTMLElement).textContent)).toEqual(['Inicio','Final']);
    expect(Array.from(el.querySelectorAll('.detail-copy'), (node: unknown) => (node as HTMLElement).textContent)).toEqual(['Uno.','Dos.']);
    expect(el.querySelector('audio')).toBeNull();
    fixture.componentRef.setInput('prayerDetail',{...prayer,narration:{language:'es',audioUrl:'https://example.org/audio',
      cues:[{startMs:0,text:'Uno.',heading:'Inicio',bead:''},{startMs:1000,text:'Dos.',heading:'Final',bead:'2 / 2'}]}});
    fixture.detectChanges();
    const audio = el.querySelector('audio') as HTMLAudioElement;
    expect(audio.autoplay).toBe(false);
    el.querySelector('.rosary-player input').click();
    audio.currentTime = 1.25;
    audio.dispatchEvent(new Event('timeupdate'));
    fixture.detectChanges();
    expect(el.querySelector('.cue').textContent).toContain('Dos.');
    expect(el.querySelector('.cue').textContent).toContain('2 / 2');
    fixture.componentRef.setInput('currentLanguage','pl'); fixture.detectChanges();
    expect(el.querySelector('audio')).toBeNull();
  });

  it('highlights the correct occurrence of repeated text without hiding untimed references', () => {
    const f=TestBed.createComponent(ContentDetailModalComponent);
    const cue={text:'Amen.',heading:'Opening prayers',bead:''};
    f.componentRef.setInput('prayerDetail',{title:'Rosary',slug:'rosary_glorious_mysteries',category:'rosary',tags:[],
      body:'Amen. Amen. John 2',narration:{audioUrl:'https://example.org/test',language:'en',cues:[{...cue,startMs:100},{...cue,startMs:900}],
      lines:[{start:0,end:5,cue:0},{start:6,end:11,cue:1},{start:12,end:18,cue:null}]}});
    f.detectChanges();
    const el=f.nativeElement,audio=el.querySelector('audio');
    expect(el.querySelector('.spoken-line')).toBeNull();
    audio.currentTime=1;audio.dispatchEvent(new Event('timeupdate'));f.detectChanges();
    expect(el.querySelector('.spoken-line').getAttribute('data-rosary-cue')).toBe('1');
    expect(el.textContent).toContain('John 2');
    audio.dispatchEvent(new Event('ended'));f.detectChanges();
    expect(el.querySelector('.spoken-line')).toBeNull();
  });
  it('places artwork before the reader title and drops a failed image without hiding the text', () => {
    const fixture = TestBed.createComponent(ContentDetailModalComponent);
    fixture.componentRef.setInput('saintDetail', { ...saint, imageUrl: '/portrait.jpg' });
    fixture.detectChanges();
    const page = fixture.nativeElement.querySelector('.reading-page') as HTMLElement;
    const image = page.querySelector('img')!;
    const heading = page.querySelector('h2')!;
    expect(image.compareDocumentPosition(heading) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    image.dispatchEvent(new Event('error'));
    fixture.detectChanges();
    expect(page.querySelector('img')).toBeNull();
    expect(heading.textContent).toContain(saint.name);
    fixture.componentRef.setInput('saintDetail', { ...saint, imageUrl: '/replacement.jpg' });
    fixture.detectChanges();
    expect(page.querySelector('img')?.getAttribute('src')).toBe('/replacement.jpg');
  });

  it('keeps an ordinary prayer readable and actionable without artwork or a second title', () => {
    const f = TestBed.createComponent(ContentDetailModalComponent);
    f.componentRef.setInput('prayerDetail', { slug: 'morning-prayer', title: 'Morning Prayer', body: 'Let us pray.', category: '', tags: [], imageUrl: null });
    f.detectChanges();
    const page = f.nativeElement.querySelector('.reading-page') as HTMLElement;
    expect(page.querySelector('img')).toBeNull();
    expect([...page.querySelectorAll('h2, h3')].filter(h => h.textContent?.trim() === 'Morning Prayer')).toHaveLength(1);
    expect(page.textContent).toContain('Let us pray.');
    expect(page.querySelector('button.favorite-button')).not.toBeNull();
  });

  it('shows the favorite action and requests an account when signed out', () => {
    const fixture = TestBed.createComponent(ContentDetailModalComponent);
    fixture.componentRef.setInput('saintDetail', saint);
    fixture.componentRef.setInput('isAuthenticated', false);
    const accountRequired = vi.spyOn(fixture.componentInstance.accountRequired, 'emit');
    fixture.detectChanges();

    const button = fixture.nativeElement.querySelector('.favorite-button') as HTMLButtonElement;
    expect(button).toBeTruthy();
    button.click();

    expect(accountRequired).toHaveBeenCalledWith('favorite-saint');
  });

  it('emits the favorite mutation when signed in', () => {
    const fixture = TestBed.createComponent(ContentDetailModalComponent);
    fixture.componentRef.setInput('saintDetail', saint);
    fixture.componentRef.setInput('isAuthenticated', true);
    const toggleFavorite = vi.spyOn(fixture.componentInstance.toggleSaintFavorite, 'emit');
    fixture.detectChanges();

    (fixture.nativeElement.querySelector('.favorite-button') as HTMLButtonElement).click();

    expect(toggleFavorite).toHaveBeenCalledOnce();
  });

  it('shows Start Novena and requests an account when signed out', () => {
    const fixture = TestBed.createComponent(ContentDetailModalComponent);
    fixture.componentRef.setInput('novenaDetail', novena);
    fixture.componentRef.setInput('isAuthenticated', false);
    const accountRequired = vi.spyOn(fixture.componentInstance.accountRequired, 'emit');
    fixture.detectChanges();

    const button = fixture.nativeElement.querySelector('.primary-action') as HTMLButtonElement;
    expect(button.textContent).toContain('Start Novena');
    button.click();

    expect(accountRequired).toHaveBeenCalledWith('start-novena');
  });
  it('keeps completed novenas stoppable and exposes full progress', () => {
    const fixture = TestBed.createComponent(ContentDetailModalComponent);
    fixture.componentRef.setInput('novenaDetail', { ...novena, days: [{ dayNumber: 1 }] });
    fixture.componentRef.setInput('isAuthenticated', true);
    fixture.componentRef.setInput('novenaProgress', { currentDay: 1, completedDays: [1], status: 'completed' });
    const stop = vi.spyOn(fixture.componentInstance.stopNovena, 'emit');
    fixture.detectChanges();
    const button = fixture.nativeElement.querySelector('.danger-action') as HTMLButtonElement;
    expect(button.textContent).toContain('Stop Novena');
    button.click();
    expect(stop).toHaveBeenCalledOnce();
    expect(fixture.nativeElement.querySelector('[role="progressbar"]').getAttribute('aria-valuenow')).toBe('100');
  });

  it('shows zero progress before a cycle and disables mutations while saving', () => {
    const fixture = TestBed.createComponent(ContentDetailModalComponent);
    fixture.componentRef.setInput('novenaDetail', { ...novena, days: [{ dayNumber: 1 }] });
    fixture.componentRef.setInput('isAuthenticated', true);
    fixture.componentRef.setInput('novenaSavePending', true);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="progressbar"]').getAttribute('aria-valuenow')).toBe('0');
    expect(fixture.nativeElement.querySelector('.primary-action').disabled).toBe(true);
  });

});
