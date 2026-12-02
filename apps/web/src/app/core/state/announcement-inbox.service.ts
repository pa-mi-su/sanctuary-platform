import { Injectable, inject, signal, computed, effect, DestroyRef } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom, timeout } from 'rxjs';
import { SANCTUARY_API_BASE_URL } from '../api/sanctuary-api.config';
import { SanctuaryAuthService } from '../auth/sanctuary-auth.service';
export interface Announcement {
  id: string;
  title: string;
  body: string;
  destination: string;
  published_at: number;
}
interface InboxState {
  readIds: string[];
  clearedIds: string[];
  clearedBefore: number;
}
const empty = (): InboxState => ({ readIds: [], clearedIds: [], clearedBefore: 0 });
@Injectable({ providedIn: 'root' })
export class AnnouncementInboxService {
  private http = inject(HttpClient);
  private base = inject(SANCTUARY_API_BASE_URL);
  private auth = inject(SanctuaryAuthService);
  items = signal<Announcement[]>([]);
  state = signal<InboxState>(empty());
  busy = signal(false);
  error = signal('');
  more = signal(false);
  undo = signal<string | null>(null);
  private page = 0;
  private generation = 0;
  private key = 'sanctuary-announcements-guest:' + this.base;
  private baselineKey = this.key + ':installation-before';
  private displayState(state: InboxState): InboxState {
    return { ...state, clearedBefore: Math.max(state.clearedBefore, Number(localStorage.getItem(this.baselineKey)) || 0) };
  }
  visible = computed(() =>
    this.items().filter(
      (x) => !this.state().clearedIds.includes(x.id) && x.published_at > this.state().clearedBefore,
    ),
  );
  unread = computed(() => this.visible().some((x) => !this.state().readIds.includes(x.id)));
  constructor() {
    effect(() => { void this.load(); });
    const refresh = () => {
      if (!document.hidden && !this.busy()) void this.load();
    };
    window.addEventListener('focus', refresh);
    inject(DestroyRef).onDestroy(() => window.removeEventListener('focus', refresh));
  }

  // Existing web installations can still import receipts created before sign-in was required.
  private readLegacyState(key: string): InboxState | null {
    try {
      const value = JSON.parse(localStorage.getItem(key) || 'null');
      if (value && Array.isArray(value.readIds) && Array.isArray(value.clearedIds) &&
          value.readIds.every((id: unknown) => typeof id === 'string') &&
          value.clearedIds.every((id: unknown) => typeof id === 'string') &&
          Number.isFinite(value.clearedBefore)) return value;
    } catch {}
    return null;
  }

  private request<T>(method: string, path: string, body?: unknown) {
    return firstValueFrom(
      this.http
        .request<T>(method, this.base + path, { body, withCredentials: true })
        .pipe(timeout(15000)),
    );
  }
  async load(next = false) {
    const account = this.auth.state();
    const generation = ++this.generation;
    if (account.status !== 'authenticated') {
      this.items.set([]);
      this.state.set(empty());
      this.more.set(false);
      this.busy.set(false);
      this.error.set('');
      this.undo.set(null);
      this.page = 0;
      return;
    }
    const isCurrent = () => generation === this.generation &&
      this.auth.state().status === 'authenticated' && this.auth.state().email === account.email;
    this.busy.set(true);
    this.error.set('');
    try {
      if (!next) {
        this.items.set([]);
        this.state.set(empty());
        this.page = 0;
        this.more.set(false);
        this.undo.set(null);
        const pendingKey = this.key + ':pending:' + account.email;
        let guest: InboxState | null = null;
        try {
          const fresh = this.readLegacyState(this.key);
          const prior = this.readLegacyState(pendingKey);
          guest = fresh
            ? {
                readIds: [...new Set([...(prior?.readIds || []), ...fresh.readIds])],
                clearedIds: [...new Set([...(prior?.clearedIds || []), ...fresh.clearedIds])],
                clearedBefore: Math.max(prior?.clearedBefore || 0, fresh.clearedBefore),
              }
            : prior;
          if (guest) localStorage.setItem(pendingKey, JSON.stringify(guest));
          localStorage.removeItem(this.key);
        } catch {}
        const hasGuest =
          guest && (guest.readIds?.length || guest.clearedIds?.length || guest.clearedBefore > 0);
        const loaded = hasGuest
          ? await this.request<InboxState>('POST', '/me/announcements/guest', guest)
          : await this.request<InboxState>('GET', '/me/announcements');
        if (isCurrent() && hasGuest) localStorage.removeItem(pendingKey);
        if (!isCurrent()) return;
        this.state.set(this.displayState(loaded));
      }
      const page = next ? this.page + 1 : 0;
      const feed = await this.request<{ items: Announcement[]; hasMore: boolean }>(
        'GET',
        '/announcements?page=' + page,
      );
      if (!isCurrent()) return;
      this.items.set(
        next
          ? [
              ...this.items(),
              ...feed.items.filter((row) => !this.items().some((x) => x.id === row.id)),
            ]
          : feed.items,
      );
      this.page = page;
      this.more.set(feed.hasMore);
    } catch {
      if (isCurrent())
        this.error.set('Could not load announcements. Please try again.');
    } finally {
      if (isCurrent()) this.busy.set(false);
    }
  }
  async openRequested(id: string) {
    if (this.auth.state().status !== 'authenticated' || !/^[0-9a-f-]{36}$/i.test(id)) return;
    const generation = this.generation;
    try {
      if (!this.items().some((row) => row.id === id)) {
        const row = await this.request<Announcement>('GET', '/announcements/' + id);
        if (generation !== this.generation) return;
        this.items.set([row, ...this.items()]);
      }
      if (generation === this.generation) await this.change('read', id);
    } catch {
      if (generation === this.generation && this.auth.state().status === 'authenticated')
        this.error.set('This announcement is no longer available.');
    }
  }
  latest() {
    return this.items().reduce<Announcement | undefined>(
      (latest, row) => (!latest || row.published_at > latest.published_at ? row : latest),
      undefined,
    );
  }
  async change(action: string, id?: string, through?: Announcement, ids?: string[]) {
    if (this.busy() || this.auth.state().status !== 'authenticated') return;
    const generation = this.generation;
    this.busy.set(true);
    this.error.set('');
    try {
      const state = await this.request<InboxState>('POST', '/me/announcements', {
        action,
        ids: ids ?? (id ? [id] : []),
        throughId: action === 'clearAll' ? (through ?? this.latest())?.id : null,
      });
      if (generation !== this.generation) return;
      this.state.set(this.displayState(state));
      this.undo.set(action === 'clear' ? id || null : null);
    } catch {
      if (generation === this.generation)
        this.error.set('Could not update your inbox. Please try again.');
    } finally {
      if (generation === this.generation) this.busy.set(false);
    }
  }
}
