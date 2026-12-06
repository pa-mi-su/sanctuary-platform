import { EdgeBackDirective } from '../core/navigation/edge-back.directive';
import { Component, ElementRef, inject, input, output } from '@angular/core';
import type { ProtectedAccountAction } from '../core/state/app-shell.facade';
import { NovenaDayDetail, NovenaDetail, PrayerDetail, SaintDetail } from '../core/api/sanctuary-api.service';

interface NovenaProgress {
  novenaId: string;
  startedAt: string;
  currentDay: number;
  completedDays: number[];
  status: 'active' | 'paused' | 'completed';
}

type AppLanguage = 'en' | 'es' | 'pl';

@Component({
  selector: 'app-content-detail-modal',
  standalone: true,
  imports: [EdgeBackDirective],
  styleUrl: './content-detail-modal.component.scss',
  template: `
    <div class="modal-backdrop" (click)="close.emit()"></div>
    <section appEdgeBack (edgeBack)="close.emit()" class="detail-modal glass-card" aria-label="Content detail" (wheel)="followAlong=false" (touchmove)="followAlong=false">
      <div class="about-header">
        <h2>
          @if (saintDetail()) {
            {{ saintDetail()!.name }}
          } @else if (prayerDetail()) {
            {{ prayerDetail()!.title }}
          } @else if (novenaDetail()) {
            {{ novenaDetail()!.title }}
          }
        </h2>
        <button class="close-button" type="button" (click)="close.emit()">×</button>
      </div>

      @if (saintDetail()) {
        <div class="detail-stack">
          <div class="detail-actions">
            <button class="favorite-button" [class.active]="isSaintFavorite()" type="button" (click)="requestProtectedAction('favorite-saint', toggleSaintFavorite)">
              {{ isSaintFavorite() ? t('Saved to Favorites', 'Guardado en favoritos', 'Zapisano w ulubionych') : t('Add to Favorites', 'Agregar a favoritos', 'Dodaj do ulubionych') }}
            </button>
          </div>
          <div class="detail-hero">
            <div class="detail-image" [style.background-image]="imageStyle(saintDetail()!.imageUrl)"></div>
            <div class="detail-meta">
              <span class="content-tag">{{ saintFeastDateLabel(saintDetail()!) }}</span>
              <span class="content-tag">{{ saintDetail()!.feastLabel }}</span>
            </div>
          </div>
          @if (saintDetail()!.patronages?.length) {
            <section class="detail-section">
              <h3>{{ t('Patronages', 'Patrocinios', 'Patronaty') }}</h3>
              @for (patronage of saintDetail()!.patronages; track patronage) {
                <div class="detail-list-row"><span>{{ patronage }}</span></div>
              }
            </section>
          }
          <section class="detail-section detail-info-card">
            <h3>{{ t('Summary', 'Resumen', 'Podsumowanie') }}</h3>
            <p>{{ saintDetail()!.summary }}</p>
          </section>
          <section class="detail-section detail-info-card">
            <h3>{{ t('Biography', 'Biografía', 'Biografia') }}</h3>
            <p>{{ saintDetail()!.biography }}</p>
          </section>
        </div>
      }

      @if (prayerDetail()) {
        <div class="detail-stack">
          <div class="detail-hero prayer-detail-hero">
            <div class="detail-image prayer-image" [style.background-image]="imageStyle(prayerDetail()!.imageUrl)"></div>
          </div>
          <section class="detail-section detail-info-card prayer-info-card">
            <h3>{{ prayerDetail()!.title }}</h3>
            <div class="detail-actions">
              <button class="favorite-button" [class.active]="isPrayerFavorite()" type="button" (click)="requestProtectedAction('favorite-prayer', togglePrayerFavorite)">
                {{ isPrayerFavorite() ? t('Saved to Favorites', 'Guardado en favoritos', 'Zapisano w ulubionych') : t('Add to Favorites', 'Agregar a favoritos', 'Dodaj do ulubionych') }}
              </button>
            </div>
            <div class="detail-meta prayer-info-meta">
              @if (prayerMeta(prayerDetail()!); as category) {
                <span class="content-tag">{{ category }}</span>
              }
            </div>
            @if (prayerDetail()!.note) {
              <p>{{ prayerDetail()!.note }}</p>
            }
          </section>
          <section class="detail-section detail-info-card">
            <h3>{{ t('Prayer','Oración','Modlitwa') }}</h3>
            @if (prayerDetail()!.narration?.language===currentLanguage() && prayerDetail()!.narration?.lines?.length) {
              @for (line of prayerDetail()!.narration!.lines; track $index) {
                <div [attr.data-rosary-cue]="line.cue" [class.spoken-line]="activeSource===prayerDetail()!.narration!.audioUrl && line.cue!==null && line.cue===activeIndex">
                  @if(line.title) { <h4>{{line.title}}</h4> }
                  @else { <p class="detail-copy">{{prayerDetail()!.body.slice(line.start,line.end).trim()}}</p> }
                </div>
              }
            } @else { @for (section of prayerDetail()!.readingSections; track section.start) {
              <details><summary>{{ section.title }}</summary>
                <p class="detail-copy">{{ prayerDetail()!.body.slice(section.start,section.end).trim() }}</p>
              </details>
            } @empty { <p class="detail-copy">{{ displayPrayerBody(prayerDetail()!) }}</p> } }
          </section>
          @if (prayerDetail()!.tags.length) {
            <section class="detail-chip-row">
              @for (tag of prayerDetail()!.tags; track tag) {
                <span class="content-tag">{{ tag }}</span>
              }
            </section>
          }
        </div>
      }

      @for (track of (prayerDetail()?.narration ? [prayerDetail()!.narration!] : []); track track.audioUrl) {
        @if (track.language === currentLanguage()) {
          <aside class="rosary-player">
            <strong>{{ t('Listen to the Rosary','Escuchar el rosario','Posłuchaj różańca') }}</strong>
            <audio #audio controls preload="none" [src]="track.audioUrl" (play)="advance(track,audio.currentTime)" (timeupdate)="(!audio.paused || audio.currentTime>0 || activeSource===track.audioUrl) && advance(track,audio.currentTime)" (ended)="activeIndex=-1;activeSource=''" (error)="audioError = track.audioUrl"></audio>
            @if (audioError === track.audioUrl) {
              <button type="button" (click)="audioError = ''; audio.load()">{{ t('Retry audio','Reintentar audio','Spróbuj ponownie') }}</button>
            }
            @if (track.cues.length) {
              <label><input type="checkbox" #follow (change)="followAlong = follow.checked;scrollToCue()" [checked]="followAlong">
                {{ t('Follow along','Seguir la oración','Śledź modlitwę') }}</label>
              @if (!track.lines?.length && followAlong && cueAt(track.cues,playhead); as cue) {
                <div class="cue"><strong>{{ cue.heading }} {{ cue.bead }}</strong><p>{{ cue.text }}</p></div>
              }
            }
          </aside>
        }
      }

      @if (novenaDetail()) {
        <div class="detail-stack">
          <div class="detail-actions">
            <button class="favorite-button" [class.active]="isNovenaFavorite()" type="button" (click)="requestProtectedAction('favorite-novena', toggleNovenaFavorite)">
              {{ isNovenaFavorite() ? t('Saved to Favorites', 'Guardado en favoritos', 'Zapisano w ulubionych') : t('Add to Favorites', 'Agregar a favoritos', 'Dodaj do ulubionych') }}
            </button>
            @if (!novenaProgress()) {
              <button class="primary-action" type="button" [disabled]="novenaSavePending()" (click)="requestProtectedAction('start-novena', startNovena)">{{ t('Start Novena', 'Comenzar novena', 'Rozpocznij nowennę') }}</button>
            } @else if (novenaProgress()!.status === 'active' || novenaProgress()!.status === 'paused' || novenaProgress()!.status === 'completed') {
              <button class="danger-action" type="button" [disabled]="novenaSavePending()" (click)="stopNovena.emit()">{{ t('Stop Novena', 'Detener novena', 'Zatrzymaj nowennę') }}</button>
            }
          </div>
          @if (novenaSaveError()) { <p role="alert">{{ t('We couldn’t save your progress. Please try again.', 'No pudimos guardar tu progreso. Inténtalo de nuevo.', 'Nie udało się zapisać postępu. Spróbuj ponownie.') }}</p> }
          <div class="detail-hero">
            <div class="detail-image" [style.background-image]="imageStyle(novenaDetail()!.imageUrl)"></div>
            <div class="detail-meta">
              <span class="content-tag">{{ novenaDayCountLabel(novenaDetail()!) }}</span>
              <p>{{ novenaDetail()!.description }}</p>
            </div>
          </div>
          @if (novenaDetail()!.intentions.length) {
            <section class="detail-section">
              <h3>Intentions</h3>
              @for (intention of novenaDetail()!.intentions; track intention) {
                <div class="detail-list-row"><span>{{ intention }}</span></div>
              }
            </section>
          }
          @if (novenaDetail()!.days.length) {
            @if (isAuthenticated()) {
              <section class="progress-card">
                <div>
                  <strong>{{ novenaProgressLabel(novenaDetail()!, novenaProgress()) }}</strong>
                  <span>{{ novenaProgress()?.status === 'completed' ? 'Completed' : novenaProgress() ? 'In progress' : 'Not started' }}</span>
                </div>
                <div class="progress-bar" role="progressbar" aria-label="Novena progress" aria-valuemin="0" aria-valuemax="100" [attr.aria-valuenow]="novenaProgressPercent(novenaDetail()!, novenaProgress())">
                  <span [style.width.%]="novenaProgressPercent(novenaDetail()!, novenaProgress())"></span>
                </div>
              </section>
            }
            <section class="detail-section">
              <h3>Days</h3>
              <div class="detail-chip-row">
                @for (day of novenaDetail()!.days; track day.dayNumber) {
                  <button
                    class="day-chip"
                    type="button"
                    [class.active-blue]="selectedNovenaDay()?.dayNumber === day.dayNumber"
                    [class.completed]="isDayCompleted(day.dayNumber)"
                    (click)="selectNovenaDay.emit(day.dayNumber)"
                  >
                    {{ isDayCompleted(day.dayNumber) ? '✓' : '' }} Day {{ day.dayNumber }}
                  </button>
                }
              </div>
            </section>
            @if (!isAuthenticated()) {
              <p class="complete-note">Log in or register to start this novena and track your progress.</p>
            }
            @if (selectedNovenaDay()) {
              <section class="detail-section">
                <h3>{{ selectedNovenaDay()!.title }}</h3>
                <p class="detail-copy">{{ selectedNovenaDay()!.body }}</p>
                @if (selectedNovenaDay()!.scripture) {
                  <p><strong>Scripture:</strong> {{ selectedNovenaDay()!.scripture }}</p>
                }
                @if (selectedNovenaDay()!.reflection) {
                  <p><strong>Reflection:</strong> {{ selectedNovenaDay()!.reflection }}</p>
                }
                @if (selectedNovenaDay()!.prayer) {
                  <p class="detail-copy"><strong>Prayer:</strong> {{ selectedNovenaDay()!.prayer }}</p>
                }
                @if (novenaProgress()?.status === 'active' && selectedNovenaDay()!.dayNumber === novenaProgress()!.currentDay && !isDayCompleted(selectedNovenaDay()!.dayNumber)) {
                  <button class="primary-action" type="button" [disabled]="novenaSavePending()" (click)="completeNovenaDay.emit()">
                    Mark Day {{ selectedNovenaDay()!.dayNumber }} Complete
                  </button>
                } @else if (novenaProgress()) {
                  <p class="complete-note">This day is complete.</p>
                } @else if (isAuthenticated()) {
                  <p class="complete-note">Start this novena to track daily progress.</p>
                }
              </section>
            }
          }
        </div>
      }
    </section>
  `,
})
export class ContentDetailModalComponent {
  readonly currentLanguage = input<AppLanguage>('en');
  readonly saintDetail = input<SaintDetail | null>(null);
  readonly prayerDetail = input<PrayerDetail | null>(null);
  readonly novenaDetail = input<NovenaDetail | null>(null);
  readonly selectedNovenaDay = input<NovenaDayDetail | null>(null);
  readonly novenaProgress = input<NovenaProgress | null>(null);
  readonly isAuthenticated = input<boolean>(false);
  readonly novenaSavePending = input(false);
  readonly novenaSaveError = input(false);
  readonly isSaintFavorite = input<boolean>(false);
  readonly isNovenaFavorite = input<boolean>(false);
  readonly isPrayerFavorite = input<boolean>(false);

