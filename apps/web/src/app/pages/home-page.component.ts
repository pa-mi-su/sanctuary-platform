import { Component, input, output } from '@angular/core';
type AppLanguage = 'en' | 'es' | 'pl';

@Component({
  selector: 'app-home-page',
  standalone: true,
  styleUrl: './home-page.component.scss',
  template: `
    <div class="home-page">
      <section class="hero glass-card">
        <div class="hero-stack">
          <p class="eyebrow">
            {{ t('#1 Catholic prayer companion', '#1 Compañero católico de oración', '#1 Katolicki towarzysz modlitwy') }}
          </p>

          <div class="logo-wrap">
            <img class="logo-image" src="brand-logo.png" alt="Sanctuary logo" />
          </div>

          <h1>{{ t('Welcome to your sanctuary', 'Bienvenido a tu santuario', 'Witamy w twoim sanktuarium') }}</h1>
          <p class="hero-question">{{ t('Find daily readings, pray the Rosary, or search saints, novenas, prayers, and intentions from the paths below.', 'Encuentra las lecturas diarias, reza el Rosario o busca santos, novenas, oraciones e intenciones desde las opciones de abajo.', 'Znajdź czytania dnia, odmów Różaniec albo wyszukaj świętych, nowenny, modlitwy i intencje w opcjach poniżej.') }}</p>
          <p class="hero-copy-text">
            {{ t('Explore saint feast days and your novena schedule using the tabs.', 'Explora las fiestas de santos y el calendario de novenas usando las pestañas.', 'Użyj kart, aby przeglądać dni wspomnień świętych i harmonogram nowenn.') }}
          </p>
        </div>
      </section>

      <section class="quick-links">
        <button class="nav-card action-card learning-card" type="button" (click)="openLearn.emit()"><div class="nav-card__content"><span class="nav-icon">✦</span><div class="nav-text"><strong>Learn Your Faith</strong><span>Lessons, flashcards &amp; daily challenges · English</span></div></div><span class="nav-arrow">↗</span></button>
        <button class="nav-card action-card daily-card" type="button" (click)="openDaily.emit()">
          <span class="card-illustration" aria-hidden="true">
            <img src="home-cards/daily-readings.svg" alt="" />
          </span>
          <div class="nav-card__content">
            <span class="nav-icon daily">☼</span>
            <div class="nav-text">
              <strong>{{ t('Daily Readings', 'Lecturas diarias', 'Czytania dzienne') }}</strong>
              <span>{{ t('Readings and seasons', 'Lecturas y tiempos', 'Czytania i okresy') }}</span>
            </div>
          </div>
          <span class="nav-arrow">↗</span>
        </button>

        <button class="nav-card action-card prayers-card" type="button" (click)="openPrayers.emit()">
          <span class="card-illustration" aria-hidden="true">
            <img src="home-cards/prayers.svg" alt="" />
          </span>
          <div class="nav-card__content">
            <span class="nav-icon prayers">🕯</span>
            <div class="nav-text">
              <strong>{{ t('Prayers', 'Oraciones', 'Modlitwy') }}</strong>
              <span>{{ t('Daily essentials', 'Esenciales diarios', 'Codzienne podstawy') }}</span>
            </div>
          </div>
          <span class="nav-arrow">↗</span>
        </button>

        <button class="nav-card action-card saints-card" type="button" (click)="openPatronage.emit()">
          <span class="card-illustration" aria-hidden="true">
            <img src="home-cards/saints.svg" alt="" />
          </span>
          <div class="nav-card__content">
            <span class="nav-icon saints">♔</span>
            <div class="nav-text">
              <strong>{{ t('Patronage', 'Patrocinios', 'Patronaty') }}</strong>
              <span>{{ t('Find saints by patronage', 'Busca santos por patronazgo', 'Znajdź świętych według patronatu') }}</span>
            </div>
          </div>
          <span class="nav-arrow">↗</span>
        </button>

        <button class="nav-card action-card intentions-card" type="button" (click)="openIntentions.emit()">
          <span class="card-illustration" aria-hidden="true">
            <img src="home-cards/intentions.svg" alt="" />
          </span>
          <div class="nav-card__content">
            <span class="nav-icon intentions">♥</span>
            <div class="nav-text">
              <strong>{{ t('Intentions', 'Intenciones', 'Intencje') }}</strong>
              <span>{{ t('Search by need', 'Buscar por necesidad', 'Szukaj według potrzeby') }}</span>
            </div>
          </div>
          <span class="nav-arrow">↗</span>
        </button>

        <button class="nav-card action-card rosary-card" type="button" (click)="openRosaries.emit()">
          <span class="card-illustration" aria-hidden="true">
            <img src="home-cards/rosary.svg" alt="" />
          </span>
          <div class="nav-card__content">
            <span class="nav-icon rosary">◌</span>
            <div class="nav-text">
              <strong>{{ t('Rosary', 'Rosario', 'Różaniec') }}</strong>
              <span>{{ t('Mysteries by day', 'Misterios por día', 'Tajemnice na każdy dzień') }}</span>
            </div>
          </div>
          <span class="nav-arrow">↗</span>
        </button>
      </section>
    </div>
  `,
})
export class HomePageComponent {
  readonly openLearn = output<void>();
  readonly isEnglish = input<boolean>(true);
  readonly currentLanguage = input<AppLanguage>('en');

  readonly openPrayers = output<void>();
  readonly openRosaries = output<void>();
  readonly openDaily = output<void>();
  readonly openIntentions = output<void>();
  readonly openPatronage = output<void>();

  protected t(english: string, spanish: string, polish: string): string {
    switch (this.currentLanguage()) {
      case 'es':
        return spanish;
      case 'pl':
        return polish;
      default:
        return english;
    }
  }
}
