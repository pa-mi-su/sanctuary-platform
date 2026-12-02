import { Component, OnInit, OnDestroy, inject, output, ChangeDetectorRef } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { HttpBackend, HttpClient, HttpErrorResponse } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
type Row = Record<string, any>;
@Component({
  selector: 'app-admin-releases',
  standalone: true,
  imports: [FormsModule, DatePipe],
  template: `
    <header>
      <p class="eyebrow">CONTENT RELEASES</p>
      <h1>Move your library with confidence.</h1>
      <p>Move Sleep Stories and Scripture with their covers, transcripts, and recordings.</p>
      <p class="destination">
        Current API: <strong>{{ origin }}</strong>
      </p>
    </header>
    @if (message) {
      <p role="status" [class.error]="error">{{ message }}</p>
    }
    <div class="steps">
      <section>
        <h2>1. Export from the source</h2>
        <p>
          Choose the recordings to include. Download the ZIP, then open the destination Admin and
          upload it there.
        </p>
        <label
          >Release name<input
            [(ngModel)]="name"
            maxlength="120"
            placeholder="Sleep library · December"
            [disabled]="busy"
        /></label>
        <div class="toolbar">
          <button (click)="selectAll()" [disabled]="busy">
            {{
              selected.length && selected.length === library.length ? 'Deselect all' : 'Select all'
            }}</button
          ><span>{{ selected.length }} selected</span>
        </div>
        <div class="library">
          @for (row of library; track row['id']) {
            <label class="recording"
              ><input
                type="checkbox"
                [checked]="selected.includes(row['id'])"
                (change)="toggle(row['id'])"
                [disabled]="busy"
              />
              <span
                ><strong>{{ row['title'] }}</strong
                ><small
                  >{{ row['kind'] === 'scripture' ? 'Scripture' : 'Story' }} · {{ row['status'] }} ·
                  {{ row['has_audio'] ? 'Recording included' : 'Audio pending' }}</small
                ></span
              ></label
            >
          }
        </div>
        <button
          class="primary"
          [disabled]="busy || !selected.length || !name.trim()"
          (click)="download()"
        >
          Download release ZIP
        </button>
      </section>
      <section>
        <h2>2. Review in the destination</h2>
        <p>
          Upload a Sanctuary release ZIP here. Review every change before applying. New entries
          arrive as drafts; existing availability stays unchanged.
        </p>
        <label class="upload"
          >Choose release ZIP<input
            type="file"
            accept=".zip,application/zip"
            (change)="upload($event)"
            [disabled]="busy"
        /></label>
        <p class="hint">
          Up to 512 MB per release. Use smaller groups for larger libraries. Packages contain
          private audio: keep them secure.
        </p>
        <p>
          Only sleep content and linked media are transferred. Accounts, favorites, progress, and
          reminders stay in their own environment.
        </p>
      </section>
    </div>
    @if (review) {
      <section class="review" aria-label="Release review">
        <h2>{{ review['name'] }}</h2>
        <p>
          {{ review['items'].length }} entries · {{ review['mediaCount'] }} media files ·
          {{ review['state'] }}
        </p>
        @for (item of review['items']; track item['id']) {
          <details>
            <summary>
              <strong>{{ item['title'] }}</strong
              ><span
                >{{ item['action'] }} · {{ item['targetStatus'] }} ·
                {{ item['hasAudio'] ? 'Audio included' : 'No audio' }}</span
              >
            </summary>
            <p class="hint">
              ID: {{ item['id'] }} · Source availability: {{ item['sourceStatus'] }}
            </p>
            @for (change of item['changes']; track change['field']) {
              <div class="change">
                <h3>{{ fieldName(change['field']) }}</h3>
                <div class="comparison">
                  <div>
                    <small>Before</small>
                    <pre>{{ change['before'] || 'Empty' }}</pre>
                  </div>
                  <div>
                    <small>After</small>
                    <pre>{{ change['after'] || 'Empty' }}</pre>
                  </div>
                </div>
              </div>
            } @empty {
              <p>No field changes.</p>
            }
          </details>
        }
        @if (review['state'] === 'preview' || review['state'] === 'applied') {
          <label
            >Reason<textarea [(ngModel)]="reason" maxlength="1000" [disabled]="busy"></textarea>
          </label>
          <label class="confirmation"
            ><input type="checkbox" [(ngModel)]="confirmed" [disabled]="busy" />{{
              review['state'] === 'preview'
                ? 'I reviewed these changes for the current destination, including any replaced recordings.'
                : 'Restore the prior content. Newly created entries will be archived. Later edits will block rollback.'
            }}</label
          >
          <button
            class="primary"
            [disabled]="busy || !confirmed || reason.trim().length < 3"
            (click)="act()"
          >
            {{ review['state'] === 'preview' ? 'Apply reviewed release' : 'Roll back release' }}
          </button>
        }
        @if (review['state'] === 'preview') {
          <button [disabled]="busy" (click)="discardPreview()">Discard preview</button>
          <p class="hint">Removes this staged upload without changing the library.</p>
        }
      </section>
    }
    <section>
      <h2>Release history</h2>
      <p>
        Reopen a preview or roll back an applied release. Rollback preserves later edits by stopping
        if content has changed.
      </p>
      @for (row of releases; track row['id']) {
        <button class="history" (click)="open(row['id'])" [disabled]="busy">
          <strong>{{ row['name'] }}</strong
          ><span
            >{{ row['entries'] }} entries · {{ row['state'] }} ·
            {{ row['created_at'] | date: 'medium' }}</span
          ><span>Review →</span>
        </button>
      } @empty {
        <p>No release packages uploaded here yet.</p>
      }
    </section>
    @if (busy) {
      <p role="status">{{ progress }}</p>
    }
  `,
  styles: [
    `
      :host {
        display: block;
        color: #edf6f7;
        font:
          16px/1.55 system-ui,
          sans-serif;
      }
      * {
        box-sizing: border-box;
      }
      h1 {
        font-size: clamp(28px, 3vw, 38px);
        line-height: 1.2;
        margin: 0 0 16px;
      }
      h2 {
        font-size: 21px;
        margin-top: 0;
      }
      h3 {
        font-size: 16px;
      }
      p,
      small {
        color: #b8d0da;
      }
      .eyebrow {
        font-size: 12px;
        letter-spacing: 2px;
        font-weight: 700;
        color: #9ad1df;
      }
      .destination {
        font-size: 14px;
        overflow-wrap: anywhere;
      }
      .steps {
        display: grid;
        grid-template-columns: 1fr 1fr;
        gap: 36px;
      }
      section {
        padding: 24px 0;
        border-bottom: 1px solid #ffffff20;
      }
      label {
        display: block;
      }
      input:not([type='checkbox']),
      textarea {
        display: block;
        width: 100%;
        margin: 8px 0 18px;
        background: #113547;
        color: #edf6f7;
        border: 1px solid #6b92a3;
        border-radius: 8px;
        padding: 12px;
        font: inherit;
      }
      input[type='checkbox'] {
        width: 20px;
        height: 20px;
        accent-color: #eed18a;
        flex-shrink: 0;
      }
      .recording,
      .confirmation {
        display: flex;
        gap: 12px;
        align-items: flex-start;
        padding: 12px 0;
      }
      .recording small {
        display: block;
      }
      .library {
        max-height: 360px;
        overflow: auto;
        margin: 12px 0 24px;
      }
      .toolbar {
        display: flex;
        align-items: center;
        gap: 16px;
      }
      button {
        font: inherit;
        cursor: pointer;
        min-height: 44px;
        padding: 10px 16px;
        color: #edf6f7;
        background: #ffffff08;
        border: 1px solid #7293a2;
        border-radius: 8px;
      }
      .primary {
        background: #efd28d;
        color: #173a49;
        font-weight: 700;
      }
      button:disabled {
        opacity: 0.5;
        cursor: default;
      }
      button:focus-visible,
      input:focus-visible,
      textarea:focus-visible,
      summary:focus-visible {
        outline: 2px solid #efd28d;
        outline-offset: 4px;
      }
      .hint {
        font-size: 14px;
      }
      .error {
        color: #ffb8b8;
      }
      .history {
        display: flex;
        text-align: left;
        gap: 16px;
        align-items: center;
        flex-wrap: wrap;
        width: 100%;
        border: 0;
        border-radius: 0;
        border-bottom: 1px solid #ffffff20;
        padding: 20px 0;
      }
      .history strong {
        flex: 1;
      }
      .history span {
        color: #b8d0da;
      }
      details {
        padding: 18px 0;
        border-bottom: 1px solid #ffffff20;
      }
      summary {
        cursor: pointer;
      }
      summary span {
        display: block;
        color: #b8d0da;
      }
      .comparison {
        display: grid;
        grid-template-columns: 1fr 1fr;
        gap: 20px;
      }
      pre {
        font: 14px/1.6 system-ui;
        white-space: pre-wrap;
        overflow-wrap: anywhere;
        max-height: 250px;
        overflow: auto;
        background: #0002;
        padding: 12px;
      }
      .review {
        margin: 24px 0;
      }
      .confirmation {
        margin: 16px 0;
      }
      @media (max-width: 850px) {
        .steps,
        .comparison {
          grid-template-columns: 1fr;
        }
        .history {
          align-items: flex-start;
          flex-direction: column;
          gap: 4px;
        }
      }
    `,
  ],
})
export class AdminReleasesComponent implements OnInit, OnDestroy {
  readonly sessionExpired = output<void>();
  readonly origin = inject(SANCTUARY_API_BASE_URL);
  private readonly changeDetector = inject(ChangeDetectorRef);
  private http = new HttpClient(inject(HttpBackend));
  private headers = { 'X-Sanctuary-Admin': '1', 'X-Sanctuary-Admin-Client': 'cookie-v2' };
  library: Row[] = [];
  releases: Row[] = [];
  selected: string[] = [];
  review: Row | null = null;
  name = '';
  reason = '';
  confirmed = false;
  busy = false;
  progress = '';
  message = '';
  error = false;
  private alive = true;
  ngOnInit() {
    void this.run('Loading releases…', () => this.load());
  }
  ngOnDestroy() {
    this.alive = false;
    this.library = [];
    this.releases = [];
    this.review = null;
  }
  private request<T = any>(method: string, path: string, body?: unknown) {
    return firstValueFrom(
      this.http.request<T>(method, this.origin + '/admin-api/releases' + path, {
        body,
        headers: this.headers,
        withCredentials: true,
      }),
    );
  }
  private async load() {
    const [library, releases] = await Promise.all([
      this.request('GET', '/library'),
      this.request('GET', ''),
    ]);
    if (this.alive) {
      this.library = library.items;
      this.releases = releases.items;
    }
  }
  private async run(progress: string, task: () => Promise<void>) {
    if (this.busy) return;
    this.busy = true;
    this.progress = progress;
    this.message = '';
    this.error = false;
    try {
      await task();
    } catch (e) {
      if (this.alive) {
        if (e instanceof HttpErrorResponse && e.status === 401) this.sessionExpired.emit();
        this.error = true;
        this.message =
          e instanceof HttpErrorResponse
            ? e.status === 401
              ? 'Session expired. Sign in again before continuing.'
              : e.error?.message ||
                e.error?.detail ||
                'Could not complete the release. Refresh and try again.'
            : 'Could not complete the release.';
      }
    } finally {
      this.busy = false;
      if (this.alive) this.changeDetector.markForCheck();
    }
  }
  selectAll() {
    this.selected =
      this.selected.length === this.library.length ? [] : this.library.map((r) => r['id']);
  }
  toggle(id: string) {
    this.selected = this.selected.includes(id)
      ? this.selected.filter((x) => x !== id)
      : [...this.selected, id];
  }
  async download() {
    await this.run('Building release package…', async () => {
      const blob = await firstValueFrom(
        this.http.post(
          this.origin + '/admin-api/releases/export',
          { ids: this.selected, name: this.name },
          { headers: this.headers, withCredentials: true, responseType: 'blob' },
        ),
      );
      if (!this.alive) return;
      const url = URL.createObjectURL(blob),
        a = document.createElement('a');
      a.href = url;
      a.download = 'sanctuary-content-release.zip';
      a.click();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
      this.message = 'Downloaded. Open the destination Admin and upload this package to review it.';
    });
  }
  async upload(event: Event) {
    const input = event.target as HTMLInputElement,
      file = input.files?.[0];
    if (!file) return;
    if (file.size > 512 * 1024 * 1024) {
      this.error = true;
      this.message = 'Choose a release ZIP up to 512 MB.';
      input.value = '';
      return;
    }
    await this.run('Uploading and verifying release media…', async () => {
      const data = new FormData();
      data.append('file', file);
      const review = await this.request('POST', '/preview', data);
      if (this.alive) {
        this.review = review;
        this.reason = '';
        this.confirmed = false;
      }
      await this.load();
    });
    input.value = '';
  }
  async open(id: string) {
    await this.run('Loading release review…', async () => {
      const review = await this.request('GET', '/' + id);
      if (this.alive) {
        this.review = review;
        this.reason = '';
        this.confirmed = false;
      }
    });
  }
  async act() {
    if (!this.review || !this.confirmed || this.reason.trim().length < 3) return;
    await this.run('Applying content transaction…', async () => {
      const action = this.review!['state'] === 'preview' ? 'apply' : 'rollback';
      const review = await this.request('POST', '/' + this.review!['id'] + '/' + action, {
        reason: this.reason,
      });
      if (this.alive) {
        this.review = review;
        this.confirmed = false;
        this.reason = '';
        this.message =
          action === 'apply'
            ? 'Release applied. Review and publish new drafts from the content library when ready.'
            : 'Release rolled back. Newly created entries are archived.';
      }
      await this.load();
    });
  }
  async discardPreview() {
    if (!this.review || this.review['state'] !== 'preview') return;
    await this.run('Discarding staged package…', async () => {
      const review = await this.request('POST', '/' + this.review!['id'] + '/discard', {});
      if (this.alive) {
        this.review = review;
        this.message = 'Preview discarded. Library content was unchanged.';
      }
      await this.load();
    });
  }
  fieldName(name: string) {
    return name.replace(/_/g, ' ').replace(/^./, (s) => s.toUpperCase());
  }
}
