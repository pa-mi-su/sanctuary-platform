import { Component, inject, signal, output, OnInit, OnDestroy } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpBackend, HttpClient, HttpErrorResponse } from '@angular/common/http';
import { firstValueFrom, timeout } from 'rxjs';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
import { LearningRun } from './learning-api';
interface Page<T> {
  items: T[];
  nextCursor: string | null;
}
interface Learner {
  userId: string;
  name: string;
  email: string;
  audience: string | null;
  level: number | null;
  lessonAttempts: number;
  completedLessons: number;
  dailyAttempts: number;
  completedDailies: number;
  answers: number;
  correctAnswers: number;
  accuracy: number;
  reviewCards: number;
  dueCards: number;
  reviewEvents: number;
  readingLessons: number;
  lastActivity: string | null;
}
interface Attempt {
  id: string;
  title: string;
  mode: string;
  audience: string;
  startedAt: string;
  completedAt: string | null;
  questionCount: number;
  answered: number;
  correct: number;
}
interface Reading {
  id: string;
  title: string;
  highestStep: number;
  totalSteps: number;
  firstViewedAt: string;
  lastViewedAt: string;
}
interface Review {
  id: string;
  prompt: string;
  lesson: string;
  stage: number;
  dueAt: string;
  reviews: number;
  lastReviewedAt: string | null;
}
interface Overview {
  accounts: number;
  activeLearners: number;
  lessonAttempts: number;
  lessonCompletions: number;
  dailyCompletions: number;
  answers: number;
  accuracy: number;
  reviewEvents: number;
  publishedLessons: number;
  activity: {
    day: string;
    activeLearners: number;
    answers: number;
    completions: number;
    reviews: number;
  }[];
  questions: { id: string; prompt: string; lesson: string; answers: number; accuracy: number }[];
}
@Component({
  selector: 'admin-learning-progress',
  standalone: true,
  imports: [FormsModule, DatePipe, DecimalPipe],
  styleUrl: './learning-progress.scss',
  template: ` <section class="reports" aria-labelledby="progress-title" [attr.aria-busy]="busy()">
    <h2 id="progress-title">Learning progress</h2>
    <p>Account learning records · English. Individual account access is audited.</p>
    @if (error()) {
      <p class="error" role="alert">{{ error() }}</p>
    }
    <button type="button" (click)="refresh()" [disabled]="busy()">Refresh reports</button>
    @if (overview(); as o) {
      <h3>Last 30 days</h3>
      <div class="metrics">
        <div>
          <strong>{{ o.activeLearners }}</strong
          ><span>Active learners</span>
        </div>
        <div>
          <strong>{{ o.lessonAttempts }}</strong
          ><span>Lesson attempts</span>
        </div>
        <div>
          <strong>{{ o.lessonCompletions }}</strong
          ><span>Completed attempts</span>
        </div>
        <div>
          <strong>{{ o.dailyCompletions }}</strong
          ><span>Daily challenges completed</span>
        </div>
        <div>
          <strong>{{ o.accuracy | number: '1.0-1' }}%</strong
          ><span>Answer accuracy · {{ o.answers }} answers</span>
        </div>
        <div>
          <strong>{{ o.reviewEvents }}</strong
          ><span>Flashcard reviews</span>
        </div>
      </div>
      <p>
        {{ o.accounts }} registered accounts · {{ o.publishedLessons }} published lessons. Repeated
        attempts count separately; unique lesson totals appear per learner.
      </p>
      <details>
        <summary>Recorded activity · last 28 days (UTC)</summary>
        <p>
          Starts, answers, completions and reviews are historical events. Reading reflects each
          lesson’s most recent visit.
        </p>
        <div class="table-scroll">
          <table>
            <thead>
              <tr>
                <th>Date</th>
                <th>Learners</th>
                <th>Answers</th>
                <th>Completions</th>
                <th>Reviews</th>
              </tr>
            </thead>
            <tbody>
              @for (d of o.activity; track d.day) {
                <tr>
                  <td>{{ d.day }}</td>
                  <td>{{ d.activeLearners }}</td>
                  <td>{{ d.answers }}</td>
                  <td>{{ d.completions }}</td>
                  <td>{{ d.reviews }}</td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </details>
      <details>
        <summary>Questions learners find challenging</summary>
        @for (q of o.questions; track q.id) {
          <article>
            <strong>{{ q.prompt }}</strong>
            <p>
              {{ q.lesson }} · {{ q.accuracy | number: '1.0-1' }}% correct from
              {{ q.answers }} answers
            </p>
          </article>
        } @empty {
          <p>No answers recorded in this period.</p>
        }
      </details>
    }
    <form (ngSubmit)="search()">
      <label
        >Find a learner by name or email (starts with)<input
          [(ngModel)]="query"
          name="query"
          maxlength="100"
          type="search" /></label
      ><button type="submit" [disabled]="busy()">Search accounts</button>
    </form>
    <div class="table-scroll">
      <table>
        <thead>
          <tr>
            <th>Account</th>
            <th>Path</th>
            <th>Lessons completed</th>
            <th>Accuracy</th>
            <th>Last activity</th>
          </tr>
        </thead>
        <tbody>
          @for (u of learners().items; track u.userId) {
            <tr>
              <td>
                <button type="button" (click)="select(u.userId)" [disabled]="busy()">
                  {{ u.name }}</button
                ><small>{{ u.email }}</small>
              </td>
              <td>{{ u.audience || 'Not started' }} {{ u.level ? '· Level ' + u.level : '' }}</td>
              <td>{{ u.completedLessons }}</td>
              <td>{{ u.answers ? (u.accuracy | number: '1.0-1') + '%' : 'No answers' }}</td>
              <td>{{ u.lastActivity ? (u.lastActivity | date: 'medium') : 'Not started' }}</td>
            </tr>
          } @empty {
            <tr>
              <td colspan="5">No matching accounts.</td>
            </tr>
          }
        </tbody>
      </table>
    </div>
    <div class="actions">
      <button type="button" (click)="search()" [disabled]="busy()">First page</button
      ><button type="button" (click)="nextLearners()" [disabled]="busy() || !learners().nextCursor">
        Next accounts
      </button>
    </div>
    @if (selected(); as u) {
      <article class="learner">
        <h3>{{ u.name }}</h3>
        <p>{{ u.email }} · {{ u.audience || 'Path not selected' }}</p>
        <div class="metrics">
          <div>
            <strong>{{ u.completedLessons }}</strong
            ><span>Unique lessons completed</span>
          </div>
          <div>
            <strong>{{ u.lessonAttempts }}</strong
            ><span>Lesson attempts</span>
          </div>
          <div>
            <strong>{{ u.completedDailies }} / {{ u.dailyAttempts }}</strong
            ><span>Daily attempts completed</span>
          </div>
          <div>
            <strong>{{ u.correctAnswers }} / {{ u.answers }}</strong
            ><span>Correct answers</span>
          </div>
          <div>
            <strong>{{ u.dueCards }} / {{ u.reviewCards }}</strong
            ><span>Cards due / saved</span>
          </div>
          <div>
            <strong>{{ u.readingLessons }}</strong
            ><span>Lessons opened</span>
          </div>
        </div>
        <h4>Lesson and daily attempts</h4>
        @for (a of attempts().items; track a.id) {
          <article>
            <button type="button" (click)="inspect(a.id)" [disabled]="busy()">{{ a.title }}</button>
            <p>
              {{ a.completedAt ? 'Completed' : 'In progress' }} · {{ a.answered }} /
              {{ a.questionCount }} answered · {{ a.correct }} correct
            </p>
            <small
              >Started {{ a.startedAt | date: 'medium' }}
              @if (a.completedAt) {
                · Completed {{ a.completedAt | date: 'medium' }}
              }
            </small>
          </article>
        } @empty {
          <p>No attempts yet.</p>
        }
        <button
          type="button"
          (click)="more('attempts')"
          [disabled]="busy() || !attempts().nextCursor"
        >
          More attempts
        </button>
        @if (run(); as r) {
          <section class="attempt-detail">
            <h4>Saved answers for this attempt</h4>
            <button type="button" (click)="run.set(null)">Close attempt</button>
            @for (q of r.questions; track q.id) {
              <article>
                <strong>{{ q.prompt }}</strong>
                @for (a of r.answers; track a.questionId) {
                  @if (a.questionId === q.id) {
                    <p>
                      Selected: {{ q.options[a.selected] }} ·
                      {{ a.correct ? 'Correct' : 'Try again' }}
                    </p>
                    <p>Correct answer: {{ q.options[a.correctOption] }}</p>
                    <p>{{ a.explanation }}</p>
                  }
                }
                @if (!hasAnswer(q.id, r)) {
                  <p>Not answered.</p>
                }
              </article>
            }
          </section>
        }
        <h4>Reading progress</h4>
        <p>Furthest page opened; this does not measure comprehension or time spent.</p>
        @for (b of reading().items; track b.id) {
          <article>
            <strong>{{ b.title }}</strong>
            <p>
              Page {{ b.highestStep + 1 }} of {{ b.totalSteps }} · First opened
              {{ b.firstViewedAt | date: 'medium' }} · Last viewed
              {{ b.lastViewedAt | date: 'medium' }}
            </p>
          </article>
        } @empty {
          <p>No reading activity recorded.</p>
        }
        <button
          type="button"
          (click)="more('reading')"
          [disabled]="busy() || !reading().nextCursor"
        >
          More reading records
        </button>
        <h4>Flashcards and spaced review</h4>
        @for (c of reviews().items; track c.id) {
          <article>
            <strong>{{ c.prompt }}</strong>
            <p>
              {{ c.lesson }} · Stage {{ c.stage }} · {{ c.reviews }} reviews · Due
              {{ c.dueAt | date: 'medium' }}
            </p>
            <small
              >Last reviewed
              {{ c.lastReviewedAt ? (c.lastReviewedAt | date: 'medium') : 'Not reviewed' }}</small
            >
          </article>
        } @empty {
          <p>No review cards yet.</p>
        }
        <button
          type="button"
          (click)="more('reviews')"
          [disabled]="busy() || !reviews().nextCursor"
        >
          More review cards
        </button>
      </article>
    }
  </section>`,
})
export class AdminLearningProgressComponent implements OnInit, OnDestroy {
  sessionExpired = output<void>();
  private http = new HttpClient(inject(HttpBackend));
  private base = inject(SANCTUARY_API_BASE_URL) + '/admin-api/learning/progress';
  private generation = 0;
  overview = signal<Overview | null>(null);
  learners = signal<Page<Learner>>({ items: [], nextCursor: null });
  selected = signal<Learner | null>(null);
  attempts = signal<Page<Attempt>>({ items: [], nextCursor: null });
  reading = signal<Page<Reading>>({ items: [], nextCursor: null });
  reviews = signal<Page<Review>>({ items: [], nextCursor: null });
  run = signal<LearningRun | null>(null);
  busy = signal(false);
  error = signal('');
  query = '';
  private searched = '';
  ngOnInit() {
    void this.refresh();
  }
  ngOnDestroy() {
    this.generation++;
  }
  private api<T>(path: string) {
    return firstValueFrom(
      this.http
        .get<T>(this.base + path, {
          withCredentials: true,
          headers: { 'X-Sanctuary-Admin': '1', 'X-Sanctuary-Admin-Client': 'cookie-v2' },
        })
        .pipe(timeout(20000)),
    );
  }
  private async work(task: (version: number) => Promise<void>) {
    if (this.busy()) return;
    const version = ++this.generation;
    this.busy.set(true);
    this.error.set('');
    try {
      await task(version);
    } catch (e) {
      if (version !== this.generation) return;
      if (e instanceof HttpErrorResponse && e.status === 401) this.sessionExpired.emit();
      this.error.set('Could not load learning progress. Please try again.');
    } finally {
      if (version === this.generation) this.busy.set(false);
    }
  }
  refresh() {
    return this.work(async (v) => {
      const [o, p] = await Promise.all([
        this.api<Overview>('/overview'),
        this.api<Page<Learner>>('/learners'),
      ]);
      if (v !== this.generation) return;
      this.overview.set(o);
      this.learners.set(p);
      this.query = '';
      this.searched = '';
      this.selected.set(null);
      this.run.set(null);
    });
  }
  search() {
    return this.work(async (v) => {
      const q = this.query.trim();
      const p = await this.api<Page<Learner>>('/learners?query=' + encodeURIComponent(q));
      if (v !== this.generation) return;
      this.learners.set(p);
      this.searched = q;
    });
  }
  nextLearners() {
    const cursor = this.learners().nextCursor;
    if (!cursor) return;
    return this.work(async (v) => {
      const p = await this.api<Page<Learner>>(
        '/learners?query=' +
          encodeURIComponent(this.searched) +
          '&after=' +
          encodeURIComponent(cursor),
      );
      if (v === this.generation) this.learners.set(p);
    });
  }
  select(id: string) {
    return this.work(async (v) => {
      this.selected.set(null);
      this.run.set(null);
      const root = '/learners/' + encodeURIComponent(id);
      const [u, a, b, c] = await Promise.all([
        this.api<Learner>(root),
        this.api<Page<Attempt>>(root + '/attempts'),
        this.api<Page<Reading>>(root + '/reading'),
        this.api<Page<Review>>(root + '/reviews'),
      ]);
      if (v !== this.generation) return;
      this.selected.set(u);
      this.attempts.set(a);
      this.reading.set(b);
      this.reviews.set(c);
    });
  }
  more(kind: 'attempts' | 'reading' | 'reviews') {
    const u = this.selected();
    const page = this[kind]();
    if (!u || !page.nextCursor) return;
    return this.work(async (v) => {
      const p = await this.api<Page<any>>(
        '/learners/' + u.userId + '/' + kind + '?after=' + encodeURIComponent(page.nextCursor!),
      );
      if (v !== this.generation) return;
      this[kind].set({ items: [...page.items, ...p.items], nextCursor: p.nextCursor } as any);
    });
  }
  inspect(id: string) {
    const u = this.selected();
    if (!u) return;
    return this.work(async (v) => {
      const r = await this.api<LearningRun>(
        '/learners/' + u.userId + '/attempts/' + encodeURIComponent(id),
      );
      if (v === this.generation) this.run.set(r);
    });
  }
  hasAnswer(id: string, r: LearningRun) {
    return r.answers.some((a) => a.questionId === id);
  }
}
