import { ChangeDetectorRef, Component, OnInit, OnDestroy, inject, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { HttpBackend, HttpClient, HttpErrorResponse } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
@Component({
  selector: 'app-admin-shared-library',
  standalone: true,
  imports: [FormsModule, DatePipe],
  template: `
    <p class="eyebrow">SHARED CONTENT</p>
    <h1>Upload once. Publish when ready.</h1>
    <p class="intro">
      One library for Sleep Stories and Scripture. DEV and production use the same approved content,
      covers, and recordings.
    </p>
    <ol>
      <li>
        <strong>Add or edit content</strong>
        <p>Use Content library to upload a cover and recording and write the transcript.</p>
      </li>
      <li>
        <strong>Save a draft</strong>
        <p>Preview and listen in Admin. Your current published version stays available.</p>
      </li>
      <li>
        <strong>Publish</strong>
        <p>
          The approved version becomes available in both environments. No transfers or app rebuilds.
        </p>
      </li>
    </ol>
    @if (message) {
      <p role="status">{{ message }}</p>
    }
    @if (status) {
      @if (status['active']) {
        <p class="status">● Shared library active · {{ status['entries'] }} recordings</p>
      } @else if (status['ready']) {
        <p class="status">
          The existing library has been copied and verified. Activation is pending deployment
          configuration.
        </p>
      } @else if (status['configured'] && status['canInitialize']) {
        <section>
          <h2>Bring your existing library with you</h2>
          <p>
            Copy the existing recordings, covers, and text into shared storage once. Original
            records and all user data stay intact.
          </p>
          <label
            ><input type="checkbox" [(ngModel)]="confirmed" [disabled]="busy" /> Copy this
            environment’s existing content to the empty shared library.</label
          ><button [disabled]="busy || !confirmed" (click)="initialize()">
            Copy existing library
          </button>
        </section>
      } @else {
        <p class="status">
          Shared storage is being prepared. The current content library continues to work. Initial setup is completed from DEV.
        </p>
      }
      @if (status['history']?.length) {
        <section>
          <h2>Recent library changes</h2>
          @for (event of status['history']; track event['revision']) {
            <article>
              <strong>{{ event['title'] }}</strong
              ><span>{{ event['action'] }} · {{ event['at'] | date: 'medium' }}</span>
              <p>{{ event['reason'] }}</p>
            </article>
          }
        </section>
      }
    }
  `,
  styles: [
    `
      :host {
        display: block;
        color: #edf6f7;
        font:
          16px/1.6 system-ui,
          sans-serif;
      }
      h1 {
        font-size: clamp(28px, 3vw, 40px);
        line-height: 1.2;
      }
      .eyebrow {
        color: #a7d6e2;
        letter-spacing: 2px;
        font-size: 12px;
        font-weight: 700;
      }
      .intro {
        max-width: 700px;
        font-size: 18px;
      }
      p,
      span {
        color: #b8d0da;
      }
      ol {
        list-style: none;
        counter-reset: step;
        padding: 0;
        margin: 36px 0;
        max-width: 760px;
      }
      li {
        counter-increment: step;
        position: relative;
        padding: 0 0 24px 48px;
      }
      li:before {
        content: counter(step);
        position: absolute;
        left: 0;
        top: 0;
        color: #efcf7e;
        font-size: 22px;
      }
      li strong {
        font-size: 20px;
      }
      li p {
        margin: 8px 0;
      }
      .status {
        padding: 20px 0;
        border-top: 1px solid #ffffff25;
        color: #c5e4dd;
      }
      section {
        padding: 24px 0;
        border-top: 1px solid #ffffff25;
      }
      button {
        display: block;
        margin-top: 20px;
        font: inherit;
        background: #efd28d;
        color: #173a49;
        border: 0;
        border-radius: 9px;
        padding: 12px 22px;
        min-height: 44px;
        cursor: pointer;
        font-weight: 700;
      }
      button:disabled {
        opacity: 0.5;
      }
      button:focus-visible,
      input:focus-visible {
        outline: 2px solid #efd28d;
        outline-offset: 4px;
      }
      label {
        display: flex;
        gap: 12px;
        align-items: start;
      }
      input {
        width: 20px;
        height: 20px;
        accent-color: #efd28d;
      }
      article {
        padding: 18px 0;
        border-bottom: 1px solid #ffffff20;
      }
      article strong,
      article span {
        display: block;
      }
      article p {
        margin-bottom: 0;
      }
    `,
  ],
})
export class AdminSharedLibraryComponent implements OnInit, OnDestroy {
  readonly sessionExpired = output<void>();
  private http = new HttpClient(inject(HttpBackend));
  private origin = inject(SANCTUARY_API_BASE_URL);
  private cdr = inject(ChangeDetectorRef);
  private alive = true;
  status: Record<string, any> | null = null;
  message = '';
  busy = false;
  confirmed = false;
  ngOnInit() {
    void this.load();
  }
  ngOnDestroy() {
    this.alive = false;
    this.status = null;
  }
  private async request(method: string, path = '', body?: unknown) {
    return firstValueFrom(
      this.http.request<Record<string, any>>(
        method,
        this.origin + '/admin-api/shared-library' + path,
        {
          body,
          withCredentials: true,
          headers: { 'X-Sanctuary-Admin': '1', 'X-Sanctuary-Admin-Client': 'cookie-v2' },
        },
      ),
    );
  }
  private async load() {
    this.busy = true;
    try {
      const status = await this.request('GET');
      if (this.alive) this.status = status;
    } catch (e) {
      this.failure(e);
    } finally {
      this.busy = false;
      if (this.alive) this.cdr.markForCheck();
    }
  }
  private failure(error: unknown) {
    if (!this.alive) return;
    if (error instanceof HttpErrorResponse && error.status === 401) this.sessionExpired.emit();
    this.message =
      error instanceof HttpErrorResponse
        ? error.error?.message || 'Could not load the shared library. Try again.'
        : 'Could not load the shared library.';
  }
  async initialize() {
    if (this.busy || !this.confirmed) return;
    this.busy = true;
    this.message = 'Copying and verifying the existing library…';
    try {
      const status = await this.request('POST', '/initialize', {
        confirmation: 'COPY EXISTING CONTENT',
      });
      if (this.alive) {
        this.status = status;
        this.message =
          'Existing content copied and verified. Original content and user data are unchanged.';
        this.confirmed = false;
      }
    } catch (e) {
      this.failure(e);
    } finally {
      this.busy = false;
      if (this.alive) this.cdr.markForCheck();
    }
  }
}
