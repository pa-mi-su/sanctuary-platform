import { Subject } from 'rxjs';
import { SanctuaryApiService, NovenaDetail, UserNovenaCommitment } from './core/api/sanctuary-api.service';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { App } from './app';
import { SANCTUARY_API_BASE_URL } from './core/api/sanctuary-api.config';
import { SANCTUARY_AUTH_CONFIG } from './core/auth/sanctuary-auth.config';
import { AppShellFacade } from './core/state/app-shell.facade';
import { HomePageComponent } from './pages/home-page.component';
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

  it('opens learning from the actual Home card', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    fixture.detectChanges();
    const home = fixture.debugElement.query(By.directive(HomePageComponent));
    expect(home).not.toBeNull();
    const button = Array.from(home.nativeElement.querySelectorAll('button')).find(
      (element) => (element as HTMLButtonElement).textContent?.includes('Learn Your Faith'),
    ) as HTMLButtonElement;
    expect(button).toBeTruthy();
    button.click();
    fixture.detectChanges();
    expect((fixture.componentInstance as unknown as { overlay: () => string }).overlay()).toBe('learn');
  });

  it('restarts a completed novena at day one and blocks duplicate starts while saving', () => {
    const facade = TestBed.inject(AppShellFacade);
    const api = TestBed.inject(SanctuaryApiService);
    vi.spyOn(facade, 'isAuthenticated').mockReturnValue(true);
    vi.spyOn(facade, 'novenaDetail').mockReturnValue({ id: 'repeat', slug: 'repeat', title: 'Repeat', days: [] } as unknown as NovenaDetail);
    const old = { novenaId: 'repeat', startedAt: '2026-01-01T00:00:00Z', currentDay: 9, completedDays: [1,2,3,4,5,6,7,8,9], status: 'completed', reminderEnabled: false, reminderMorningHour: null, reminderEveningHour: null, reminderTimeZoneId: 'UTC', updatedAt: '2026-01-09T00:00:00Z' } as UserNovenaCommitment;
    facade.userNovenaCommitments.set([old]);
    expect(facade.selectedNovenaProgress()).toBeNull();
    const response = new Subject<UserNovenaCommitment>();
    const save = vi.spyOn(api, 'saveNovenaCommitment').mockReturnValue(response);
    facade.startSelectedNovena();
    facade.startSelectedNovena();
    expect(save).toHaveBeenCalledTimes(1);
    const request = save.mock.calls[0][1];
    expect(request.currentDay).toBe(1);
    expect(request.completedDays).toEqual([]);
    expect(request.status).toBe('active');
    expect(request.startedAt).not.toBe(old.startedAt);
    response.next({ ...old, ...request });
    expect(facade.selectedNovenaProgress()?.currentDay).toBe(1);
    expect(facade.selectedNovenaProgress()?.completedDays).toEqual([]);
    expect(facade.novenaSavePending()).toBe(false);
  });

  it('finishes a cycle and allows a fresh cycle without retaining checked days', () => {
    const facade = TestBed.inject(AppShellFacade);
    const api = TestBed.inject(SanctuaryApiService);
    vi.spyOn(facade, 'isAuthenticated').mockReturnValue(true);
    vi.spyOn(facade, 'novenaDetail').mockReturnValue({ id: 'cycle', slug: 'cycle', title: 'Cycle', days: [{ dayNumber: 1 }] } as unknown as NovenaDetail);
    const active = { novenaId: 'cycle', startedAt: '2026-01-01T00:00:00Z', currentDay: 1, completedDays: [], status: 'active', reminderEnabled: false, reminderMorningHour: null, reminderEveningHour: null, reminderTimeZoneId: 'UTC', updatedAt: '2026-01-01T00:00:00Z' } satisfies UserNovenaCommitment;
    facade.userNovenaCommitments.set([active]);
    const finish = new Subject<UserNovenaCommitment>();
    const restart = new Subject<UserNovenaCommitment>();
    const save = vi.spyOn(api, 'saveNovenaCommitment').mockReturnValueOnce(finish).mockReturnValueOnce(restart);
    facade.completeSelectedNovenaDay();
    expect(save.mock.calls[0][1].status).toBe('completed');
    finish.next({ ...active, ...save.mock.calls[0][1] });
    finish.complete();
    expect(facade.selectedNovenaProgress()).toBeNull();
    expect(facade.completedNovenaTitle()).toBe('Cycle');
    facade.closeCompletionModal();
    facade.startSelectedNovena();
    expect(save.mock.calls[1][1].currentDay).toBe(1);
    expect(save.mock.calls[1][1].completedDays).toEqual([]);
    restart.next({ ...active, ...save.mock.calls[1][1] });
    restart.complete();
    expect(facade.selectedNovenaProgress()?.status).toBe('active');
  });

  it('keeps completed novenas restartable after a failed save', () => {
    const facade = TestBed.inject(AppShellFacade);
    const api = TestBed.inject(SanctuaryApiService);
    vi.spyOn(facade, 'isAuthenticated').mockReturnValue(true);
    vi.spyOn(facade, 'novenaDetail').mockReturnValue({ id: 'retry', slug: 'retry', title: 'Retry', days: [] } as unknown as NovenaDetail);
    facade.userNovenaCommitments.set([{ novenaId: 'retry', startedAt: '2026-01-01T00:00:00Z', currentDay: 9, completedDays: [1,2,3,4,5,6,7,8,9], status: 'completed' } as UserNovenaCommitment]);
    const response = new Subject<UserNovenaCommitment>();
    vi.spyOn(api, 'saveNovenaCommitment').mockReturnValue(response);
    facade.startSelectedNovena();
    response.error(new Error('offline'));
    expect(facade.selectedNovenaProgress()).toBeNull();
    expect(facade.novenaSavePending()).toBe(false);
    expect(facade.novenaSaveError()).toBe(true);
  });

  it('does not reopen the retired liturgical calendar', () => {
    const facade = TestBed.inject(AppShellFacade);
    facade.setTab('liturgical');
    expect(facade.currentTab()).toBe('home');
    vi.spyOn(facade, 'todayLiturgicalDay').mockReturnValue(null);
    const open = vi.spyOn(window, 'open').mockImplementation(() => null);
    facade.showDailyTab();
    expect(open).toHaveBeenCalledWith(expect.stringMatching(/^https:\/\/bible\.usccb\.org\/bible\/readings\/\d{6}\.cfm$/), '_blank', 'noopener,noreferrer');
    expect(facade.currentTab()).toBe('home');
    open.mockRestore();
  });

  it('does not render seasonal legends in Saints or Novenas', async () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    for (const tab of ['saints', 'novenas'] as const) {
      facade.setTab(tab);
      await fixture.whenStable();
      fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('.season-legend')).toBeNull();
      expect(fixture.nativeElement.querySelector('app-liturgical-page')).toBeNull();
    }
  });

  it('shows prayer search but keeps the Rosary catalog free of an unnecessary search field', async () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    facade.openPrayersList();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-prayers-page input')).not.toBeNull();
    facade.openRosariesList();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-prayers-page')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('app-prayers-page input')).toBeNull();
  });

  it('uses the same localized seven weekday labels as the native calendars', () => {
    const facade = TestBed.inject(AppShellFacade);
    for (const [language, expected] of [
      ['en', ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat']],
      ['es', ['Dom', 'Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb']],
      ['pl', ['Nd', 'Pn', 'Wt', 'Śr', 'Cz', 'Pt', 'Sb']],
    ] as const) {
      facade.setLanguage(language);
      expect(facade.weekdayLabels).toEqual(expected);
    }
  });

  it('renders every public screen family in every supported language', async () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    const routes = [
      ['home', 'app-home-page'], ['saints', 'app-saints-page'],
      ['novenas', 'app-novenas-page'], ['prayers', 'app-prayers-page'],
      ['rosaries', 'app-prayers-page'], ['intentions', 'app-term-search-page'],
      ['patronage', 'app-term-search-page'], ['auth', 'app-auth-page'],
      ['about', 'app-about-page'], ['me', 'app-me-page'],
    ] as const;
    for (const language of ['en', 'es', 'pl'] as const) {
      facade.setLanguage(language);
      for (const [tab, selector] of routes) {
        facade.setTab(tab);
        await fixture.whenStable();
        fixture.detectChanges();
        expect(fixture.nativeElement.querySelector(selector), `${language}/${tab}`).not.toBeNull();
        expect(fixture.nativeElement.querySelector('app-liturgical-page')).toBeNull();
      }
      for (const document of ['support', 'privacy'] as const) {
        facade.openLegalDocument(document);
        await fixture.whenStable();
        fixture.detectChanges();
        expect(fixture.nativeElement.querySelector('app-legal-document-page')).not.toBeNull();
        facade.closeLegalDocument();
        fixture.detectChanges();
        expect(fixture.nativeElement.querySelector('app-about-page')).not.toBeNull();
      }
    }
  });

  it('keeps calendar view changes, search, and return navigation wired through rendered screens', async () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    for (const tab of ['saints', 'novenas'] as const) {
      facade.setTab(tab);
      for (const view of ['day', 'week', 'month'] as const) {
        await fixture.whenStable();
        fixture.detectChanges();
        const page = fixture.debugElement.query(By.css(`app-${tab}-page`));
        page.triggerEventHandler('changeView', view);
        fixture.detectChanges();
        expect(tab === 'saints' ? facade.saintsView() : facade.novenasView()).toBe(view);
        expect(fixture.nativeElement.querySelector('.season-legend')).toBeNull();
      }
      const page = fixture.debugElement.query(By.css(`app-${tab}-page`));
      page.triggerEventHandler('openSearch');
      fixture.detectChanges();
      expect(tab === 'saints' ? facade.saintsMode() : facade.novenasMode()).toBe('list');
      page.triggerEventHandler('goHome');
      fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('app-home-page')).not.toBeNull();
    }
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
    buttons.find((button) => button.textContent?.includes('Sign In'))?.click();

    expect(facade.currentTab()).toBe('auth');
    expect(facade.authInitialStep()).toBe('login');
    expect(facade.accountRequiredPrompt()).toBe(false);
  });

  it('routes new users from the account prompt directly to registration', () => {
    const fixture = TestBed.createComponent(App);
    const facade = TestBed.inject(AppShellFacade);
    facade.requireAccount('favorite-novena');
    fixture.detectChanges();

    const buttons = Array.from(fixture.nativeElement.querySelectorAll('.account-required-actions button')) as HTMLButtonElement[];
    buttons.find((button) => button.textContent?.includes('Create Account'))?.click();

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