  playhead = 0;
  followAlong = false;
  activeSource='';
  activeIndex=-1;
  private host=inject(ElementRef<HTMLElement>);
  scrollToCue() {
    if(this.followAlong && this.activeIndex>=0) this.host.nativeElement.querySelector('[data-rosary-cue="'+this.activeIndex+'"]')?.scrollIntoView?.({block:'nearest'});
  }
  advance(track:NonNullable<PrayerDetail['narration']>,seconds:number) {
    this.playhead=seconds;
    const index=track.cues.indexOf(this.cueAt(track.cues,seconds)!);
    if(index!==this.activeIndex || this.activeSource!==track.audioUrl) {
      if(this.activeSource!==track.audioUrl && track.lines?.length) this.followAlong=true;
      this.activeIndex=index;this.activeSource=track.audioUrl;this.scrollToCue();
    }
  }
  audioError = '';
  cueAt(cues: import('../core/api/sanctuary-api.service').RosaryNarration['cues'], seconds: number) {
    const at = seconds * 1000;
    for (let i=cues.length-1;i>=0;i--) if (cues[i].startMs <= at) return cues[i];
    return null;
  }
  readonly close = output<void>();
  readonly selectNovenaDay = output<number>();
  readonly startNovena = output<void>();
  readonly stopNovena = output<void>();
  readonly accountRequired = output<ProtectedAccountAction>();

