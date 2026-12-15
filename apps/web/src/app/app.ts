import { AccountPromptPanelComponent } from './pages/account-prompt-panel.component';
import { EdgeBackDirective } from './core/navigation/edge-back.directive';
import { AnnouncementsPageComponent } from './pages/announcements-page.component';
import { AnnouncementInboxService } from './core/state/announcement-inbox.service';
import { RouterOutlet } from '@angular/router';
import { Component, Injector, effect, inject, signal, viewChild, ElementRef } from '@angular/core';
import { HomePageComponent } from './pages/home-page.component';
import { AppHeaderComponent } from './pages/app-header.component';
import { AppFooterComponent } from './pages/app-footer.component';
import { SaintsPageComponent } from './pages/saints-page.component';
import { NovenasPageComponent } from './pages/novenas-page.component';
import { PrayersPageComponent } from './pages/prayers-page.component';
import { MePageComponent } from './pages/me-page.component';
import { AuthPageComponent } from './pages/auth-page.component';
import { AboutPageComponent } from './pages/about-page.component';
import { ContentDetailModalComponent } from './pages/content-detail-modal.component';
import { LegalDocumentPageComponent } from './pages/legal-document-page.component';
import { TermSearchPageComponent } from './pages/term-search-page.component';
import { AppShellFacade } from './core/state/app-shell.facade';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [
    AccountPromptPanelComponent,
    EdgeBackDirective,
    RouterOutlet,
    HomePageComponent,
    AppHeaderComponent,
    AppFooterComponent,
    AnnouncementsPageComponent,
    SaintsPageComponent,
    NovenasPageComponent,
    PrayersPageComponent,
    AuthPageComponent,
    MePageComponent,
    AboutPageComponent,
    LegalDocumentPageComponent,
    ContentDetailModalComponent,
    TermSearchPageComponent,
  ],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  protected backOneScreen(): void {
    if (this.overlay() === 'settings' && this.settingsSection()) { this.settingsSection.set(null); return; }
    if (this.overlay()) { this.overlay.set(null); return; }
    if (this.facade.activeLegalDocument()) { this.facade.closeLegalDocument(); return; }
    if (['about','intentions','patronage','prayers','rosaries','auth'].includes(this.facade.currentTab())) this.facade.setTab('home');
  }
  protected settingsText(en: string, es: string, pl: string): string {
    return this.facade.language() === 'es' ? es : this.facade.language() === 'pl' ? pl : en;
  }
  protected settingsLabel(section: string): string {
    const labels: Record<string, string[]> = { Settings: ['Settings','Ajustes','Ustawienia'], Account: ['Account','Cuenta','Konto'], General: ['General','General','Ogólne'], Notifications: ['Notifications','Notificaciones','Powiadomienia'], 'Contact & Support': ['Contact & Support','Contacto y ayuda','Kontakt i pomoc'], Legal: ['Legal','Legal','Informacje prawne'] };
    const language=this.facade.language(); return labels[section]?.[language === 'es' ? 1 : language === 'pl' ? 2 : 0] || section;
  }
  protected settingsSection = signal<string | null>(null);
  protected overlay = signal<'settings' | 'announcements' | null>(
    typeof window !== 'undefined' && /^\/announcements(?:\/|$)/.test(window.location.pathname)
      ? 'announcements'
      : null,
  );
  protected requestedAnnouncement =
    typeof window !== 'undefined' ? window.location.pathname.split('/')[2] || '' : '';
  private hasAuthenticated = false;
  private readonly accountRequiredDialog = viewChild<ElementRef<HTMLDialogElement>>('accountRequiredDialog');
  constructor() {
    effect(() => {
      const dialog = this.accountRequiredDialog()?.nativeElement;
      if (dialog && !dialog.open && typeof dialog.showModal === 'function') dialog.showModal();
    });
    if (this.isAdmin) return;
    effect(() => {
      if (this.facade.isAuthenticated()) {
        this.hasAuthenticated = true;
      } else if (this.hasAuthenticated && this.overlay() === 'announcements') {
        this.requestedAnnouncement = '';
        this.overlay.set(null);
      }
    });
  }
  protected openAnnouncements(): void {
    if (!this.facade.isAuthenticated()) return;
    this.requestedAnnouncement = '';
    this.overlay.set('announcements');
  }
  protected get inbox() {
    return this.injector.get(AnnouncementInboxService);
  }
  protected readonly isAdmin =
    typeof window !== 'undefined' && /^\/admin\/?$/.test(window.location.pathname);
  private readonly injector = inject(Injector);
  protected get facade(): AppShellFacade {
    return this.injector.get(AppShellFacade);
  }
}
