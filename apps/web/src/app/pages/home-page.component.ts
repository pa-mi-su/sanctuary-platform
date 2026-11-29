import { Component, input, output, signal, OnInit, OnDestroy } from '@angular/core';
type AppLanguage = 'en' | 'es' | 'pl';
type HomeFeature =
  | 'welcome'
  | 'learn'
  | 'daily'
  | 'prayers'
  | 'rosary'
  | 'patronage'
  | 'intentions';
@Component({
  selector: 'app-home-page',
  standalone: true,
  styleUrl: './home-page.component.scss',
  template: ` <div class="home-page">
    <section
      class="featured"
      aria-label="Featured in Sanctuary"
      aria-roledescription="carousel"
      (mouseenter)="hovered = true"
      (mouseleave)="hovered = false"
      (focusin)="focused = true"
      (focusout)="focused = false"
    >
      <div
        class="featured-stage"
        (pointerdown)="beginSwipe($event)"
        (pointerup)="endSwipe($event)"
        (pointercancel)="cancelSwipe()"
      >
        @for (key of [slides[page()]]; track key) {
          <img
            class="featured-image"
            [src]="art(key)"
            alt=""
            [attr.fetchpriority]="page() === 0 ? 'high' : 'auto'"
          />
          <div class="featured-shade"></div>
          <div class="featured-copy">
            <img class="brand-logo" src="brand-logo.png" alt="Sanctuary" />
            <p class="eyebrow">
              {{
                key === 'learn'
                  ? 'DISCOVER · PLAY · GROW'
                  : t('YOUR DAILY SANCTUARY', 'TU SANTUARIO DIARIO', 'TWOJE CODZIENNE SANKTUARIUM')
              }}
            </p>
            <h1>{{ title(key) }}</h1>
            <p>{{ subtitle(key) }}</p>
            @if (key !== 'welcome') {
              <button type="button" class="hero-open" (click)="open(key)">
                {{ key === 'learn' ? 'Explore learning' : t('Open', 'Abrir', 'Otwórz') }}
                <span aria-hidden="true">→</span>
              </button>
            }
          </div>
        }
      </div>
      <div class="carousel-controls">
        <button type="button" (click)="move(-1)" aria-label="Previous featured item">←</button>
        <div class="dots">
          @for (key of slides; track key; let index = $index) {
            <button
              type="button"
              [attr.aria-label]="title(key)"
              [attr.aria-current]="page() === index ? 'true' : null"
              (click)="select(index)"
            >
              <span [class.active]="page() === index"></span>
            </button>
          }
        </div>
        <button type="button" (click)="move(1)" aria-label="Next featured item">→</button>
        <button
          type="button"
          (click)="paused.set(!paused())"
          [attr.aria-label]="paused() ? 'Resume carousel' : 'Pause carousel'"
        >
          {{ paused() ? '▷' : 'Ⅱ' }}
        </button>
      </div>
    </section>
    <section class="shortcuts" aria-label="Quick paths">
      @for (key of quick; track key) {
        <button type="button" (click)="open(key)">
          <span aria-hidden="true">{{ symbol(key) }}</span
          ><strong>{{ title(key) }}</strong>
        </button>
      }
    </section>
    <figure class="daily-verse">
      <figcaption>MATTHEW 11:28</figcaption>
      <blockquote>
        {{
          t(
            '“Come unto me, all ye that labour and are heavy laden, and I will give you rest.”',
            '“Venid a mí todos los que estáis trabajados y cargados, y yo os haré descansar.”',
            '„Przyjdźcie do Mnie wszyscy, którzy utrudzeni i obciążeni jesteście, a Ja was pokrzepię.”'
          )
        }}
      </blockquote>
    </figure>
    <section class="daily-paths">
      <h2>{{ t('Daily prayer', 'Oración diaria', 'Codzienna modlitwa') }}</h2>
      <div class="prayer-list">
        @for (key of prayers; track key) {
          <button type="button" (click)="open(key)">
            <img [src]="art(key)" alt="" loading="lazy" /><span
              ><strong>{{ title(key) }}</strong
              ><span>{{ subtitle(key) }}</span></span
            ><span aria-hidden="true">›</span>
          </button>
        }
      </div>
    </section>
    <section class="guidance">
      <h2>
        {{
          t(
            'Find comfort and guidance',
            'Encuentra consuelo y guía',
            'Znajdź pocieszenie i wskazówki'
          )
        }}
      </h2>
      <div class="guidance-grid">
        @for (key of guidance; track key) {
          <button type="button" (click)="open(key)">
            <img [src]="art(key)" alt="" loading="lazy" /><strong>{{ title(key) }}</strong
            ><span>{{ subtitle(key) }}</span>
          </button>
        }
      </div>
      <button type="button" class="learning-feature" (click)="openLearn.emit()">
        <img src="learning/hero.jpg" alt="" loading="lazy" /><span class="learning-caption"
          ><span
            ><strong>Learn Your Faith</strong><span>Discover, play, and grow in faith.</span
            ><small>For Sanctuary members · English</small></span
          ><span class="learning-arrow" aria-hidden="true">↗</span></span
        >
      </button>
    </section>
  </div>`,
})
export class HomePageComponent implements OnInit, OnDestroy {
  readonly openLearn = output<void>();
  readonly openPrayers = output<void>();
  readonly openRosaries = output<void>();
  readonly openDaily = output<void>();
  readonly openIntentions = output<void>();
  readonly openPatronage = output<void>();
  readonly currentLanguage = input<AppLanguage>('en');
  readonly isEnglish = input(true);
  readonly slides: HomeFeature[] = [
    'welcome',
    'learn',
    'daily',
    'prayers',
    'rosary',
    'patronage',
    'intentions',
  ];
  readonly quick: HomeFeature[] = ['daily', 'prayers', 'patronage', 'intentions'];
  readonly prayers: HomeFeature[] = ['daily', 'prayers', 'rosary'];
  readonly guidance: HomeFeature[] = ['patronage', 'intentions'];
  readonly page = signal(0);
  readonly paused = signal(false);
  hovered = false;
  focused = false;
  private timer: ReturnType<typeof setInterval> | undefined;
  private motion: MediaQueryList | undefined;
  private start: { x: number; y: number } | null = null;
  ngOnInit() {
    this.motion =
      typeof window.matchMedia === 'function'
        ? window.matchMedia('(prefers-reduced-motion: reduce)')
        : undefined;
    this.timer = setInterval(() => {
      if (
        !this.paused() &&
        !this.hovered &&
        !this.focused &&
        !document.hidden &&
        !this.motion?.matches
      )
        this.page.update((p) => (p + 1) % this.slides.length);
    }, 7000);
  }
  ngOnDestroy() {
    if (this.timer) clearInterval(this.timer);
  }
  select(index: number) {
    this.page.set((index + this.slides.length) % this.slides.length);
  }
  move(delta: number) {
    this.select(this.page() + delta);
  }
  beginSwipe(event: PointerEvent) {
    if ((event.target as HTMLElement)?.closest('button,a')) return;
    this.start = { x: event.clientX, y: event.clientY };
  }
  endSwipe(event: PointerEvent) {
    if (!this.start) return;
    const x = event.clientX - this.start.x,
      y = event.clientY - this.start.y;
    this.start = null;
    if (Math.abs(x) > 50 && Math.abs(x) > Math.abs(y) * 1.5) this.move(x < 0 ? 1 : -1);
  }
  cancelSwipe() {
    this.start = null;
  }
  open(key: HomeFeature) {
    switch (key) {
      case 'learn':
        this.openLearn.emit();
        break;
      case 'daily':
        this.openDaily.emit();
        break;
      case 'prayers':
        this.openPrayers.emit();
        break;
      case 'rosary':
        this.openRosaries.emit();
        break;
      case 'patronage':
        this.openPatronage.emit();
        break;
      case 'intentions':
        this.openIntentions.emit();
        break;
    }
  }
  art(key: HomeFeature) {
    return key === 'learn'
      ? 'learning/hero.jpg'
      : key === 'rosary'
        ? 'home-editorial/rosary.jpg'
        : key === 'welcome' || key === 'patronage'
          ? 'home-editorial/welcome.jpg'
          : 'home-editorial/scripture.jpg';
  }
  symbol(key: HomeFeature) {
    return key === 'daily' ? '☼' : key === 'prayers' ? '✦' : key === 'patronage' ? '♧' : '♡';
  }
  title(key: HomeFeature) {
    switch (key) {
      case 'welcome':
        return this.t(
          'Welcome to your sanctuary',
          'Bienvenido a tu santuario',
          'Witamy w twoim sanktuarium',
        );
      case 'learn':
        return 'Learn Your Faith';
      case 'daily':
        return this.t('Daily Readings', 'Lecturas diarias', 'Czytania dzienne');
      case 'prayers':
        return this.t('Prayers', 'Oraciones', 'Modlitwy');
      case 'rosary':
        return this.t('Rosary', 'Rosario', 'Różaniec');
      case 'patronage':
        return this.t('Patronage', 'Patrocinios', 'Patronaty');
      case 'intentions':
        return this.t('Intentions', 'Intenciones', 'Intencje');
    }
  }
  subtitle(key: HomeFeature) {
    switch (key) {
      case 'welcome':
        return this.t(
          'A little space for prayer, peace, and discovery.',
          'Un espacio para la oración, la paz y el descubrimiento.',
          'Miejsce na modlitwę, pokój i odkrywanie.',
        );
      case 'learn':
        return 'A little discovery, every day · English';
      case 'daily':
        return this.t('Readings and seasons', 'Lecturas y tiempos', 'Czytania i okresy');
      case 'prayers':
        return this.t('Daily essentials', 'Esenciales diarios', 'Codzienne podstawy');
      case 'rosary':
        return this.t('Mysteries by day', 'Misterios por día', 'Tajemnice na każdy dzień');
      case 'patronage':
        return this.t('Search saint patrons', 'Busca santos patronos', 'Szukaj świętych patronów');
      case 'intentions':
        return this.t('Search by need', 'Buscar por necesidad', 'Szukaj według potrzeby');
    }
  }
  protected t(en: string, es: string, pl: string) {
    return this.currentLanguage() === 'es' ? es : this.currentLanguage() === 'pl' ? pl : en;
  }
}