  protected visibleCategory(category: string | null | undefined): string | null {
    if (!category) {
      return null;
    }

    const normalized = category.trim();
    if (!normalized || normalized.toLowerCase() === 'user_provided' || normalized.toLowerCase() === 'rosary') {
      return null;
    }

    return normalized;
  }

  protected prayerMeta(prayer: PrayerDetail): string | null {
    return this.visibleCategory(prayer.category);
  }

  protected displayPrayerBody(prayer: PrayerDetail): string {
    if (prayer.category.toLowerCase() !== 'rosary') {
      return prayer.body;
    }

    const heading = prayer.alternateTitle?.trim();
    if (!heading) {
      return prayer.body;
    }

    const normalized = prayer.body.replace(/\r\n/g, '\n').trimStart();
    const lines = normalized.split('\n');
    if (lines[0]?.trim() !== heading) {
      return prayer.body;
    }

    return lines.slice(1).join('\n').trimStart();
  }
  readonly completeNovenaDay = output<void>();
  readonly toggleSaintFavorite = output<void>();
  readonly toggleNovenaFavorite = output<void>();
  readonly togglePrayerFavorite = output<void>();

  protected requestProtectedAction(protectedAction: ProtectedAccountAction, action: { emit: () => void }): void {
    if (this.isAuthenticated()) {
      action.emit();
    } else {
      this.accountRequired.emit(protectedAction);
    }
  }

