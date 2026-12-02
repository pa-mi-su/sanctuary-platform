import { Component, ElementRef, inject, input, output, viewChild } from '@angular/core';

type AppTab =
  | 'home'
  | 'novenas'
  | 'intentions'
  | 'patronage'
  | 'saints'
  | 'prayers'
  | 'rosaries'
  | 'about'
  | 'auth'
  | 'me';
type AppLanguage = 'en' | 'es' | 'pl';

@Component({
  selector: 'app-header',
  standalone: true,
  styleUrl: './app-header.component.scss',
  host: { '(document:click)': 'closeMenuOutside($event)' },
  template: `
    <nav class="primary-nav" aria-label="Primary">
      <div class="primary-nav__tabs">
        <button
          class="tab"
          [attr.aria-current]="currentTab() === 'home' ? 'page' : null"
          type="button"
          (click)="navigate.emit('home')"
        >
          <span class="tab-icon" aria-hidden="true">⌂</span>
          <span>{{ t('Home', 'Inicio', 'Start') }}</span>
        </button>
        <button
          class="tab"
          [attr.aria-current]="currentTab() === 'novenas' ? 'page' : null"
          type="button"
          (click)="navigate.emit('novenas')"
        >
          <span class="tab-icon" aria-hidden="true">☰</span>
          <span>{{ t('Novenas', 'Novenas', 'Nowenny') }}</span>
        </button>
        <button
          class="tab"
          [attr.aria-current]="currentTab() === 'saints' ? 'page' : null"
          type="button"
          (click)="navigate.emit('saints')"
        >
          <span class="tab-icon" aria-hidden="true">♁</span>
          <span>{{ t('Saints', 'Santos', 'Święci') }}</span>
        </button>
        <button
          class="tab"
          [attr.aria-current]="currentTab() === (isAuthenticated() ? 'me' : 'auth') ? 'page' : null"
          type="button"
          (click)="navigate.emit(isAuthenticated() ? 'me' : 'auth')"
        >
          <span class="tab-icon" aria-hidden="true">{{ isAuthenticated() ? '●' : '◉' }}</span>
          @if (isAuthenticated()) {
            <span class="tab-label">{{ t('Me', 'Yo', 'Ja') }}</span>
          } @else {
            <span class="tab-label tab-label--desktop">
              {{ t('Login / Register', 'Entrar / Registro', 'Login / Rejestracja') }}
            </span>
            <span class="tab-label tab-label--mobile">
              {{ t('Login', 'Entrar', 'Login') }}
            </span>
          }
        </button>
      </div>

      <div
        class="primary-nav__actions"
      >
        <details #menu (keydown.escape)="menu.open = false; menu.querySelector('summary')?.focus()">
          <summary>
            <span aria-hidden="true">☰</span>
            <span>{{ t('Menu', 'Menú', 'Menu') }}</span>
            @if (isAuthenticated() && unread()) { <span class="unread-dot" aria-hidden="true"></span> }
          </summary>
          <div class="nav-popover">
            @if (isAuthenticated()) {
              <button type="button" (click)="menu.open = false; openInbox.emit()">
                {{ t('Announcements', 'Anuncios', 'Ogłoszenia') }} {{ unread() ? '●' : '' }}
              </button>
            }
            <button type="button" (click)="menu.open = false; openSettings.emit()">
              {{ t('Settings', 'Ajustes', 'Ustawienia') }}
            </button>
            <button type="button" (click)="menu.open = false; navigate.emit('about')">
              {{ t('About & Help', 'Acerca de y ayuda', 'O aplikacji i pomoc') }}
            </button>
          </div>
        </details>
      </div>
    </nav>
  `,
})
export class AppHeaderComponent {
  private readonly hostElement = inject(ElementRef<HTMLElement>);
  private readonly menu = viewChild<ElementRef<HTMLDetailsElement>>('menu');
  protected closeMenuOutside(event: MouseEvent): void {
    const menu = this.menu()?.nativeElement;
    if (menu?.open && !this.hostElement.nativeElement.contains(event.target as Node)) menu.open = false;
  }

  readonly openSettings = output<void>();
  readonly openInbox = output<void>();
  readonly unread = input(false);
  readonly currentTab = input<AppTab>('home');
  readonly isEnglish = input<boolean>(true);
  readonly currentLanguage = input<AppLanguage>('en');
  readonly isAuthenticated = input<boolean>(false);

  readonly navigate = output<AppTab>();
  readonly selectLanguage = output<AppLanguage>();
  readonly logout = output<void>();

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
