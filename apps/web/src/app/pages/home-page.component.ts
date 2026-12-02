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
  selector: 'app-home-page', standalone: true, imports: [EdgeBackDirective], styleUrl: './home-page.component.scss',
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
              <button class="hero-link" type="button" (click)="openSlide(slide)" [attr.aria-label]="slide.title + ': ' + t('Open details', 'Ver detalles', 'Otwórz szczegóły')">
                {{ slide.saint ? t('Meet this saint', 'Conoce a este santo', 'Poznaj świętego') : t('Open details', 'Ver detalles', 'Otwórz szczegóły') }} <span aria-hidden="true">→</span>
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
        <section class="shelf"><h2>{{ shelf.title }}</h2><div class="shelf-track" tabindex="0" [attr.aria-label]="shelf.title">
          @for (card of shelf.cards; track card.action) {
            <button type="button" class="shelf-card" (click)="openAction(card.action!)"><img [src]="card.image" alt="" loading="lazy" /><strong>{{ card.title }}</strong></button>
          }
        </div></section>
        @if ($first) {
            @for (catalog of sleepCatalogs(); track catalog.kind) {
              <section class="shelf"><h2>{{ catalog.title }}</h2><div class="shelf-track" tabindex="0" [attr.aria-label]="catalog.title">
                @for (story of catalog.items; track story.id) {
                  <button type="button" class="shelf-card" (click)="openSleep(story)"><img [src]="story.imageUrl" alt="" loading="lazy" referrerpolicy="no-referrer" /><strong>{{ story.title }}</strong><small>{{ catalog.label }}</small>
                    @if (catalog.kind === 'scripture') { <small>{{ story.scriptureReference }} · {{ story.bibleTranslation }}</small> }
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
          <header><button type="button" class="detail-back" [attr.aria-label]="t('Back', 'Volver', 'Wstecz')" (click)="closeSleep()">←</button><span><svg aria-hidden="true" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="5" y="10" width="14" height="12" rx="2"/><path d="M8 10V6a4 4 0 0 1 8 0v4"/></svg> {{ t('Members only', 'Solo para miembros', 'Tylko dla zarejestrowanych') }}</span></header>
          <img class="sleep-cover" [src]="story.imageUrl" alt="" referrerpolicy="no-referrer" />
          <p class="sleep-category">{{ story.kind === 'scripture' ? t('Scripture reading', 'Lectura de la Biblia', 'Czytanie Pisma Świętego') : t('Original devotional story', 'Relato devocional original', 'Oryginalna opowieść religijna') }}</p>
          <h2>{{ story.title }}</h2><p>{{ story.description }}</p>
          @if (story.kind === 'scripture') { <p>{{ story.scriptureReference }} · {{ story.bibleTranslation }}</p> }
          @if (!isAuthenticated()) {
            <button type="button" class="play-session" (click)="showSleepUnlock.set(true)">▶ {{ t('Play Session', 'Reproducir sesión', 'Odtwórz sesję') }}</button>
            <p>{{ t('Registered members only. Sign in or create a free account to unlock this session.', 'Solo para usuarios registrados. Inicia sesión o crea una cuenta gratuita.', 'Tylko dla zarejestrowanych. Zaloguj się lub utwórz bezpłatne konto.') }}</p>
          } @else if (story.audioUrl) {
            <audio controls preload="metadata" [src]="story.audioUrl" (error)="audioFailed.set(true)"></audio>
          } @else {
            <h3>{{ t('Coming soon', 'Próximamente', 'Wkrótce') }}</h3>
            <p>{{ t('Your recording will appear here when it is ready. You can read the transcript below.', 'La grabación aparecerá aquí cuando esté lista. Puedes leer el texto abajo.', 'Nagranie pojawi się tutaj, gdy będzie gotowe. Poniżej możesz przeczytać tekst.') }}</p>
          }
          @if (detailLoading()) { <p role="status">{{ t('Loading…', 'Cargando…', 'Wczytywanie…') }}</p> }
          @if (audioFailed() || detailFailed()) { <button type="button" (click)="openSleep(story)">{{ t('Try again', 'Inténtalo de nuevo', 'Spróbuj ponownie') }}</button> }
          @if (isAuthenticated() && story.transcript) { <details><summary>{{ t('Read transcript', 'Leer el texto', 'Przeczytaj tekst') }}</summary><div class="sleep-transcript">{{ story.transcript }}</div></details> }
          @if (showSleepUnlock()) {
            <dialog #unlockDialog appEdgeBack (edgeBack)="dismissSleepUnlock()" class="unlock-overlay" [attr.aria-label]="t('Unlock with a free account', 'Desbloquea con una cuenta gratuita', 'Odblokuj z bezpłatnym kontem')" (cancel)="$event.preventDefault(); $event.stopPropagation(); dismissSleepUnlock()" (close)="showSleepUnlock.set(false)">
              <div [attr.aria-label]="t('Unlock with a free account', 'Desbloquea con una cuenta gratuita', 'Odblokuj z bezpłatnym kontem')" class="sleep-unlock">
                <h3>{{ t('Unlock with a free account', 'Desbloquea con una cuenta gratuita', 'Odblokuj z bezpłatnym kontem') }}</h3>
                <p>{{ t('Register or sign in to listen and read the full transcript.', 'Regístrate o inicia sesión para escuchar y leer el texto completo.', 'Zarejestruj się lub zaloguj, aby słuchać i czytać pełny tekst.') }}</p>
                <button type="button" (click)="unlockSleep('login')">{{ t('Sign in', 'Iniciar sesión', 'Zaloguj się') }}</button>
                <button type="button" (click)="unlockSleep('register')">{{ t('Register', 'Registrarse', 'Zarejestruj się') }}</button>
                <button type="button" (click)="dismissSleepUnlock()">{{ t('Dismiss', 'Ahora no', 'Nie teraz') }}</button>
              </div>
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
    { title: this.t('Daily Readings', 'Lecturas diarias', 'Czytania dzienne'), label: this.t('Readings and seasons', 'Lecturas y tiempos', 'Czytania i okresy'), image: this.art('scripture'), action: 'daily' },
    { title: this.t('Prayers', 'Oraciones', 'Modlitwy'), label: this.t('Daily essentials', 'Esenciales diarios', 'Na każdy dzień'), image: this.art('prayers-v2'), action: 'prayers' },
    { title: this.t('Patronage', 'Patronazgos', 'Patronaty'), label: this.t('Find a patron saint', 'Encuentra un santo patrón', 'Znajdź patrona'), image: this.art('patronage-v2'), action: 'patronage' },
    { title: this.t('Intentions', 'Intenciones', 'Intencje'), label: this.t('Search by need', 'Buscar por necesidad', 'Szukaj według potrzeby'), image: this.art('intentions-v2'), action: 'intentions' },
    { title: this.t('Rosary', 'Rosario', 'Różaniec'), label: this.t('Pray the mysteries', 'Reza los misterios', 'Módl się tajemnicami'), image: this.art('rosary-v2'), action: 'rosary' }
  ]);
  readonly slides = computed<Slide[]>(() => {
    const saint = this.saint();
    return [{ title: this.t('Welcome to your sanctuary', 'Bienvenido a tu santuario', 'Witamy w twoim sanktuarium'), label: 'Sanctuary', image: this.art('welcome') },
      ...(saint ? [{ title: saint.name, label: this.t('Featured Saint', 'Santo destacado', 'Polecany święty'), image: saint.imageUrl!, saint }] : []), ...this.actions()];
  });
  readonly shelves = computed(() => [{ title: this.t('Discover', 'Descubrir', 'Odkrywaj'), cards: [this.actions()[0], this.actions()[2], this.actions()[3]] },
    { title: this.t('Routines', 'Rutinas', 'Rytuały'), cards: [this.actions()[4], this.actions()[1]] }]);
  readonly sleepCatalogs = computed(() => [
    { kind: 'story', title: this.t('Sleep Stories', 'Historias para dormir', 'Opowieści na dobranoc'), label: this.t('Original devotional story', 'Relato devocional original', 'Oryginalna opowieść religijna'), items: this.stories() },
    { kind: 'scripture', title: this.t('Sleep Scripture', 'Escrituras para dormir', 'Pismo Święte na dobranoc'), label: this.t('Scripture reading', 'Lectura de la Biblia', 'Czytanie Pisma Świętego'), items: this.scripture() }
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
  refreshSaint(now = new Date()): void {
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
  openSlide(slide: Slide): void { if (Date.now() < this.suppressClickUntil) return; if (slide.saint) this.openSaint.emit(slide.saint); else if (slide.action) this.openAction(slide.action); }
  openAction(action: Action): void {
    switch (action) { case 'daily': this.openDaily.emit(); break; case 'patronage': this.openPatronage.emit(); break; case 'intentions': this.openIntentions.emit(); break; case 'rosary': this.openRosaries.emit(); break; case 'prayers': this.openPrayers.emit(); }
  }
  art(name: string): string { return `home-editorial/${name}.jpg`; }
  t(en: string, es: string, pl: string): string { return this.currentLanguage() === 'es' ? es : this.currentLanguage() === 'pl' ? pl : en; }
  ngOnDestroy(): void { this.stopSleepAudio(); window.removeEventListener('focus', this.resume); document.removeEventListener('visibilitychange', this.resume); clearInterval(this.timer); this.subscriptions.unsubscribe(); }
}