  protected imageStyle(imageUrl: string | null | undefined): string | null {
    if (!imageUrl) {
      return null;
    }

    return `linear-gradient(180deg, rgba(0, 0, 0, 0.12), rgba(0, 0, 0, 0.24)), url(${imageUrl})`;
  }

  protected novenaDayCountLabel(novena: NovenaDetail): string {
    return `${novena.days.length}-day novena`;
  }

  protected saintFeastDateLabel(saint: SaintDetail): string {
    const year = new Date().getFullYear();
    const date = new Date(year, saint.feastMonth - 1, saint.feastDay);

    const formatted = new Intl.DateTimeFormat(this.dateLocale(), {
      month: 'short',
      day: 'numeric',
    }).format(date);

    return `${this.t('Feast date', 'Fecha de fiesta', 'Data swieta')}: ${formatted}`;
  }

  protected isDayCompleted(dayNumber: number): boolean {
    return this.novenaProgress()?.completedDays.includes(dayNumber) ?? false;
  }

  protected novenaProgressPercent(novena: NovenaDetail, progress: NovenaProgress | null): number {
    if (novena.days.length === 0) {
      return 0;
    }

    return Math.min(100, Math.round((new Set(progress?.completedDays ?? []).size / novena.days.length) * 100));
  }

  protected novenaProgressLabel(novena: NovenaDetail, progress: NovenaProgress | null): string {
    return `${new Set(progress?.completedDays ?? []).size} of ${novena.days.length} days complete`;
  }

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

  private dateLocale(): string {
    switch (this.currentLanguage()) {
      case 'es':
        return 'es-ES';
      case 'pl':
        return 'pl-PL';
      default:
        return 'en-US';
    }
  }
}
