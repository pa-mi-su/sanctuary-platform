import { AccountPromptPanelComponent } from './account-prompt-panel.component';
import { EdgeBackDirective } from '../core/navigation/edge-back.directive';
import { Component, computed, effect, inject, input, OnDestroy, output, signal, viewChild, ElementRef, untracked } from '@angular/core';
import { Subscription } from 'rxjs';
import { SanctuaryApiService, SaintSummary, SleepStory } from '../core/api/sanctuary-api.service';
import { FEATURED_SAINTS } from './featured-saints';
type AppLanguage = 'en' | 'es' | 'pl';
type Action = 'daily' | 'patronage' | 'intentions' | 'rosary' | 'prayers';
interface Slide { title: string; label: string; image: string; action?: Action; saint?: SaintSummary; }
export function sleepMediaUrlAllowed(value: string | null | undefined): boolean {
  if (!value) return false;
  try {
    const url = new URL(value);
    return url.protocol === 'https:' || (url.protocol === 'http:' && ['localhost','127.0.0.1'].includes(url.hostname) && ['localhost','127.0.0.1'].includes(globalThis.location?.hostname));
  } catch { return false; }
}
export function localDay(date: Date): string { return `${date.getFullYear()}-${date.getMonth() + 1}-${date.getDate()}`; }
export function chooseSaint(catalog: SaintSummary[], prior?: string): SaintSummary | null {
  const eligible = catalog.filter(s => s.slug && s.name?.trim() && s.imageUrl?.startsWith('https://'));
  const choices = eligible.length > 1 ? eligible.filter(s => s.slug !== prior) : eligible;
  return choices[Math.floor(Math.random() * choices.length)] ?? null;
}
@Component({
  selector: 'app-home-page', standalone: true, imports: [AccountPromptPanelComponent, EdgeBackDirective], styleUrl: './home-page.component.scss',
  template: `
    <div class="home-page">
      <header class="home-heading"><h1>{{ t('Home', 'Inicio', 'Start') }}</h1>
        @if (isAuthenticated()) {
        <button class="bell" type="button" (click)="openInbox.emit()" [attr.aria-label]="t('Announcements', 'Anuncios', 'Ogłoszenia')"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true"><path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9ZM10 21h4" /></svg><span aria-hidden="true">{{ unread() ? '●' : '' }}</span></button>
        }
      </header>
      <section class="carousel" aria-roledescription="carousel" [attr.aria-label]="t('Featured', 'Destacados', 'Polecane')"
        (mouseenter)="hovered = true" (mouseleave)="hovered = false" (focusin)="focused = true" (focusout)="focused = false"
        (keydown.arrowleft)="move(-1)" (keydown.arrowright)="move(1)"
        (pointerdown)="startSwipe($event)" (pointerup)="endSwipe($event)" (pointercancel)="cancelSwipe()">
        @let slide = slides()[page()];
        <div class="hero" [class.saint-slide]="!!slide.saint">
          @if (slide.saint) {
            <div class="saint-artwork"><img [src]="slide.image" alt="" fetchpriority="high" /></div>
          } @else {
            <img class="hero-art" [src]="slide.image" alt="" fetchpriority="high" />
          }
          <div class="hero-caption">
            <span class="label" [class.gold]="!!slide.saint">{{ slide.label }}</span>
            <h2>{{ slide.title }}</h2>
            @if (slide.action || slide.saint) {
              <button class="hero-link" type="button" (click)="openSlide(slide)" [attr.aria-label]="slide.title + ': ' + slideButton(slide)">
                {{ slideButton(slide) }} <span aria-hidden="true">→</span>
              </button>
            } @else {
              <p>{{ t('Your daily prayer companion', 'Tu compañero de oración diaria', 'Twój codzienny towarzysz modlitwy') }}</p>
            }
          </div>
        </div>
        <div class="controls">
          <div class="dots">@for (item of slides(); track $index) {
            <button type="button" (click)="select($index)" [attr.aria-label]="item.title" [attr.aria-current]="page() === $index ? 'true' : null"><span [class.active]="page() === $index"></span></button>
          }</div>
          <button class="playback" type="button" (click)="paused = !paused" [attr.aria-label]="paused ? t('Resume carousel', 'Reanudar carrusel', 'Wznów karuzelę') : t('Pause carousel', 'Pausar carrusel', 'Wstrzymaj karuzelę')">{{ paused ? '▶' : 'Ⅱ' }}</button>
        </div>
      </section>
      @for (shelf of shelves(); track shelf.title) {
        <section class="shelf" [style.--card-count]="shelf.cards.length"><h2>{{ shelf.title }}</h2><div class="shelf-track" tabindex="0" [attr.aria-label]="shelf.title">
          @for (card of shelf.cards; track card.action) {
            <button type="button" class="shelf-card" (click)="openAction(card.action!)"><img [src]="card.image" alt="" loading="lazy" /><strong>{{ card.title }}</strong>@if (card.action === 'daily') { <small>{{ card.label }}</small> }</button>
          }
        </div></section>
        @if ($first) {
            @for (catalog of sleepCatalogs(); track catalog.kind) {
              <section class="shelf" [style.--card-count]="catalog.items.length || 3"><h2>{{ catalog.title }}</h2><div class="shelf-track" tabindex="0" [attr.aria-label]="catalog.title">
                @for (story of catalog.items; track story.id) {
                  <button type="button" class="shelf-card" (click)="openSleep(story)"><img [src]="story.imageUrl" alt="" loading="lazy" referrerpolicy="no-referrer" /><strong>{{ story.title }}</strong><small>{{ catalog.label }}</small>
                    @if (story.scriptureReference) { <small>{{ story.scriptureReference }}</small> }
                    @if (story.availability === 'coming_soon') { <small>{{ t('Coming soon', 'Próximamente', 'Wkrótce') }}</small> }
                  </button>
                } @empty {
                  <p>{{ t('Recordings are being prepared.', 'Estamos preparando las grabaciones.', 'Przygotowujemy nagrania.') }}</p>
                }
              </div></section>
            }

        }
      }
      @if (player(); as story) {
        <dialog #sleepDialog appEdgeBack (edgeBack)="closeSleep()" class="sleep-detail" (cancel)="cancelSleep($event)" [attr.aria-label]="story.title">
          <header><button type="button" class="detail-back" [attr.aria-label]="t('Back', 'Volver', 'Wstecz')" (click)="closeSleep()">←</button></header>
          <img class="sleep-cover" [src]="story.imageUrl" alt="" referrerpolicy="no-referrer" />
          <p class="sleep-category">{{ t('Peaceful stories rooted in Scripture', 'Historias tranquilas inspiradas en la Biblia', 'Spokojne opowieści zakorzenione w Piśmie Świętym') }}</p>
          <h2>{{ story.title }}</h2><p>{{ story.description }}</p>
          @if (story.scriptureReference) { <p>{{ story.scriptureReference }}</p> }
          @if (!isAuthenticated()) {
            <button type="button" class="play-session" (click)="showSleepUnlock.set(true)">▶ {{ t('Play Session', 'Reproducir sesión', 'Odtwórz sesję') }}</button>
            <p>{{ t('Sign in or create a free account to listen and read the full text.', 'Inicia sesión o crea una cuenta gratuita para escuchar y leer el texto completo.', 'Zaloguj się lub załóż bezpłatne konto, aby słuchać nagrania i czytać pełny tekst.') }}</p>
          } @else if (story.audioUrl) {
            <audio controls preload="metadata" [src]="story.audioUrl" (error)="audioFailed.set(true)"></audio>
          } @else {
            <h3>{{ t('Coming soon', 'Próximamente', 'Wkrótce') }}</h3>
            <p>{{ t('Your recording will appear here when it is ready.', 'La grabación aparecerá aquí cuando esté lista.', 'Nagranie pojawi się tutaj, gdy będzie gotowe.') }}</p>
          }
          @if (detailLoading()) { <p role="status">{{ t('Loading…', 'Cargando…', 'Wczytywanie…') }}</p> }
          @if (audioFailed() || detailFailed()) { <button type="button" (click)="openSleep(story)">{{ t('Try again', 'Inténtalo de nuevo', 'Spróbuj ponownie') }}</button> }
          @if (isAuthenticated() && story.transcript?.trim()) {
            <section aria-labelledby="sleep-text-heading">
              <h3 id="sleep-text-heading">{{ story.kind === 'scripture' ? t('Scripture text', 'Texto bíblico', 'Tekst Pisma Świętego') : t('Story text', 'Texto de la historia', 'Tekst opowieści') }}@if (story.transcriptLanguage === 'en' && currentLanguage() !== 'en') { · {{ t('English', 'Inglés', 'Po angielsku') }} }</h3>
              <div class="sleep-transcript" [attr.lang]="story.transcriptLanguage || null">{{ story.transcript }}</div>
            </section>
          }
          @if (showSleepUnlock()) {
            <dialog #unlockDialog appEdgeBack (edgeBack)="dismissSleepUnlock()" class="unlock-overlay" [attr.aria-label]="t('Unlock with a free account', 'Desbloquea con una cuenta gratuita', 'Odblokuj z bezpłatnym kontem')" (cancel)="$event.preventDefault(); $event.stopPropagation(); dismissSleepUnlock()" (close)="showSleepUnlock.set(false)" (click)="$event.target === unlockDialog && dismissSleepUnlock()">
              <app-account-prompt-panel [language]="currentLanguage()" [sleep]="true"
                (signIn)="unlockSleep('login')" (register)="unlockSleep('register')" (dismiss)="dismissSleepUnlock()" />
            </dialog>
          }

        </dialog>
      }
    </div>`
})
export class HomePageComponent implements OnDestroy {
  readonly isAuthenticated = input(false);
  readonly requireAccount = output<'login' | 'register'>();
  readonly showSleepUnlock = signal(false);
  readonly unlockDialog = viewChild<ElementRef<HTMLDialogElement>>('unlockDialog');
  readonly sleepDialog = viewChild<ElementRef<HTMLDialogElement>>('sleepDialog');
  readonly detailLoading = signal(false); readonly detailFailed = signal(false);
  readonly isEnglish = input(true);
  readonly currentLanguage = input<AppLanguage>('en');
  readonly unread = input(false);
  readonly obscured = input(false);
  readonly openInbox = output<void>();
  readonly openSaint = output<SaintSummary>();
  readonly openPrayers = output<void>(); readonly openRosaries = output<void>();
  readonly openDaily = output<void>(); readonly openIntentions = output<void>(); readonly openPatronage = output<void>();
  readonly openRosaryPrayer = output<string>();
  private readonly recommendation = signal<string | null>(null);
  private rosaryDay = '';
  private rosaryRequest?: Subscription;
  private retryRosaryAfter = 0;
  private readonly api = inject(SanctuaryApiService);
  readonly page = signal(0); readonly saint = signal<SaintSummary | null>(null);
  readonly stories = signal<SleepStory[]>([]); readonly scripture = signal<SleepStory[]>([]); readonly player = signal<SleepStory | null>(null); readonly audioFailed = signal(false);
  paused = false; hovered = false; focused = false;
  private subscriptions = new Subscription(); private nextRotation = Date.now() + 7000;
  private swipe: { x: number; y: number } | null = null;
  private suppressClickUntil = 0;
  private day = '';
  private catalog: SaintSummary[] = [];
  readonly actions = computed<Slide[]>(() => [
    { title: this.t('Daily Mass Readings', 'Lecturas de la misa del día', 'Czytania mszalne na dziś'), label: this.t('U.S. calendar · USCCB', 'Calendario de EE. UU. · USCCB · en inglés', 'Kalendarz USA · USCCB · po angielsku'), image: this.art('scripture'), action: 'daily' },
    { title: this.t('Prayers', 'Oraciones', 'Modlitwy'), label: this.t('Browse Catholic prayers', 'Explora las oraciones católicas', 'Przeglądaj modlitwy katolickie'), image: this.art('prayers-v2'), action: 'prayers' },
    { title: this.t('Patronage', 'Patronazgos', 'Patronaty'), label: this.t('Find a patron saint', 'Encuentra un santo patrón', 'Znajdź świętego patrona'), image: this.art('patronage-v2'), action: 'patronage' },
    { title: this.t('Intentions', 'Intenciones', 'Intencje'), label: this.t('Find a novena by intention', 'Encuentra una novena por intención', 'Znajdź nowennę według intencji'), image: this.art('intentions-v2'), action: 'intentions' },
    { title: this.t('Rosary', 'Rosario', 'Różaniec'), label: this.t('Browse the Rosary prayers', 'Explora las oraciones del rosario', 'Przeglądaj modlitwy różańcowe'), image: this.art('rosary-v2'), action: 'rosary' }
  ]);
  readonly slides = computed<Slide[]>(() => {
    const saint = this.saint();
    const slug = this.recommendation();
    const mysteryLabels: Record<string, string> = {
      rosary_joyful_mysteries: this.t('Joyful Mysteries', 'Misterios gozosos', 'Tajemnice radosne'),
      rosary_sorrowful_mysteries: this.t('Sorrowful Mysteries', 'Misterios dolorosos', 'Tajemnice bolesne'),
      rosary_glorious_mysteries: this.t('Glorious Mysteries', 'Misterios gloriosos', 'Tajemnice chwalebne'),
      rosary_luminous_mysteries: this.t('Luminous Mysteries', 'Misterios luminosos', 'Tajemnice światła'),
    };
    const actions = this.actions().map(card => card.action === 'rosary' && slug && mysteryLabels[slug]
      ? { ...card, title: this.t('Today’s Rosary', 'Rosario de hoy', 'Różaniec na dziś'), label: mysteryLabels[slug] } : card);
    return [{ title: this.t('Welcome to your sanctuary', 'Bienvenido a tu santuario', 'Witamy w twoim sanktuarium'), label: 'Sanctuary', image: this.art('welcome') },
      ...(saint ? [{ title: saint.name, label: this.t('From the Saints Calendar', 'Del calendario de los santos', 'Z kalendarza świętych'), image: saint.imageUrl!, saint }] : []), ...actions];
  });
  readonly shelves = computed(() => [{ title: this.t('Discover', 'Descubrir', 'Odkrywaj'), cards: [this.actions()[0], this.actions()[2], this.actions()[3]] },
    { title: this.t('Daily Practices', 'Prácticas diarias', 'Codzienne praktyki'), cards: [this.actions()[4], this.actions()[1]] }]);
  readonly sleepCatalogs = computed(() => [
    { kind: 'story', title: this.t('Bible Stories for Sleep', 'Historias bíblicas para dormir', 'Opowieści biblijne na dobranoc'), label: this.t('Peaceful stories rooted in Scripture', 'Historias tranquilas inspiradas en la Biblia', 'Spokojne opowieści zakorzenione w Piśmie Świętym'), items: [...this.stories(), ...this.scripture()] }
  ]);
  private readonly resume = () => { this.refreshSaint(); this.nextRotation = Date.now() + 7000; };
  private timer = setInterval(() => {
    this.refreshSaint();
    if (Date.now() < this.nextRotation) return;
    this.nextRotation = Date.now() + 7000;
    if (!this.paused && !this.hovered && !this.focused && !this.obscured() && !this.player() && !document.hidden && document.hasFocus() && !window.matchMedia('(prefers-reduced-motion: reduce)').matches) this.move(1);
  }, 1000);
  constructor() {
    window.addEventListener('focus', this.resume);
    document.addEventListener('visibilitychange', this.resume);
    effect(() => {
      const dialog = this.unlockDialog()?.nativeElement;
      if (dialog && !dialog.open && typeof dialog.showModal === 'function') dialog.showModal();
    });
    effect(() => {
      const dialog = this.sleepDialog()?.nativeElement;
      if (dialog && !dialog.open && typeof dialog.showModal === 'function') dialog.showModal();
    });
    effect(() => {
      const member = this.isAuthenticated();
      const lang = this.currentLanguage();
      this.subscriptions.unsubscribe(); this.subscriptions = new Subscription();
      this.catalog = FEATURED_SAINTS.map(s => ({ ...s, name: s.nameByLocale[lang], imageUrl: s.imageURL, summary: '', feastLabel: '' }));
      this.day = ''; this.refreshSaint(); this.stories.set([]); this.scripture.set([]); this.stopSleepAudio(); this.player.set(null);
      this.subscriptions.add(this.api.listSaints(lang, '').subscribe({ next: saints => {
        this.catalog = [...this.catalog, ...saints];
      }, error: () => {} }));
      this.subscriptions.add(this.api.getSleepStories(lang, 'story', !member).subscribe({ next: stories => this.stories.set(stories.filter(s => s.kind !== 'scripture' && sleepMediaUrlAllowed(s.imageUrl) && (!member || s.availability === 'coming_soon' || sleepMediaUrlAllowed(s.audioUrl)))), error: () => {} }));
      this.subscriptions.add(this.api.getSleepStories(lang, 'scripture', !member).subscribe({ next: stories => this.scripture.set(stories.filter(s => s.kind === 'scripture' && sleepMediaUrlAllowed(s.imageUrl) && (!member || s.availability === 'coming_soon' || sleepMediaUrlAllowed(s.audioUrl)) && s.scriptureReference?.trim() && s.bibleTranslation?.trim())), error: () => {} }));
    });
  }
  openSleep(story: SleepStory): void {
    this.showSleepUnlock.set(false); this.stopSleepAudio(); this.audioFailed.set(false); this.detailFailed.set(false); this.detailLoading.set(this.isAuthenticated()); this.player.set({ ...story, ...(this.isAuthenticated() ? {} : {audioUrl: '', transcript: ''}) });
    if (!this.isAuthenticated()) return;
    this.subscriptions.add(this.api.sleepStoryDetail(story.slug, this.currentLanguage()).subscribe({
      next: detail => { if (this.isAuthenticated() && this.player()?.id === story.id) { this.player.set(detail); this.detailLoading.set(false); } },
      error: () => { if (this.player()?.id === story.id) { this.detailFailed.set(true); this.detailLoading.set(false); } }
    }));
  }
  unlockSleep(step: 'login' | 'register'): void { this.closeSleep(); this.requireAccount.emit(step); }
  private stopSleepAudio(): void {
    untracked(() => {
      const audio = this.sleepDialog()?.nativeElement.querySelector('audio');
      if (audio) { audio.pause(); audio.removeAttribute('src'); audio.load(); }
    });
  }
  dismissSleepUnlock(): void { const dialog = this.unlockDialog()?.nativeElement; if (dialog?.open) dialog.close(); this.showSleepUnlock.set(false); this.sleepDialog()?.nativeElement.querySelector<HTMLButtonElement>('.play-session')?.focus(); }
  cancelSleep(event: Event): void { if (this.showSleepUnlock()) { event.preventDefault(); this.dismissSleepUnlock(); } else this.closeSleep(); }
  closeSleep(): void { this.showSleepUnlock.set(false); this.stopSleepAudio(); const dialog = this.sleepDialog()?.nativeElement; if (dialog?.open) dialog.close(); this.player.set(null); this.audioFailed.set(false); }
  private refreshRosary(day: string): void {
    if (day === this.rosaryDay && Date.now() < this.retryRosaryAfter) return;
    this.rosaryRequest?.unsubscribe();
    this.rosaryDay = day;
    this.retryRosaryAfter = Infinity;
    this.recommendation.set(null);
    this.rosaryRequest = this.api.getLiturgicalDay(day).subscribe({
      next: data => {
        const slug = data?.date === day ? data.rosaryPrayerSlug : undefined;
        if (slug && /^rosary_(joyful|sorrowful|glorious|luminous)_mysteries$/.test(slug)) this.recommendation.set(slug);
      },
      error: () => { this.retryRosaryAfter = Date.now() + 60_000; }
    });
  }
  refreshSaint(now = new Date()): void {
    this.refreshRosary(localDay(now));
    const day = localDay(now); if (day === this.day || !this.catalog.length) return;
    let cached: { day: string; saint: SaintSummary } | null = null;
    try { cached = JSON.parse(localStorage.getItem('sanctuary.web.featured-saint') || 'null'); } catch {}
    const matching = this.catalog.find(s => s.slug === cached?.saint?.slug);
    const saved = cached?.saint;
    const chosen = cached?.day === day && saved?.slug && saved.name && saved.imageUrl?.startsWith('https://')
      ? matching ?? saved : chooseSaint(this.catalog, saved?.slug);
    this.saint.set(chosen); this.day = day;
    if (chosen) { try { localStorage.setItem('sanctuary.web.featured-saint', JSON.stringify({ day, saint: chosen })); } catch {} }
  }
  select(index: number): void { this.page.set(index); this.nextRotation = Date.now() + 7000; }
  move(delta: number): void { this.select((this.page() + delta + this.slides().length) % this.slides().length); }
  cancelSwipe(): void { this.swipe = null; }
  startSwipe(event: PointerEvent): void { this.swipe = { x: event.clientX, y: event.clientY }; }
  endSwipe(event: PointerEvent): void {
    if (this.swipe && Math.abs(event.clientX - this.swipe.x) > 50 && Math.abs(event.clientY - this.swipe.y) < 60) {
      this.move(event.clientX < this.swipe.x ? 1 : -1); this.suppressClickUntil = Date.now() + 500;
    }
    this.swipe = null;
  }
  slideButton(slide: Slide): string {
    if (slide.saint) return this.t('Open details', 'Ver detalles', 'Otwórz szczegóły');
    if (slide.action === 'daily') return this.t('Read the readings', 'Leer las lecturas', 'Przeczytaj czytania');
    if (slide.action === 'rosary' && this.recommendation()) return this.t('Pray the Rosary', 'Rezar el rosario', 'Odmów różaniec');
    return this.t('Browse', 'Explorar', 'Przeglądaj');
  }
  openSlide(slide: Slide): void {
    if (Date.now() < this.suppressClickUntil) return;
    const slug = this.recommendation();
    if (slide.action === 'rosary' && slug && this.rosaryDay === localDay(new Date())) this.openRosaryPrayer.emit(slug);
    else if (slide.saint) this.openSaint.emit(slide.saint);
    else if (slide.action) this.openAction(slide.action);
  }
  openAction(action: Action): void {
    switch (action) { case 'daily': this.openDaily.emit(); break; case 'patronage': this.openPatronage.emit(); break; case 'intentions': this.openIntentions.emit(); break; case 'rosary': this.openRosaries.emit(); break; case 'prayers': this.openPrayers.emit(); }
  }
  art(name: string): string { return `home-editorial/${name}.jpg`; }
  t(en: string, es: string, pl: string): string { return this.currentLanguage() === 'es' ? es : this.currentLanguage() === 'pl' ? pl : en; }
  ngOnDestroy(): void { this.rosaryRequest?.unsubscribe(); this.stopSleepAudio(); window.removeEventListener('focus', this.resume); document.removeEventListener('visibilitychange', this.resume); clearInterval(this.timer); this.subscriptions.unsubscribe(); }
}
