import {
  Component,
  effect,
  inject,
  input,
  output,
  signal,
  computed,
  untracked,
} from '@angular/core';
import { DatePipe } from '@angular/common';
import {
  LearningApi,
  Audience,
  LearningProfile,
  LearningSummary,
  LearningLesson,
  LearningRun,
  LearningCard,
  LearningPage,
  LearningDaily,
  LearningFeedback,
} from './learning-api';
@Component({
  selector: 'app-learning-page',
  standalone: true,
  imports: [DatePipe],
  styleUrl: './learning.scss',
  template: ` <section class="learn" aria-labelledby="learning-heading" [attr.aria-busy]="busy()">
    <header>
      <button type="button" (click)="back()" [disabled]="busy()">
        ← {{ lesson() || run() || cards() ? 'Learning library' : 'Back' }}
      </button>
      <p class="eyebrow">SANCTUARY · ENGLISH</p>
      <h1 id="learning-heading">Learn Your Faith</h1>
      <p>Small lessons. Lasting understanding.</p>
    </header>
    @if (error()) {
      <div role="alert" class="notice">
        {{ error() }} <button type="button" (click)="retry()" [disabled]="busy()">Try again</button>
      </div>
    }
    @if (busy()) {
      <p role="status">Loading your learning…</p>
    }
    @if (!profile().audience && !busy()) {
      <h2>Who are you learning with?</h2>
      <p>You can change paths later without losing progress.</p>
      <div class="grid">
        @for (path of paths; track path.id) {
          <button class="card" type="button" (click)="choose(path.id)">
            <strong>{{ path.title }}</strong
            ><span>{{ path.description }}</span>
          </button>
        }
      </div>
      @if (chosen()) {
        <section class="card">
          <h2>Where would you like to start?</h2>
          <button type="button" (click)="saveProfile(1)">Start with the basics</button
          ><button type="button" (click)="assessing.set(true)">Help me find my level</button>
          @if (assessing()) {
            <p>Which feels closest? This is a starting recommendation, not a test.</p>
            <button type="button" (click)="saveProfile(1)">I’m new or learning with a child</button
            ><button type="button" (click)="saveProfile(2)">I know some foundations</button
            ><button type="button" (click)="saveProfile(3)">I’m ready to go deeper</button>
          }
        </section>
      }
    } @else if (run(); as active) {
      <p>
        {{ active.mode === 'daily' ? 'Daily challenge' : 'Lesson practice' }} ·
        {{ active.answers.length }} / {{ active.questions.length }}
      </p>
      <progress [value]="active.answers.length" [max]="active.questions.length"></progress>
      @if (current(); as q) {
        <section class="card">
          <h2>{{ q.prompt }}</h2>
          <div class="choices">
            @for (option of q.options; track $index) {
              <button type="button" [disabled]="busy() || !!feedback()" (click)="answer($index)">
                {{ option }}
              </button>
            }
          </div>
          @if (feedback(); as f) {
            <div aria-live="polite">
              <h3>{{ f.correct ? 'That’s right' : 'Let’s learn this together' }}</h3>
              <p>
                <strong>{{ q.options[f.correctOption] }}</strong>
              </p>
              <p>{{ f.explanation }}</p>
              @for (source of f.sources; track source.url) {
                <a [href]="source.url" target="_blank" rel="noopener noreferrer"
                  >{{ source.title }} ↗</a
                >
              }
              <button type="button" (click)="next()">
                {{ active.completed ? 'See results' : 'Continue' }}
              </button>
            </div>
          }
        </section>
      } @else {
        <section class="card">
          <h2>Well done—you finished!</h2>
          <p>
            {{ active.score }} of {{ active.questions.length }} correct. Every answer is an
            opportunity to learn.
          </p>
          <button type="button" (click)="leaveRun()">Return to your path</button>
        </section>
      }
    } @else if (lesson(); as l) {
      <section class="card">
        <h2>{{ l.title }}</h2>
        <p class="reading">{{ l.reading }}</p>
        @for (s of l.sources; track s.url) {
          <a [href]="s.url" target="_blank" rel="noopener noreferrer">{{ s.title }} ↗</a>
        }
        <button type="button" (click)="start(false, l.id)" [disabled]="busy()">
          Practice this lesson
        </button>
      </section>
    } @else if (cards(); as deck) {
      <h2>Flashcards</h2>
      <p>
        {{ dueOnly() ? 'Cards ready for review' : 'Explore the question library' }} ·
        {{ cardIndex() + 1 }} / {{ deck.items.length }}
      </p>
      @if (deck.items[cardIndex()]; as card) {
        <section class="card">
          <h3>{{ card.prompt }}</h3>
          <button type="button" (click)="revealed.set(!revealed())">
            {{ revealed() ? 'Hide answer' : 'Reveal answer' }}
          </button>
          @if (revealed()) {
            <p>
              <strong>{{ card.answer }}</strong>
            </p>
            <p>{{ card.explanation }}</p>
            @for (s of card.sources; track s.url) {
              <a [href]="s.url" target="_blank" rel="noopener noreferrer">{{ s.title }} ↗</a>
            }
            <div class="choices">
              <button type="button" [disabled]="busy() || reviewPending()" (click)="review(false)">
                Review again</button
              ><button type="button" [disabled]="busy() || reviewPending()" (click)="review(true)">
                Got it
              </button>
            </div>
          }
        </section>
      } @else {
        <p>No cards are ready here yet.</p>
      }
      @if (!accountKey()) {
        <p>Practice freely. Sign in to save review progress across devices.</p>
        <button type="button" (click)="signIn.emit()">Sign in</button>
      }
    } @else if (profile().audience) {
      <div class="toolbar">
        <p>{{ pathTitle() }} · English content</p>
        <button type="button" (click)="changePath()" [disabled]="busy()">
          Change path or level
        </button>
      </div>
      @if (profile().audience === 'family') {
        <p>
          Learn together with a parent or trusted adult. Progress belongs to this account; no child
          profile is needed.
        </p>
      }
      <div class="grid">
        <button
          class="card"
          type="button"
          (click)="start(true)"
          [disabled]="busy() || !daily()?.questions?.length"
        >
          <strong>Daily challenge</strong
          ><span>{{
            daily()?.questions?.length
              ? 'Five questions to learn together'
              : 'Today’s challenge hasn’t been published yet.'
          }}</span>
          @if (daily()) {
            <span>Resets {{ daily()!.resetsAt | date: 'short' : 'UTC' }} UTC</span>
          }
        </button>
        <button class="card" type="button" (click)="loadCards(false)" [disabled]="busy()">
          <strong>Flashcards</strong><span>Explore and remember</span></button
        ><button
          class="card"
          type="button"
          (click)="loadCards(true)"
          [disabled]="busy() || !accountKey()"
        >
          <strong>Review due cards</strong><span>Revisit what you have learned</span>
        </button>
      </div>
      <h2>Your learning path</h2>
      <p>Your selected level highlights a starting point. All lessons remain available.</p>
      @if (!library().items.length && !busy() && !error()) {
        <p>Reviewed lessons are being prepared for this path. Please check back soon.</p>
      }
      @for (item of sorted(); track item.id) {
        <button class="card lesson" type="button" (click)="openLesson(item.id)" [disabled]="busy()">
          <span
            >{{ item.unitTitle }} · Level {{ item.level
            }}{{ item.level === profile().level ? ' · Recommended' : '' }}</span
          ><strong>{{ item.completed ? '✓ ' : '' }}{{ item.title }}</strong
          ><span>{{ item.summary }}</span>
        </button>
      }
      @if (library().nextCursor) {
        <button type="button" [disabled]="busy()" (click)="loadLibrary(true)">More lessons</button>
      }
      @if (!accountKey()) {
        <p>Sign in to save lesson progress and daily results.</p>
        <button type="button" (click)="signIn.emit()">Sign in</button>
      }
    }
  </section>`,
})
export class LearningPageComponent {
  accountKey = input('');
  close = output<void>();
  signIn = output<void>();
  private api = inject(LearningApi);
  private generation = 0;
  readonly busy = signal(false);
  readonly error = signal('');
  readonly profile = signal<LearningProfile>({});
  readonly chosen = signal<Audience | null>(null);
  readonly assessing = signal(false);
  readonly library = signal<LearningPage<LearningSummary>>({ items: [], nextCursor: null });
  readonly daily = signal<LearningDaily | null>(null);
  readonly lesson = signal<LearningLesson | null>(null);
  readonly run = signal<LearningRun | null>(null);
  readonly questionIndex = signal(0);
  readonly cards = signal<LearningPage<LearningCard> | null>(null);
  readonly cardIndex = signal(0);
  readonly revealed = signal(false);
  readonly dueOnly = signal(false);
  private pendingStart: {
    requestId: string;
    lessonId: string | null;
    daily: boolean;
    audience: Audience;
  } | null = null;
  private pendingReview: { eventId: string; questionId: string; remembered: boolean } | null = null;
  readonly paths: [
    { id: Audience; title: string; description: string },
    { id: Audience; title: string; description: string },
    { id: Audience; title: string; description: string },
  ] = [
    { id: 'family', title: 'Children & family', description: 'Short lessons to explore together.' },
    {
      id: 'explore',
      title: 'Exploring Catholicism',
      description: 'A welcoming introduction for teens and adults.',
    },
    {
      id: 'deepen',
      title: 'Growing in my faith',
      description: 'Go deeper into Scripture and Catholic teaching.',
    },
  ];
  readonly sorted = computed(() =>
    [...this.library().items].sort((a, b) => a.position - b.position || a.id.localeCompare(b.id)),
  );
  readonly current = computed(() => this.run()?.questions[this.questionIndex()] ?? null);
  readonly feedback = computed(
    () => this.run()?.answers.find((a) => a.questionId === this.current()?.id) ?? null,
  );
  constructor() {
    effect(() => {
      const owner = this.accountKey();
      untracked(() => {
        this.generation++;
        this.reset();
        if (owner) this.initialize();
      });
    });
  }
  private reset() {
    this.profile.set({});
    this.chosen.set(null);
    this.lesson.set(null);
    this.run.set(null);
    this.cards.set(null);
    this.pendingStart = null;
    this.pendingReview = null;
    this.error.set('');
    this.busy.set(false);
    this.library.set({ items: [], nextCursor: null });
    this.daily.set(null);
  }
  private async perform(work: () => Promise<void>) {
    if (this.busy()) return;
    const generation = this.generation;
    this.busy.set(true);
    this.error.set('');
    try {
      await work();
    } catch (e) {
      if (generation === this.generation)
        this.error.set(
          'We couldn’t finish that request. Your saved progress is safe. Please retry.',
        );
    } finally {
      if (generation === this.generation) this.busy.set(false);
    }
  }
  private async initialize() {
    await this.perform(async () => {
      const generation = this.generation;
      const profile = await this.api.request<LearningProfile>('/me/learn/profile');
      if (generation !== this.generation) return;
      this.profile.set(profile);
      if (profile.audience) await this.fetchLibrary(false);
    });
  }
  choose(path: Audience) {
    this.chosen.set(path);
    this.assessing.set(false);
  }
  pathTitle() {
    return this.paths.find((p) => p.id === this.profile().audience)?.title ?? '';
  }
  async saveProfile(level: number) {
    const audience = this.chosen();
    if (!audience) return;
    await this.perform(async () => {
      const generation = this.generation;
      const value = { audience, level };
      if (this.accountKey()) await this.api.request('/me/learn/profile', 'PUT', value);
      if (generation !== this.generation) return;
      this.profile.set(value);
      await this.fetchLibrary(false);
    });
  }
  changePath() {
    this.chosen.set(this.profile().audience ?? null);
    this.profile.set({});
    this.assessing.set(false);
  }
  private async fetchLibrary(append: boolean) {
    const generation = this.generation;
    const audience = this.profile().audience;
    if (!audience) return;
    const cursor = append ? this.library().nextCursor : null;
    const prefix = this.accountKey() ? '/me' : '/content';
    const [page, daily] = await Promise.all([
      this.api.request<LearningPage<LearningSummary>>(
        prefix + '/learn/library?audience=' + audience + (cursor ? '&after=' + cursor : ''),
      ),
      this.api.request<LearningDaily>('/content/learn/daily?audience=' + audience),
    ]);
    if (generation !== this.generation) return;
    this.library.set({
      items: append ? [...this.library().items, ...page.items] : page.items,
      nextCursor: page.nextCursor,
    });
    this.daily.set(daily);
  }
  async loadLibrary(append = false) {
    await this.perform(() => this.fetchLibrary(append));
  }
  async openLesson(id: string) {
    await this.perform(async () => {
      const generation = this.generation;
      const l = await this.api.request<LearningLesson>('/content/learn/lessons/' + id);
      if (generation === this.generation) this.lesson.set(l);
    });
  }
  async start(daily: boolean, lessonId: string | null = null) {
    if (!this.accountKey()) {
      this.signIn.emit();
      return;
    }
    await this.perform(async () => {
      const generation = this.generation;
      if (
        !this.pendingStart ||
        this.pendingStart.daily !== daily ||
        this.pendingStart.lessonId !== lessonId
      )
        this.pendingStart = {
          requestId: crypto.randomUUID(),
          daily,
          lessonId,
          audience: this.profile().audience!,
        };
      const r = await this.api.request<LearningRun>('/me/learn/runs', 'POST', this.pendingStart);
      if (generation !== this.generation) return;
      this.run.set(r);
      this.questionIndex.set(
        r.completed
          ? r.questions.length
          : Math.max(
              0,
              r.questions.findIndex((q) => !r.answers.some((a) => a.questionId === q.id)),
            ),
      );
      this.pendingStart = null;
    });
  }
  async answer(selected: number) {
    const r = this.run(),
      q = this.current();
    if (!r || !q || this.feedback()) return;
    await this.perform(async () => {
      const generation = this.generation;
      const next = await this.api.request<LearningRun>(
        '/me/learn/runs/' + r.id + '/answers/' + q.id,
        'POST',
        { selected },
      );
      if (generation === this.generation) this.run.set(next);
    });
  }
  next() {
    this.questionIndex.update((i) => i + 1);
  }
  async leaveRun() {
    this.run.set(null);
    this.lesson.set(null);
    await this.loadLibrary();
  }
  async loadCards(due: boolean) {
    await this.perform(async () => {
      const generation = this.generation;
      const result = due
        ? {
            items: await this.api.request<LearningCard[]>(
              '/me/learn/review?audience=' + this.profile().audience,
            ),
            nextCursor: null,
          }
        : await this.api.request<LearningPage<LearningCard>>(
            '/content/learn/cards?audience=' + this.profile().audience,
          );
      if (generation !== this.generation) return;
      this.cards.set(result);
      this.dueOnly.set(due);
      this.cardIndex.set(0);
      this.revealed.set(false);
    });
  }
  async review(remembered: boolean) {
    const deck = this.cards(),
      card = deck?.items[this.cardIndex()];
    if (!deck || !card) return;
    await this.perform(async () => {
      const generation = this.generation;
      if (this.accountKey()) {
        if (!this.pendingReview)
          this.pendingReview = { eventId: crypto.randomUUID(), questionId: card.id, remembered };
        await this.api.request('/me/learn/review', 'POST', this.pendingReview);
      }
      if (generation !== this.generation) return;
      this.pendingReview = null;
      if (this.cardIndex() + 1 < deck.items.length) this.cardIndex.update((i) => i + 1);
      else if (deck.nextCursor) {
        const page = await this.api.request<LearningPage<LearningCard>>(
          '/content/learn/cards?audience=' + this.profile().audience + '&after=' + deck.nextCursor,
        );
        if (generation !== this.generation) return;
        this.cards.set(page);
        this.cardIndex.set(0);
      } else {
        this.cards.set({ items: [], nextCursor: null });
        this.cardIndex.set(0);
      }
      this.revealed.set(false);
    });
  }
  reviewPending() {
    return this.pendingReview !== null;
  }
  back() {
    if (this.run() || this.lesson() || this.cards()) {
      this.run.set(null);
      this.lesson.set(null);
      this.cards.set(null);
    } else this.close.emit();
  }
  retry() {
    if (this.pendingReview) {
      this.review(this.pendingReview.remembered);
      return;
    }
    if (this.pendingStart) {
      this.start(this.pendingStart.daily, this.pendingStart.lessonId);
      return;
    }
    if (!this.profile().audience && this.accountKey()) this.initialize();
    else if (!this.run() && !this.lesson() && !this.cards()) this.loadLibrary();
    else this.error.set('Retry the same answer or action below.');
  }
}
