import { TestBed, ComponentFixture } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { LearningPageComponent } from './learning-page.component';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
const base = 'https://learning.sanctuary.invalid';
const settle = () => new Promise((resolve) => setTimeout(resolve, 0));
const question = {
  id: 'question-one',
  prompt: 'Who taught this prayer?',
  options: ['Jesus', 'Moses'],
};
const lesson = {
  id: 'lesson-one',
  slug: 'example',
  title: 'A lesson',
  summary: 'Learn together',
  audience: 'family',
  unitKey: 'foundations',
  unitTitle: 'Foundations',
  position: 1,
  level: 1,
  completed: false,
};
const daily = { day: '2026-11-29', resetsAt: '2026-11-30T00:00:00Z', questions: [] };
const run = {
  id: 'run-one',
  mode: 'lesson',
  lessonId: 'lesson-one',
  day: null,
  questions: [question],
  answers: [],
  score: 0,
  completed: false,
};
describe('Learning lifecycle', () => {
  let fixture: ComponentFixture<LearningPageComponent>;
  let component: LearningPageComponent;
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SANCTUARY_API_BASE_URL, useValue: base },
      ],
    });
    fixture = TestBed.createComponent(LearningPageComponent);
    component = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    TestBed.tick();
  });
  afterEach(() => http.verify());
  async function flushLibrary(audience = 'family', authenticated = false, items = [lesson]) {
    http
      .expectOne(
        base + (authenticated ? '/me' : '/content') + '/learn/library?audience=' + audience,
      )
      .flush({ items, nextCursor: null });
    http.expectOne(base + '/content/learn/daily?audience=' + audience).flush(daily);
    await settle();
    fixture.detectChanges();
  }
  async function signedIn() {
    fixture.componentRef.setInput('accountKey', 'owner-one');
    fixture.detectChanges();
    TestBed.tick();
    http.expectOne(base + '/me/learn/profile').flush({ audience: 'family', level: 1 });
    await settle();
    await flushLibrary('family', true);
  }
  it('gates the entire learning library for guests without requesting content', async () => {
    expect(fixture.nativeElement.textContent).toContain('Sign in or create an account');
    expect(fixture.nativeElement.textContent).not.toContain('Who are you learning with?');
    let requested = 0;
    component.signIn.subscribe(() => requested++);
    await component.openLesson('lesson-one');
    await component.loadCards(false);
    expect(requested).toBe(2);
    expect(component.lesson()).toBeNull();
  });
  it('offers all three illustrated paths after authentication', async () => {
    fixture.componentRef.setInput('accountKey', 'owner-one');
    fixture.detectChanges();
    TestBed.tick();
    http.expectOne(base + '/me/learn/profile').flush({});
    await settle();
    fixture.detectChanges();
    for (const title of ['Children & family', 'Exploring Catholicism', 'Growing in my faith'])
      expect(fixture.nativeElement.textContent).toContain(title);
    expect(fixture.nativeElement.querySelectorAll('.path-card img').length).toBe(3);
  });
  it('saves a changed path without deleting completion history', async () => {
    await signedIn();
    component.changePath();
    component.choose('deepen');
    const save = component.saveProfile(3);
    const request = http.expectOne(base + '/me/learn/profile');
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ audience: 'deepen', level: 3 });
    request.flush({ audience: 'deepen', level: 3 });
    await settle();
    await flushLibrary('deepen', true, []);
    await save;
    expect(component.profile().audience).toBe('deepen');
  });
  it('reuses the same start UUID after an uncertain network failure', async () => {
    await signedIn();
    const start = component.start(false, 'lesson-one');
    const first = http.expectOne(base + '/me/learn/runs');
    const body = first.request.body;
    first.flush({}, { status: 503, statusText: 'Offline' });
    await start;
    const retry = component.start(false, 'lesson-one');
    const next = http.expectOne(base + '/me/learn/runs');
    expect(next.request.body).toEqual(body);
    next.flush(run);
    await retry;
    expect(component.run()?.id).toBe('run-one');
  });
  it('waits for server feedback, prevents duplicate submissions and shows the explanation', async () => {
    await signedIn();
    const start = component.start(false, 'lesson-one');
    http.expectOne(base + '/me/learn/runs').flush(run);
    await start;
    const save = component.answer(1);
    await component.answer(0);
    const request = http.expectOne(base + '/me/learn/runs/run-one/answers/question-one');
    expect(request.request.body).toEqual({ selected: 1 });
    request.flush({
      ...run,
      completed: true,
      answers: [
        {
          questionId: question.id,
          selected: 1,
          correctOption: 0,
          correct: false,
          explanation: 'Jesus taught this prayer.',
          sources: [],
        },
      ],
    });
    await save;
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Here’s something to take with you');
    expect(fixture.nativeElement.textContent).toContain('Jesus taught this prayer.');
    component.next();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('discovery');
  });
  it('ignores an earlier account’s delayed response', async () => {
    fixture.componentRef.setInput('accountKey', 'owner-one');
    fixture.detectChanges();
    TestBed.tick();
    const old = http.expectOne(base + '/me/learn/profile');
    fixture.componentRef.setInput('accountKey', 'owner-two');
    fixture.detectChanges();
    TestBed.tick();
    http.expectOne(base + '/me/learn/profile').flush({});
    await settle();
    old.flush({ audience: 'deepen', level: 3 });
    await settle();
    expect(component.profile()).toEqual({});
    expect(component.run()).toBeNull();
    expect(component.library().items).toEqual([]);
  });
  it('filters due cards by path and retries the original review event exactly once', async () => {
    await signedIn();
    const load = component.loadCards(true);
    http.expectOne(base + '/me/learn/review?audience=family').flush([
      {
        id: 'card-one',
        prompt: 'Question',
        answer: 'Answer',
        explanation: 'Explanation',
        sources: [],
      },
    ]);
    await load;
    component.revealed.set(true);
    const review = component.review(true);
    const first = http.expectOne(base + '/me/learn/review');
    const body = first.request.body;
    first.flush({}, { status: 503, statusText: 'Offline' });
    await review;
    expect(component.reviewPending()).toBe(true);
    const retry = component.review(true);
    const second = http.expectOne(base + '/me/learn/review');
    expect(second.request.body).toEqual(body);
    second.flush({ questionId: 'card-one', stage: 0, dueAt: '2026-11-30T12:00:00Z' });
    await retry;
    expect(component.reviewPending()).toBe(false);
    expect(component.cards()?.items).toEqual([]);
  });
  it('records each reading page and exposes practice only on the last page', async () => {
    await signedIn();
    const open = component.openLesson('lesson-one');
    http.expectOne(base + '/content/learn/lessons/lesson-one').flush({
      id: 'lesson-one',
      title: 'A lesson',
      reading: 'First idea.\n\nSecond idea.',
      sources: [],
      questions: [question],
    });
    await settle();
    const first = http.expectOne(base + '/me/learn/reading');
    expect(first.request.body).toEqual({ lessonId: 'lesson-one', step: 0 });
    first.flush({ highestStep: 0, totalSteps: 2 });
    await open;
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('Practice this lesson');
    const next = component.goToReadingPage(1);
    http.expectOne(base + '/me/learn/reading').flush({ highestStep: 1, totalSteps: 2 });
    await next;
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Second idea.');
    expect(fixture.nativeElement.textContent).toContain('Practice this lesson');
  });
  it('requires sign-in to start saved learning without inventing a guest score', async () => {
    let requested = false;
    component.signIn.subscribe(() => (requested = true));
    await component.start(true);
    expect(requested).toBe(true);
    expect(component.run()).toBeNull();
  });

  it('discards a failed review when leaving a deck', async () => {
    await signedIn();
    const card = (id: string) => ({
      id,
      prompt: id,
      answer: 'Answer',
      explanation: 'Explanation',
      sources: [],
    });
    const firstLoad = component.loadCards(false);
    http
      .expectOne(base + '/content/learn/cards?audience=family')
      .flush({ items: [card('old-card')], nextCursor: null });
    await firstLoad;
    const failed = component.review(true);
    http.expectOne(base + '/me/learn/review').flush({}, { status: 503, statusText: 'Offline' });
    await failed;
    component.back();
    const secondLoad = component.loadCards(false);
    http
      .expectOne(base + '/content/learn/cards?audience=family')
      .flush({ items: [card('new-card')], nextCursor: null });
    await secondLoad;
    expect(component.reviewPending()).toBe(false);
    const save = component.review(false);
    const request = http.expectOne(base + '/me/learn/review');
    expect(request.request.body.questionId).toBe('new-card');
    expect(request.request.body.remembered).toBe(false);
    request.flush({});
    await save;
  });
  it('ignores an in-flight lesson-start response after Back', async () => {
    await signedIn();
    component.lesson.set({
      id: 'lesson-one',
      title: 'Example',
      reading: 'Paragraph',
      sources: [],
      questions: [question],
    });
    const start = component.start(false, 'lesson-one');
    const request = http.expectOne(base + '/me/learn/runs');
    component.back();
    request.flush(run);
    await start;
    expect(component.run()).toBeNull();
    expect(component.busy()).toBe(false);
  });
  it('retries a failed next-card page without another review write', async () => {
    await signedIn();
    const load = component.loadCards(false);
    http
      .expectOne(base + '/content/learn/cards?audience=family')
      .flush({
        items: [{ id: 'card-one', prompt: 'Q', answer: 'A', explanation: 'E', sources: [] }],
        nextCursor: 'page-two',
      });
    await load;
    const review = component.review(true);
    http.expectOne(base + '/me/learn/review').flush({});
    await settle();
    http
      .expectOne(base + '/content/learn/cards?audience=family&after=page-two')
      .flush({}, { status: 503, statusText: 'Offline' });
    await review;
    component.retry();
    await settle();
    http.expectNone(base + '/me/learn/review');
    http
      .expectOne(base + '/content/learn/cards?audience=family&after=page-two')
      .flush({ items: [], nextCursor: null });
    await settle();
    expect(component.cards()?.items).toEqual([]);
    expect(component.reviewPending()).toBe(false);
  });
  it('retries the original submitted answer after an uncertain response', async () => {
    await signedIn();
    component.run.set(run);
    const answer = component.answer(1);
    http
      .expectOne(base + '/me/learn/runs/run-one/answers/question-one')
      .flush({}, { status: 503, statusText: 'Offline' });
    await answer;
    component.retry();
    const retried = http.expectOne(base + '/me/learn/runs/run-one/answers/question-one');
    expect(retried.request.body).toEqual({ selected: 1 });
    retried.flush(run);
    await settle();
    expect(component.error()).toBe('');
  });
});
