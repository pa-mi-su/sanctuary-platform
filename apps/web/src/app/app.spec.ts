import { Subject, of } from 'rxjs';
import { signal } from '@angular/core';
import { SanctuaryApiService, NovenaDetail, UserNovenaCommitment } from './core/api/sanctuary-api.service';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { App } from './app';
import { SANCTUARY_API_BASE_URL } from './core/api/sanctuary-api.config';
import { SANCTUARY_AUTH_CONFIG } from './core/auth/sanctuary-auth.config';
import { AppShellFacade } from './core/state/app-shell.facade';
import { AuthPageComponent } from './pages/auth-page.component';

describe('App', () => {
  beforeEach(async () => {
    window.history.replaceState({}, '', '/');
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        {
          provide: SANCTUARY_API_BASE_URL,
          useValue: 'http://localhost:8080',
        },
        {
          provide: SANCTUARY_AUTH_CONFIG,
          useValue: {
            enabled: false,
            cognitoDomain: '',
            clientId: '',
            redirectUri: 'http://localhost:4200',
            logoutUri: 'http://localhost:4200',
            scopes: ['openid', 'email', 'profile'],
          },
        },
      ],
    }).compileComponents();
  });

  afterEach(() => {
    window.history.replaceState({}, '', '/');
  });

  it('keeps Saints and Novenas calendars reachable without seasonal decoration or a Liturgical tab', () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    facade.setNovenasView('month');
    facade.setSaintsView('month');
    const tabs = Array.from(root.querySelectorAll('app-header .tab'));
    expect(tabs).toHaveLength(4);
    expect(tabs.some(tab => tab.textContent?.includes('Liturgical'))).toBe(false);

    for (const name of ['Novenas', 'Saints']) {
      (tabs.find(tab => tab.textContent?.includes(name)) as HTMLButtonElement).click();
      fixture.detectChanges();
      expect(facade.currentTab()).toBe(name.toLowerCase());
      const page = root.querySelector(`app-${name.toLowerCase()}-page`)!;
      expect(page).toBeTruthy();
      expect(page.querySelector('.season-legend')).toBeNull();
      expect(page.querySelector('[data-season]')).toBeNull();
      expect(page.querySelectorAll('.calendar-day').length).toBeGreaterThan(0);
    }
  });

  it('advances today after midnight without moving a calendar the user is browsing', () => {
    vi.useFakeTimers();
    try {
      vi.setSystemTime(new Date(2026, 11, 23, 23, 59, 59));
      const facade = TestBed.inject(AppShellFacade);
      expect(facade.todayDate()).toBe('2026-12-23');
      vi.advanceTimersByTime(1000);
      expect(facade.todayDate()).toBe('2026-12-24');
      expect(facade.selectedDate()).toBe('2026-12-24');
      facade.selectedDate.set('2027-04-05');
      vi.setSystemTime(new Date(2026, 11, 26, 10));
      document.dispatchEvent(new Event('visibilitychange'));
      expect(facade.todayDate()).toBe('2026-12-26');
      expect(facade.selectedDate()).toBe('2027-04-05');
    } finally {
      TestBed.resetTestingModule();
      vi.useRealTimers();
    }
  });

  it('keeps announcement controls and a direct inbox link hidden when signed out', () => {
    window.history.replaceState({}, '', '/announcements/11111111-1111-4111-8111-111111111111');
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('app-announcements-page')).toBeNull();
    expect(root.querySelector('.home-heading .bell')).toBeNull();
    const menu = root.querySelector('app-header details') as HTMLDetailsElement;
    menu.open = true;
    expect(menu.textContent).not.toContain('Announcements');
    expect(menu.textContent).toContain('Settings');
  });

  it('opens the inbox for a signed-in member and closes it on sign-out', () => {
    const facade = TestBed.inject(AppShellFacade);
    const member = signal(true);
    vi.spyOn(facade, 'isAuthenticated').mockImplementation(member);
    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    const bell = root.querySelector('.home-heading .bell') as HTMLButtonElement;
    expect(bell).not.toBeNull();
    bell.click();
    fixture.detectChanges();
    expect(root.querySelector('app-announcements-page')).not.toBeNull();
    member.set(false);
    fixture.detectChanges();
    expect(root.querySelector('app-announcements-page')).toBeNull();
    expect(root.querySelector('.home-heading .bell')).toBeNull();
  });

  it('opens Daily Readings when liturgical data is unavailable', () => {
    const facade = TestBed.inject(AppShellFacade);
    vi.spyOn(facade, 'todayLiturgicalDay').mockReturnValue(null);
    const open = vi.spyOn(window, 'open').mockImplementation(() => null);
    facade.showDailyTab();
    expect(open).toHaveBeenCalledWith('https://bible.usccb.org/daily-bible-reading', '_blank', 'noopener,noreferrer');
    expect(facade.currentTab()).toBe('home');
    open.mockRestore();
  });

  it('saves completion before congratulating, retries reset, and starts a fresh cycle', () => {
    const facade = TestBed.inject(AppShellFacade);
    const api = TestBed.inject(SanctuaryApiService);
    vi.spyOn(facade, 'isAuthenticated').mockReturnValue(true);
    vi.spyOn(facade, 'novenaDetail').mockReturnValue({ id: 'cycle', title: 'Cycle', days: Array.from({ length: 9 }, (_, i) => ({ dayNumber: i + 1 })) } as unknown as NovenaDetail);
    vi.spyOn(facade, 'selectedNovenaDay').mockReturnValue({ dayNumber: 9 } as never);
    vi.spyOn(facade, 'userNovenaCommitments').mockReturnValue([{ novenaId: 'cycle', startedAt: '2026-01-01T00:00:00Z', currentDay: 9, completedDays: [1,2,3,4,5,6,7,8], status: 'active' } as UserNovenaCommitment]);
    const saved = new Subject<UserNovenaCommitment>();
    const save = vi.spyOn(api, 'saveNovenaCommitment').mockReturnValue(saved);
    facade.completeSelectedNovenaDay();
    facade.completeSelectedNovenaDay();
    expect(save).toHaveBeenCalledTimes(1);
    expect(facade.completedNovenaTitle()).toBeNull();
    saved.next({} as UserNovenaCommitment);
    saved.complete();
    expect(facade.completedNovenaTitle()).toBe('Cycle');
    expect(facade.selectedNovenaProgress()?.completedDays).toEqual([1,2,3,4,5,6,7,8,9]);
    const reset = new Subject<void>();
    const remove = vi.spyOn(api, 'deleteNovenaCommitment').mockReturnValue(reset);
    facade.closeCompletionModal();
    facade.closeCompletionModal();
    expect(remove).toHaveBeenCalledTimes(1);
    reset.error(new Error('offline'));
    expect(facade.completedNovenaTitle()).toBe('Cycle');
    expect(facade.selectedNovenaProgress()?.completedDays).toEqual([1,2,3,4,5,6,7,8,9]);
    expect(facade.novenaSaveError()).toBe(true);
    remove.mockReturnValue(of(undefined));
    facade.closeCompletionModal();
    expect(facade.completedNovenaTitle()).toBeNull();
    expect(facade.novenaSaveError()).toBe(false);
    expect(facade.selectedNovenaProgress()).toBeNull(); // The old server-list snapshot cannot resurrect it.
    expect(facade.selectedNovenaDayNumber()).toBe(1);
    expect(facade.localNovenaProgress()['cycle']).toBeUndefined();
    const failedRestart = new Subject<UserNovenaCommitment>();
    save.mockReturnValue(failedRestart);
    facade.startSelectedNovena();
    failedRestart.error(new Error('offline'));
    expect(facade.selectedNovenaProgress()).toBeNull();
    expect(facade.novenaSavePending()).toBe(false);
    expect(facade.novenaSaveError()).toBe(true);
    save.mockReturnValue(of({} as UserNovenaCommitment));
    facade.startSelectedNovena();
    const request = save.mock.calls[2][1];
    expect(request.currentDay).toBe(1);
    expect(request.completedDays).toEqual([]);
    expect(request.status).toBe('active');
    expect(facade.selectedNovenaProgress()?.completedDays).toEqual([]);
    expect(facade.novenaSaveError()).toBe(false);
  });

  it('restores Start Novena after the initial save fails and allows retry', () => {
    const facade = TestBed.inject(AppShellFacade);
    const api = TestBed.inject(SanctuaryApiService);
    vi.spyOn(facade, 'isAuthenticated').mockReturnValue(true);
    vi.spyOn(facade, 'novenaDetail').mockReturnValue({ id: 'start-retry', title: 'Cycle', days: [{ dayNumber: 1 }] } as unknown as NovenaDetail);
    vi.spyOn(facade, 'userNovenaCommitments').mockReturnValue([]);
    const failedSave = new Subject<UserNovenaCommitment>();
    const save = vi.spyOn(api, 'saveNovenaCommitment').mockReturnValue(failedSave);

    facade.startSelectedNovena();
    facade.startSelectedNovena();
    expect(save).toHaveBeenCalledTimes(1);
    failedSave.error(new Error('offline'));
    expect(facade.localNovenaProgress()['start-retry']).toBeUndefined();
    expect(facade.selectedNovenaProgress()).toBeNull();
    expect(facade.novenaSavePending()).toBe(false);
    expect(facade.novenaSaveError()).toBe(true);

    save.mockReturnValue(of({} as UserNovenaCommitment));
    facade.startSelectedNovena();
    expect(save).toHaveBeenCalledTimes(2);
    expect(facade.selectedNovenaProgress()?.status).toBe('active');
    expect(facade.selectedNovenaProgress()?.currentDay).toBe(1);
    expect(facade.selectedNovenaProgress()?.completedDays).toEqual([]);
    expect(facade.novenaSaveError()).toBe(false);
  });

  it('refreshes the detail after congratulations Done so the user can start again', () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    const api = TestBed.inject(SanctuaryApiService);
    vi.spyOn(facade, 'isAuthenticated').mockReturnValue(true);
    vi.spyOn(facade, 'novenaDetail').mockReturnValue({
      id: 'done-restart', title: 'Cycle', intentions: [], imageUrl: null,
      days: [{ dayNumber: 1, title: 'Day one', body: 'Prayer' }],
    } as unknown as NovenaDetail);
    vi.spyOn(facade, 'userNovenaCommitments').mockReturnValue([{
      novenaId: 'done-restart', startedAt: '2026-01-01T00:00:00Z',
      currentDay: 1, completedDays: [], status: 'active',
      reminderEnabled: false, reminderMorningHour: null, reminderEveningHour: null,
      reminderTimeZoneId: 'UTC', updatedAt: '2026-01-01T00:00:00Z',
    }]);
    const save = vi.spyOn(api, 'saveNovenaCommitment').mockReturnValue(of({} as UserNovenaCommitment));
    const reset = new Subject<void>();
    vi.spyOn(api, 'deleteNovenaCommitment').mockReturnValue(reset);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    (Array.from(root.querySelectorAll('button')).find(button =>
      button.textContent?.includes('Mark Day 1 Complete')) as HTMLButtonElement).click();
    fixture.detectChanges();
    const done = root.querySelector('.completion-modal button') as HTMLButtonElement;
    expect(done.textContent).toContain('Done');
    done.click();
    fixture.detectChanges();
    expect(done.disabled).toBe(true);
    reset.next();
    reset.complete();
    fixture.detectChanges();

    expect(root.querySelector('.completion-modal')).toBeNull();
    expect(root.querySelector('[role="progressbar"]')?.getAttribute('aria-valuenow')).toBe('0');
    const start = root.querySelector('.detail-actions .primary-action') as HTMLButtonElement;
    expect(start.textContent).toContain('Start Novena');
    expect(start.disabled).toBe(false);
    start.click();
    fixture.detectChanges();
    expect(save.mock.calls[1][1]).toMatchObject({ currentDay: 1, completedDays: [], status: 'active' });
    expect(root.querySelector('.detail-actions .danger-action')?.textContent).toContain('Stop Novena');
  });

  it('does not congratulate on a failed final-day save', () => {
    const facade = TestBed.inject(AppShellFacade);
    const api = TestBed.inject(SanctuaryApiService);
    vi.spyOn(facade, 'isAuthenticated').mockReturnValue(true);
    vi.spyOn(facade, 'novenaDetail').mockReturnValue({ id: 'failed-cycle', title: 'Cycle', days: [{ dayNumber: 1 }] } as unknown as NovenaDetail);
    vi.spyOn(facade, 'selectedNovenaDay').mockReturnValue({ dayNumber: 1 } as never);
    vi.spyOn(facade, 'selectedNovenaProgress').mockReturnValue({ novenaId: 'failed-cycle', startedAt: '2026-01-01T00:00:00Z', currentDay: 1, completedDays: [], status: 'active' });
    const save = new Subject<UserNovenaCommitment>();
    vi.spyOn(api, 'saveNovenaCommitment').mockReturnValue(save);
    facade.completeSelectedNovenaDay();
    save.error(new Error('offline'));
    expect(facade.completedNovenaTitle()).toBeNull();
    expect(facade.novenaSavePending()).toBe(false);
    expect(facade.novenaSaveError()).toBe(true);
    expect(facade.localNovenaProgress()['failed-cycle'].completedDays).toEqual([]);
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should render title', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.detectChanges();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Welcome to your sanctuary');
  });

  it('should render the privacy policy from its direct URL', async () => {
    window.history.replaceState({}, '', '/privacy');
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.detectChanges();

    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.textContent).toContain('Sanctuary Privacy Policy');
    expect(compiled.textContent).toContain('Information We Collect');
  });

  it('routes registered users from the account prompt directly to sign in', () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    facade.requireAccount('favorite-saint');
    fixture.detectChanges();

    const buttons = Array.from(fixture.nativeElement.querySelectorAll('.account-required-actions button')) as HTMLButtonElement[];
    buttons.find((button) => button.textContent?.includes('Sign in'))?.click();

    expect(facade.currentTab()).toBe('auth');
    expect(facade.authInitialStep()).toBe('login');
    expect(facade.accountRequiredPrompt()).toBe(false);
  });

  it('uses sign-in first and dismisses without starting a protected action', () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    facade.requireAccount('favorite-novena');
    fixture.detectChanges();
    const buttons = Array.from(fixture.nativeElement.querySelectorAll('.account-required-actions button')) as HTMLButtonElement[];
    expect(buttons.map(button => button.textContent?.trim())).toEqual(['Sign in', 'Register', 'Dismiss']);
    buttons[2].click();
    expect(facade.accountRequiredPrompt()).toBe(false);
  });

  it('dismisses the account prompt on Escape without navigating to authentication', () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    facade.requireAccount('start-novena');
    fixture.detectChanges();
    const before = facade.currentTab();
    fixture.nativeElement.querySelector('.account-required-dialog').dispatchEvent(new Event('cancel', { cancelable: true }));
    expect(facade.accountRequiredPrompt()).toBe(false);
    expect(facade.currentTab()).toBe(before);
  });

  it('routes new users from the account prompt directly to registration', () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    facade.requireAccount('favorite-novena');
    fixture.detectChanges();

    const buttons = Array.from(fixture.nativeElement.querySelectorAll('.account-required-actions button')) as HTMLButtonElement[];
    buttons.find((button) => button.textContent?.includes('Register'))?.click();

    expect(facade.currentTab()).toBe('auth');
    expect(facade.authInitialStep()).toBe('register');
    expect(facade.accountRequiredPrompt()).toBe(false);
  });

  it('returns to the home screen after prompt authentication completes', () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    facade.openAuthenticationFromPrompt('login');
    fixture.detectChanges();

    const authPage = fixture.debugElement.query(By.directive(AuthPageComponent)).componentInstance as AuthPageComponent;
    authPage.authenticated.emit();

    expect(facade.currentTab()).toBe('home');
  });

  it('returns to the originating detail tab after prompt authentication completes', () => {
    const facade = TestBed.inject(AppShellFacade);
    facade.setTab('novenas');
    facade.requireAccount('start-novena');
    facade.openAuthenticationFromPrompt('login');

    facade.completePromptAuthentication();

    expect(facade.currentTab()).toBe('novenas');
  });
});
