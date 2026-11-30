import {
  Component,
  effect,
  inject,
  input,
  output,
  signal,
  computed,
  untracked,
  OnDestroy,
} from '@angular/core';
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
  styleUrl: './learning.scss',
  template: ` <section
    class="learn journey"
    aria-labelledby="learning-heading"
    [attr.aria-busy]="busy()"
    id="learning-top"
  >
    <button type="button" class="back-link" (click)="back()">
      ← {{ lesson() || run() || cards() ? 'Learning library' : 'Back' }}
    </button>
    @if (error()) {
      <div class="notice" role="alert">
        <strong>Let’s try that again</strong>
        <p>{{ error() }}</p>
        <button type="button" (click)="retry()" [disabled]="busy()">Try again</button>
      </div>
    }
    @if (busy()) {
      <p class="saving" role="status">Saving your place…</p>
    }
    @for (page of [pageKey()]; track page) {
      <div class="page-panel">
        @if (!accountKey()) {
          <article class="learning-cover">
            <img src="learning/hero.jpg" alt="" />
            <div>
              <p class="eyebrow">SANCTUARY · ENGLISH</p>
              <h1 id="learning-heading">Learn Your Faith</h1>
              <p>A little discovery. A deeper faith. A journey that grows with you.</p>
            </div>
          </article>
          <h2>Your next discovery starts here</h2>
          <p>
            Read a little, try a challenge, and remember what matters. Sign in or create your free
            Sanctuary account to begin.
          </p>
          <div class="discovery-steps">
            <div>
              <span aria-hidden="true">✦</span><strong>Discover</strong>
              <p>Short, illustrated lessons</p>
            </div>
            <div>
              <span aria-hidden="true">◇</span><strong>Play</strong>
              <p>Questions that help you grow</p>
            </div>
            <div>
              <span aria-hidden="true">↻</span><strong>Remember</strong>
              <p>Practice at your own pace</p>
            </div>
          </div>
          <button type="button" class="primary" (click)="signIn.emit()">
            Sign in or create an account <span aria-hidden="true">→</span>
          </button>
          <p class="muted">Your progress stays with your Sanctuary account.</p>
        } @else if (!profile().audience) {
          @if (!chosen()) {
            <h1 id="learning-heading">Learn Your Faith</h1>
            <h2>Who are you learning with?</h2>
            <p class="muted">Choose your path. We’ll keep your place as you grow.</p>
            <div class="path-gallery">
              @for (path of paths; track path.id) {
                <button
                  class="path-card"
                  type="button"
                  (click)="choose(path.id)"
                  [disabled]="busy()"
                >
                  <img [src]="'learning/' + path.id + '.jpg'" alt="" /><span class="path-caption"
                    ><strong>{{ path.title }}</strong
                    ><span>{{ path.description }}</span
                    ><span class="path-arrow" aria-hidden="true">→</span></span
                  >
                </button>
              }
            </div>
          } @else {
            <article class="learning-cover">
              <img [src]="imagePath()" alt="" />
              <div>
                <p class="eyebrow">YOUR LEARNING JOURNEY</p>
                <h1 id="learning-heading">{{ chosenTitle() }}</h1>
                <p>Find a comfortable starting point. You can change it anytime.</p>
              </div>
            </article>
            <h2>Where would you like to start?</h2>
            <button class="primary" type="button" (click)="saveProfile(1)" [disabled]="busy()">
              Start with the basics →</button
            ><button
              type="button"
              class="activity-card"
              (click)="assessing.set(true)"
              [disabled]="busy()"
            >
              <span aria-hidden="true">✦</span><strong>Help me find my level</strong>
            </button>
            @if (assessing()) {
              <p>Choose what feels right. This is a starting recommendation, not a test.</p>
              <div class="level-options">
                <button type="button" (click)="saveProfile(1)" [disabled]="busy()">
                  I’m new or learning with a child</button
                ><button type="button" (click)="saveProfile(2)" [disabled]="busy()">
                  I know some foundations</button
                ><button type="button" (click)="saveProfile(3)" [disabled]="busy()">
                  I’m ready to go deeper
                </button>
              </div>
            }
            <button
              type="button"
              class="text-link"
              (click)="chosen.set(null); assessing.set(false)"
            >
              Choose another path
            </button>
          }
        } @else if (run(); as active) {
          <div class="progress-label">
            <strong>{{
              active.mode === 'daily' ? 'Daily discovery' : 'Let’s put it into practice'
            }}</strong
            ><span>{{ active.answers.length }} / {{ active.questions.length }}</span>
          </div>
          <progress [value]="active.answers.length" [max]="active.questions.length"></progress>
          @if (current(); as q) {
            <img class="question-art" [src]="imagePath()" alt="" />
            <h1 id="learning-heading" class="question-title">{{ q.prompt }}</h1>
            <p class="muted">Choose the answer that feels right. Every try helps you learn.</p>
            <div class="choices">
              @for (option of q.options; track $index) {
                <button
                  type="button"
                  class="answer-option"
                  [class.selected-answer]="feedback()?.selected === $index"
                  [class.correct-answer]="feedback()?.correctOption === $index"
                  [disabled]="busy() || !!feedback()"
                  (click)="answer($index)"
                >
                  <span class="answer-letter">{{ letters[$index] }}</span
                  ><span>{{ option }}</span>
                  @if (feedback()?.correctOption === $index) {
                    <span class="answer-check" aria-label="Correct answer">✓</span>
                  }
                </button>
              }
            </div>
            @if (feedback(); as f) {
              <article class="feedback-card" aria-live="polite">
                <span class="feedback-symbol" aria-hidden="true">{{ f.correct ? '✦' : '☀' }}</span>
                <h2>{{ f.correct ? 'Beautifully done!' : 'Here’s something to take with you' }}</h2>
                <p>{{ f.explanation }}</p>
                <details>
                  <summary>Why this answer?</summary>
                  @for (source of f.sources; track source.url) {
                    <a [href]="source.url" target="_blank" rel="noopener noreferrer"
                      >{{ source.title }} ↗</a
                    >
                  }
                </details>
                <button class="primary" type="button" (click)="next()">
                  {{ active.completed ? 'See results' : 'Continue' }} →
                </button>
              </article>
            }
          } @else {
            <article class="learning-cover celebration">
              <img [src]="imagePath()" alt="" />
              <div>
                <p class="eyebrow">A MOMENT WORTH CELEBRATING</p>
                <h1 id="learning-heading">Look how far you’ve come</h1>
                <p>
                  {{ active.score }} of {{ active.questions.length }} answers discovered. Keep the
                  curiosity going—every little step counts.
                </p>
              </div>
            </article>
            <p>Your progress is saved. Come back whenever you’re ready for your next discovery.</p>
            <button class="primary" type="button" (click)="leaveRun()">
              Return to your path →
            </button>
          }
        } @else if (lesson(); as reading) {
          <img class="reading-art" [src]="imagePath()" alt="" />
          <h1 id="learning-heading">{{ reading.title }}</h1>
          <div class="progress-label">
            <strong>Your discovery</strong
            ><span>{{ readingStep() + 1 }} / {{ readingPages().length }}</span>
          </div>
          <progress [value]="readingStep() + 1" [max]="readingPages().length"></progress>
          <article class="reading-page">
            <p class="eyebrow">
              {{ readingStep() === 0 ? '✦ LET’S DISCOVER' : '✦ TAKE A MOMENT' }}
            </p>
            <p>{{ readingPages()[readingStep()] }}</p>
          </article>
          @if (readingStep() + 1 < readingPages().length) {
            <button
              class="primary"
              type="button"
              [disabled]="busy()"
              (click)="goToReadingPage(readingStep() + 1)"
            >
              Keep discovering →
            </button>
          } @else {
            <button
              class="primary"
              type="button"
              [disabled]="busy()"
              (click)="start(false, reading.id)"
            >
              Practice this lesson ✦
            </button>
          }
          @if (readingStep() > 0) {
            <button
              type="button"
              class="text-link"
              [disabled]="busy()"
              (click)="goToReadingPage(readingStep() - 1)"
            >
              ← Previous page
            </button>
          }
          <details>
            <summary>Explore the sources</summary>
            @for (source of reading.sources; track source.url) {
              <a [href]="source.url" target="_blank" rel="noopener noreferrer"
                >{{ source.title }} ↗</a
              >
            }
          </details>
        } @else if (cards(); as deck) {
          <h1 id="learning-heading">A little practice, a lasting memory</h1>
          @if (deck.items[cardIndex()]; as card) {
            <div class="progress-label">
              <strong>Flashcards</strong
              ><span>{{ cardIndex() + 1 }} / {{ deck.items.length }}</span>
            </div>
            <progress [value]="cardIndex() + 1" [max]="deck.items.length"></progress>
            <article class="flashcard" [class.revealed]="revealed()">
              <img [src]="imagePath()" alt="" />
              <div class="flashcard-body">
                <p class="eyebrow">
                  {{ revealed() ? '✦ A DISCOVERY TO REMEMBER' : '✦ WHAT DO YOU THINK?' }}
                </p>
                <h2>{{ revealed() ? card.answer : card.prompt }}</h2>
                @if (revealed()) {
                  <p class="card-explanation">{{ card.explanation }}</p>
                }
                <button type="button" (click)="revealed.set(!revealed())">
                  {{ revealed() ? 'Hide answer' : 'Reveal answer' }} ↻
                </button>
              </div>
            </article>
            @if (revealed()) {
              <h2>How did that feel?</h2>
              <div class="activity-grid">
                <button
                  type="button"
                  [disabled]="busy() || reviewPending()"
                  (click)="review(false)"
                >
                  ↻ Review again</button
                ><button
                  class="primary"
                  type="button"
                  [disabled]="busy() || reviewPending()"
                  (click)="review(true)"
                >
                  Got it ✓
                </button>
              </div>
              <details>
                <summary>Explore the source</summary>
                @for (s of card.sources; track s.url) {
                  <a [href]="s.url" target="_blank" rel="noopener noreferrer">{{ s.title }} ↗</a>
                }
              </details>
            }
          } @else {
            <article class="learning-cover">
              <img [src]="imagePath()" alt="" />
              <div>
                <h2>You’re all caught up</h2>
                <p>
                  A little rest is part of learning, too. Return to your path or come back for
                  another discovery.
                </p>
              </div>
            </article>
            <button class="primary" type="button" (click)="back()">Return to your path →</button>
          }
        } @else {
          <article class="learning-cover">
            <img [src]="imagePath()" alt="" />
            <div>
              <p class="eyebrow">SANCTUARY · ENGLISH</p>
              <h1 id="learning-heading">Learn Your Faith</h1>
              <p>{{ pathTitle() }}</p>
            </div>
          </article>
          <div class="toolbar">
            <h2>Your journey</h2>
            <button class="text-link" type="button" (click)="changePath()" [disabled]="busy()">
              Change path
            </button>
          </div>
          @if (profile().audience === 'family') {
            <p class="muted">
              A little time together can make a lasting difference. Explore with a parent or trusted
              adult.
            </p>
          }
          @if (daily()?.questions?.length === 5) {
            <button class="daily-discovery" type="button" (click)="start(true)" [disabled]="busy()">
              <span
                ><strong>Daily challenge</strong><span>Five questions. A fresh discovery.</span
                ><span>Let’s begin →</span></span
              ><img src="learning/explore.jpg" alt="" />
            </button>
          }
          @if (daily()?.questions?.length === 5) {
            <p class="muted">Daily challenges reset at 00:00 UTC.</p>
          }
          @if (library().items.length) {
            <div class="activity-grid">
              <button
                class="activity-card"
                type="button"
                (click)="loadCards(false)"
                [disabled]="busy()"
              >
                <span aria-hidden="true">▱</span><strong>Flashcards</strong
                ><span>Explore and remember</span></button
              ><button
                class="activity-card"
                type="button"
                (click)="loadCards(true)"
                [disabled]="busy()"
              >
                <span aria-hidden="true">↻</span><strong>Review due cards</strong
                ><span>Strengthen your memory</span>
              </button>
            </div>
          }
          @if (!library().items.length && !busy() && !error()) {
            <article class="card empty-library">
              <h2>A new chapter is on its way</h2>
              <p>
                We’re preparing the first lessons for this path. When they’re ready, this is where
                your discoveries will begin.
              </p>
              <div class="discovery-steps">
                <div>
                  <span aria-hidden="true">✦</span><strong>Read</strong>
                  <p>One idea at a time</p>
                </div>
                <div>
                  <span aria-hidden="true">◇</span><strong>Try</strong>
                  <p>Learn with each answer</p>
                </div>
                <div>
                  <span aria-hidden="true">↻</span><strong>Grow</strong>
                  <p>Return at your own pace</p>
                </div>
              </div>
            </article>
          }
          <div class="lesson-journey">
            @for (item of sorted(); track item.id; let index = $index) {
              <button
                type="button"
                class="lesson-stop"
                (click)="openLesson(item.id)"
                [disabled]="busy()"
              >
                <span class="lesson-marker" [class.completed]="item.completed" aria-hidden="true">{{
                  item.completed ? '✓' : index + 1
                }}</span
                ><span
                  ><span class="eyebrow">{{ item.unitTitle }} · Chapter {{ index + 1 }}</span
                  ><strong>{{ item.title }}</strong
                  ><span>{{ item.summary }}</span
                  ><span class="lesson-invitation">{{
                    item.completed
                      ? 'Explore again'
                      : item.level === profile().level
                        ? 'A good place to start'
                        : 'Discover this lesson'
                  }}</span></span
                ><span aria-hidden="true">›</span>
              </button>
            }
          </div>
          @if (library().nextCursor) {
            <button type="button" [disabled]="busy()" (click)="loadLibrary(true)">
              More lessons ↓
            </button>
          }
        }
      </div>
    }
  </section>`,
})
export class LearningPageComponent implements OnDestroy {
  accountKey = input('');
  close = output<void>();
  signIn = output<void>();
  private api = inject(LearningApi);
  private generation = 0;
  private retryWork: (() => Promise<void>) | null = null;
  private pendingCardsPage: { audience: Audience; cursor: string } | null = null;
  readonly busy = signal(false);
  readonly error = signal('');
  readonly profile = signal<LearningProfile>({});
  readonly chosen = signal<Audience | null>(null);
  readonly letters = ['A', 'B', 'C', 'D'];
  readonly readingStep = signal(0);
  private pendingReadingStep: number | null = null;
  readonly readingPages = computed(
    () =>
      this.lesson()
        ?.reading.trim()
        .split(/\n\s*\n/)
        .filter(Boolean) ?? [],
  );
  readonly pageKey = computed(() => {
    if (!this.accountKey()) return 'members';
    const run = this.run(),
      lesson = this.lesson();
    if (run) return 'run:' + run.id + ':' + this.questionIndex();
    if (lesson) return 'reading:' + lesson.id + ':' + this.readingStep();
    if (this.cards()) return 'cards:' + this.cardIndex();
    return this.profile().audience ? 'library' : 'onboarding:' + this.chosen();
  });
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
    {
      id: 'family',
      title: 'Children & family',
      description: 'Discover the faith together, one small adventure at a time.',
    },
    {
      id: 'explore',
      title: 'Exploring Catholicism',
      description: 'A welcoming place to ask, discover, and begin.',
    },
    {
      id: 'deepen',
      title: 'Growing in my faith',
      description: 'Find fresh meaning in Scripture and Catholic teaching.',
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
    this.readingStep.set(0);
    this.pendingReadingStep = null;
    this.run.set(null);
    this.cards.set(null);
    this.pendingStart = null;
    this.pendingReview = null;
    this.pendingCardsPage = null;
    this.retryWork = null;
    this.error.set('');
    this.busy.set(false);
    this.library.set({ items: [], nextCursor: null });
    this.daily.set(null);
  }
  private async perform(work: () => Promise<void>) {
    if (!this.accountKey()) {
      this.signIn.emit();
      return;
    }
    if (this.busy()) return;
    const generation = this.generation;
    this.busy.set(true);
    this.retryWork = work;
    this.error.set('');
    try {
      await work();
      if (generation === this.generation) this.retryWork = null;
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
    this.revealTop();
  }
  imagePath() {
    return 'learning/' + (this.profile().audience ?? this.chosen() ?? 'hero') + '.jpg';
  }
  chosenTitle() {
    return this.paths.find((p) => p.id === this.chosen())?.title ?? 'Your learning journey';
  }
  private revealTop() {
    queueMicrotask(() =>
      document
        .getElementById('learning-top')
        ?.scrollIntoView?.({ block: 'start', behavior: 'auto' }),
    );
  }
  async goToReadingPage(step: number) {
    const lesson = this.lesson();
    if (!lesson || step < 0 || step >= this.readingPages().length || this.busy()) return;
    this.pendingReadingStep = step;
    await this.perform(async () => {
      const g = this.generation;
      await this.api.request('/me/learn/reading', 'POST', { lessonId: lesson.id, step });
      if (g === this.generation) {
        this.readingStep.set(step);
        this.pendingReadingStep = null;
        this.revealTop();
      }
    });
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
    this.abandonActivity();
    this.chosen.set(null);
    this.profile.set({});
    this.assessing.set(false);
  }
  private async fetchLibrary(append: boolean) {
    const generation = this.generation;
    const audience = this.profile().audience;
    if (!audience) return;
    const cursor = append ? this.library().nextCursor : null;
    const prefix = '/me';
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
      if (generation !== this.generation) return;
      await this.api.request('/me/learn/reading', 'POST', { lessonId: id, step: 0 });
      if (generation === this.generation) {
        this.readingStep.set(0);
        this.lesson.set(l);
        this.revealTop();
      }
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
    this.revealTop();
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
    if (this.pendingCardsPage) {
      await this.perform(() => this.fetchCardsPage());
      return;
    }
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
        this.pendingCardsPage = { audience: this.profile().audience!, cursor: deck.nextCursor };
        await this.fetchCardsPage();
        if (generation !== this.generation) return;
      } else {
        this.cards.set({ items: [], nextCursor: null });
        this.cardIndex.set(0);
      }
      this.revealed.set(false);
    });
  }
  private async fetchCardsPage() {
    const pending = this.pendingCardsPage;
    if (!pending) return;
    const generation = this.generation;
    const page = await this.api.request<LearningPage<LearningCard>>(
      '/content/learn/cards?audience=' + pending.audience + '&after=' + pending.cursor,
    );
    if (generation !== this.generation) return;
    this.cards.set(page);
    this.cardIndex.set(0);
    this.revealed.set(false);
    this.pendingCardsPage = null;
  }
  private abandonActivity() {
    this.generation++;
    this.busy.set(false);
    this.error.set('');
    this.retryWork = null;
    this.pendingStart = null;
    this.pendingReview = null;
    this.pendingReadingStep = null;
    this.pendingCardsPage = null;
  }
  ngOnDestroy() {
    this.abandonActivity();
  }
  reviewPending() {
    return this.pendingReview !== null || this.pendingCardsPage !== null;
  }
  back() {
    this.abandonActivity();
    if (this.run() || this.lesson() || this.cards()) {
      this.run.set(null);
      this.lesson.set(null);
      this.cards.set(null);
    } else if (!this.profile().audience && this.chosen()) {
      this.chosen.set(null);
      this.assessing.set(false);
    } else this.close.emit();
    this.revealTop();
  }
  retry() {
    if (this.pendingCardsPage) {
      this.perform(() => this.fetchCardsPage());
      return;
    }
    if (this.retryWork) {
      this.perform(this.retryWork);
      return;
    }
    if (this.pendingReadingStep !== null) {
      this.goToReadingPage(this.pendingReadingStep);
      return;
    }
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
