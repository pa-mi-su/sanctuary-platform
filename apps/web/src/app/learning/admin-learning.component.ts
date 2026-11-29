import { AdminLearningProgressComponent } from './admin-learning-progress.component';
import { Component, inject, signal, output, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpBackend, HttpClient, HttpErrorResponse } from '@angular/common/http';
import { firstValueFrom, timeout } from 'rxjs';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
interface Source {
  title: string;
  url: string;
}
interface Question {
  key: string;
  prompt: string;
  options: string[];
  correctOption: number;
  explanation: string;
  sources: Source[];
}
interface Draft {
  slug: string;
  title: string;
  summary: string;
  audience: string;
  unitKey: string;
  unitTitle: string;
  position: number;
  level: number;
  reading: string;
  sources: Source[];
  questions: Question[];
}
interface AdminLesson {
  id: string;
  revision: number;
  editVersion: number;
  state: string;
  reviewedBy: string | null;
  lesson: Draft;
  questionIds: string[];
}
@Component({
  selector: 'admin-learning',
  standalone: true,
  imports: [FormsModule, AdminLearningProgressComponent],
  styleUrl: './learning.scss',
  template: ` <div class="learn">
    <h1>Learning library</h1>
    <div class="toolbar">
      <button type="button" (click)="reporting.set(false)" [attr.aria-pressed]="!reporting()">
        Content</button
      ><button
        type="button"
        (click)="reporting.set(true)"
        [disabled]="!!draft || busy()"
        [attr.aria-pressed]="reporting()"
      >
        Learner progress
      </button>
    </div>
    @if (reporting()) {
      <admin-learning-progress (sessionExpired)="sessionExpired.emit()" />
    } @else {
      <p>English · Reviewed, versioned lessons for all three paths.</p>
      @if (notice()) {
        <p role="status" class="notice">{{ notice() }}</p>
      }
      @if (!draft) {
        <button type="button" (click)="create()" [disabled]="busy()">New lesson</button
        ><button type="button" (click)="load()" [disabled]="busy()">Refresh</button>
        @for (row of rows(); track row.id) {
          <button class="card" type="button" (click)="edit(row)">
            <strong>{{ row.lesson.title }}</strong
            ><span>{{ row.lesson.audience }} · Revision {{ row.revision }} · {{ row.state }}</span>
          </button>
        }
        <div class="toolbar">
          <button type="button" [disabled]="page === 0 || busy()" (click)="page = page - 1; load()">
            Previous page</button
          ><span>Page {{ page + 1 }}</span
          ><button
            type="button"
            [disabled]="rows().length < 30 || busy()"
            (click)="page = page + 1; load()"
          >
            Next page
          </button>
        </div>
        <section class="card">
          <h2>Scheduled challenges · next 60 days</h2>
          <p>
            Withdraw a future challenge before publishing a replacement. Today's challenge is fixed.
          </p>
          @for (entry of schedules(); track entry.day + entry.audience) {
            <p>{{ entry.day }} · {{ entry.audience }}</p>
            @if (entry.day > today) {
              <label
                >Reason to withdraw<input [(ngModel)]="withdrawReason" maxlength="1000" /></label
              ><button
                type="button"
                [disabled]="busy() || withdrawReason.trim().length < 3"
                (click)="withdraw(entry)"
              >
                Withdraw this future challenge
              </button>
            }
          }
        </section>
        <section class="card">
          <h2>Publish a daily challenge</h2>
          <p>
            Choose exactly five published questions for one audience. A published date cannot be
            replaced. Dates reset at midnight UTC.
          </p>
          <label>Date (UTC)<input type="date" [(ngModel)]="day" [disabled]="busy()" /></label
          ><label
            >Path<select [(ngModel)]="dailyAudience" (ngModelChange)="selected = []">
              <option value="family">Children & family</option>
              <option value="explore">Exploring Catholicism</option>
              <option value="deepen">Growing in my faith</option>
            </select></label
          >
          @for (row of rows(); track row.id) {
            @if (row.state === 'published' && row.lesson.audience === dailyAudience) {
              @for (q of row.lesson.questions; track q.key; let i = $index) {
                <label
                  ><input
                    type="checkbox"
                    [checked]="selected.includes(row.questionIds[i])"
                    (change)="toggle(row.questionIds[i])"
                    [disabled]="busy()"
                  />{{ row.lesson.title }} — {{ q.prompt }}</label
                >
              }
            }
          }
          <p>{{ selected.length }} of 5 selected. Browse pages to choose from more lessons.</p>
          <label>Publishing reason<input [(ngModel)]="scheduleReason" maxlength="1000" /></label
          ><button
            type="button"
            [disabled]="busy() || selected.length !== 5 || !day || scheduleReason.trim().length < 3"
            (click)="schedule()"
          >
            Publish challenge
          </button>
        </section>
      } @else {
        <button type="button" [disabled]="hasDraft() || busy()" (click)="draft = null">
          Back to library (save changes first)
        </button>
        <p>
          {{ editing?.state || 'New draft' }}{{ editing ? ' · Revision ' + editing.revision : '' }}
        </p>
        @if (editing && editing.state !== 'draft') {
          <button type="button" (click)="revise()" [disabled]="busy()">
            Create a corrected revision
          </button>
        }
        <fieldset [disabled]="busy() || (!!editing && editing.state !== 'draft')" class="card">
          <label>Stable lesson slug<input [(ngModel)]="draft.slug" maxlength="100" /></label
          ><label>Title<input [(ngModel)]="draft.title" maxlength="160" /></label
          ><label>Summary<textarea [(ngModel)]="draft.summary" maxlength="500"></textarea></label>
          <label
            >Audience<select [(ngModel)]="draft.audience">
              <option value="family">Children & family</option>
              <option value="explore">Exploring Catholicism</option>
              <option value="deepen">Growing in my faith</option>
            </select></label
          >
          <label>Unit key<input [(ngModel)]="draft.unitKey" maxlength="80" /></label
          ><label>Unit title<input [(ngModel)]="draft.unitTitle" maxlength="160" /></label
          ><label
            >Path order<input
              type="number"
              [(ngModel)]="draft.position"
              min="1"
              max="10000" /></label
          ><label
            >Level<select [(ngModel)]="draft.level">
              <option [ngValue]="1">Foundations</option>
              <option [ngValue]="2">Building understanding</option>
              <option [ngValue]="3">Going deeper</option>
            </select></label
          >
          <label
            >Lesson reading<textarea
              [(ngModel)]="draft.reading"
              rows="12"
              maxlength="12000"
            ></textarea>
          </label>
          <h3>Lesson sources</h3>
          @for (s of draft.sources; track $index) {
            <label>Source title<input [(ngModel)]="s.title" maxlength="200" /></label
            ><label
              >HTTPS source URL<input type="url" [(ngModel)]="s.url" maxlength="2000"
            /></label>
          }
          <button
            type="button"
            (click)="draft.sources.push({ title: '', url: '' })"
            [disabled]="draft.sources.length >= 8"
          >
            Add source
          </button>
          <h3>Exercises (3–10)</h3>
          @for (q of draft.questions; track $index; let i = $index) {
            <section class="card">
              <h4>Question {{ i + 1 }}</h4>
              <label>Stable question key<input [(ngModel)]="q.key" maxlength="80" /></label
              ><label>Question<textarea [(ngModel)]="q.prompt" maxlength="600"></textarea></label>
              @for (option of q.options; track $index; let j = $index) {
                <label
                  >Option {{ j + 1 }}<input [(ngModel)]="q.options[j]" maxlength="300"
                /></label>
              }
              <button type="button" (click)="q.options.push('')" [disabled]="q.options.length >= 4">
                Add option</button
              ><button
                type="button"
                (click)="q.options.pop(); q.correctOption = 0"
                [disabled]="q.options.length <= 2"
              >
                Remove last option
              </button>
              <label
                >Correct answer<select [(ngModel)]="q.correctOption">
                  @for (option of q.options; track $index; let j = $index) {
                    <option [ngValue]="j">{{ j + 1 }} — {{ option }}</option>
                  }
                </select></label
              >
              <label
                >Explanation<textarea [(ngModel)]="q.explanation" maxlength="2000"></textarea>
              </label>
              @for (source of q.sources; track $index) {
                <label>Source title<input [(ngModel)]="source.title" maxlength="200" /></label
                ><label
                  >HTTPS source URL<input type="url" [(ngModel)]="source.url" maxlength="2000"
                /></label>
              }
              <button
                type="button"
                (click)="q.sources.push({ title: '', url: '' })"
                [disabled]="q.sources.length >= 5"
              >
                Add question source
              </button>
              <button
                type="button"
                (click)="draft.questions.splice(i, 1)"
                [disabled]="draft.questions.length <= 3"
              >
                Remove question
              </button>
            </section>
          }
          <button type="button" (click)="addQuestion()" [disabled]="draft.questions.length >= 10">
            Add question
          </button>
        </fieldset>
        <label
          >Change reason<textarea
            [(ngModel)]="reason"
            maxlength="1000"
            [disabled]="busy()"
          ></textarea>
        </label>
        @if (!editing || editing.state === 'draft') {
          <button type="button" (click)="save()" [disabled]="busy() || reason.trim().length < 3">
            Save draft</button
          ><label
            ><input type="checkbox" [(ngModel)]="reviewed" />I reviewed the complete lesson, every
            answer, sources, wording, and age suitability.</label
          ><button
            type="button"
            (click)="publish()"
            [disabled]="busy() || !editing || hasDraft() || !reviewed || reason.trim().length < 3"
          >
            Publish reviewed lesson
          </button>
        }
        @if (editing?.state === 'published' || editing?.state === 'superseded') {
          <label
            ><input type="checkbox" [(ngModel)]="reviewed" />Confirm retirement of this lesson for
            new learners.</label
          ><button
            type="button"
            (click)="retire()"
            [disabled]="busy() || !reviewed || reason.trim().length < 3"
          >
            Retire lesson
          </button>
        }
        <p>
          Published versions cannot be edited. Corrections become a new revision. Existing learning
          sessions keep their original questions.
        </p>
      }
    }
  </div>`,
})
export class AdminLearningComponent implements OnInit {
  reporting = signal(false);
  sessionExpired = output<void>();
  private http = new HttpClient(inject(HttpBackend));
  private base = inject(SANCTUARY_API_BASE_URL) + '/admin-api/learning';
  schedules = signal<{ day: string; audience: string; questionIds: string[] }[]>([]);
  today = new Date().toISOString().slice(0, 10);
  withdrawReason = '';
  rows = signal<AdminLesson[]>([]);
  busy = signal(false);
  notice = signal('');
  page = 0;
  draft: Draft | null = null;
  editing: AdminLesson | null = null;
  private original = '';
  reason = '';
  reviewed = false;
  selected: string[] = [];
  day = '';
  dailyAudience = 'family';
  scheduleReason = '';
  ngOnInit() {
    this.load();
  }
  hasDraft() {
    return !!this.draft && JSON.stringify(this.draft) !== this.original;
  }
  private async api<T>(method: string, path: string, body?: unknown) {
    return firstValueFrom(
      this.http
        .request<T>(method, this.base + path, {
          body,
          withCredentials: true,
          headers: { 'X-Sanctuary-Admin': '1', 'X-Sanctuary-Admin-Client': 'cookie-v2' },
        })
        .pipe(timeout(20000)),
    );
  }
  private async work(task: () => Promise<void>) {
    if (this.busy()) return;
    this.busy.set(true);
    this.notice.set('');
    try {
      await task();
    } catch (e) {
      if (e instanceof HttpErrorResponse && e.status === 401) this.sessionExpired.emit();
      this.notice.set(
        e instanceof HttpErrorResponse
          ? e.error?.detail ||
              e.error?.message ||
              'Could not complete the request. Reload if another editor changed this item.'
          : 'Check the lesson fields and try again.',
      );
    } finally {
      this.busy.set(false);
    }
  }
  load() {
    return this.work(async () => {
      this.rows.set(await this.api<AdminLesson[]>('GET', '/lessons?page=' + this.page));
      this.schedules.set(await this.api<any[]>('GET', '/daily'));
    });
  }
  create() {
    this.editing = null;
    this.draft = {
      slug: '',
      title: '',
      summary: '',
      audience: 'family',
      unitKey: '',
      unitTitle: '',
      position: 1,
      level: 1,
      reading: '',
      sources: [{ title: '', url: '' }],
      questions: [],
    };
    for (let i = 0; i < 3; i++) this.addQuestion();
    this.original = '';
    this.reason = '';
    this.reviewed = false;
  }
  addQuestion() {
    this.draft?.questions.push({
      key: 'question-' + ((this.draft?.questions.length ?? 0) + 1),
      prompt: '',
      options: ['', ''],
      correctOption: 0,
      explanation: '',
      sources: [{ title: '', url: '' }],
    });
  }
  edit(row: AdminLesson) {
    this.editing = row;
    this.draft = structuredClone(row.lesson);
    this.original = JSON.stringify(this.draft);
    this.reason = '';
    this.reviewed = false;
  }
  revise() {
    this.editing = null;
    this.original = '';
    this.reviewed = false;
    this.reason = '';
  }
  save() {
    return this.work(async () => {
      const saved = await this.api<AdminLesson>(
        this.editing ? 'PUT' : 'POST',
        '/lessons' + (this.editing ? '/' + this.editing.id : ''),
        {
          lesson: this.draft,
          expectedVersion: this.editing?.editVersion ?? 0,
          reason: this.reason,
        },
      );
      this.edit(saved);
      this.rows.update((rows) =>
        [saved, ...rows.filter((row) => row.id !== saved.id)].slice(0, 30),
      );
      this.notice.set('Draft saved. Review before publishing.');
    });
  }
  publish() {
    if (!this.editing || !this.reviewed || this.hasDraft()) return;
    return this.work(async () => {
      const published = await this.api<AdminLesson>(
        'POST',
        '/lessons/' + this.editing!.id + '/publish',
        {
          expectedVersion: this.editing!.editVersion,
          reviewed: this.reviewed,
          reason: this.reason,
        },
      );
      this.edit(published);
      this.rows.update((rows) => rows.map((row) => (row.id === published.id ? published : row)));
      this.notice.set('Reviewed lesson published.');
    });
  }
  retire() {
    if (!this.editing || !this.reviewed) return;
    return this.work(async () => {
      await this.api('POST', '/lessons/' + this.editing!.id + '/retire', {
        expectedVersion: this.editing!.editVersion,
        reviewed: true,
        reason: this.reason,
      });
      this.draft = null;
      this.editing = null;
      this.rows.set(await this.api<AdminLesson[]>('GET', '/lessons?page=' + this.page));
      this.notice.set('Lesson retired for new learners.');
    });
  }
  withdraw(entry: { day: string; audience: string }) {
    return this.work(async () => {
      await this.api('POST', '/daily/withdraw', { ...entry, reason: this.withdrawReason });
      this.schedules.set(await this.api<any[]>('GET', '/daily'));
      this.withdrawReason = '';
      this.notice.set('Future challenge withdrawn. You can publish its replacement.');
    });
  }
  toggle(id: string) {
    this.selected = this.selected.includes(id)
      ? this.selected.filter((v) => v !== id)
      : this.selected.length < 5
        ? [...this.selected, id]
        : this.selected;
  }
  schedule() {
    return this.work(async () => {
      await this.api('POST', '/daily', {
        day: this.day,
        audience: this.dailyAudience,
        questionIds: this.selected,
        reason: this.scheduleReason,
      });
      this.selected = [];
      this.scheduleReason = '';
      this.schedules.set(await this.api<any[]>('GET', '/daily'));
      this.notice.set('Daily challenge published.');
    });
  }
}
