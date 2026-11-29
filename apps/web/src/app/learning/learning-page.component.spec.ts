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
  it('offers all three audiences and makes guest self-assessment an advisory choice', async () => {
    expect(fixture.nativeElement.textContent).toContain('Children & family');
    expect(fixture.nativeElement.textContent).toContain('Exploring Catholicism');
    expect(fixture.nativeElement.textContent).toContain('Growing in my faith');
    component.choose('family');
    component.assessing.set(true);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('not a test');
    const save = component.saveProfile(1);
    await flushLibrary();
    await save;
    expect(component.profile()).toEqual({ audience: 'family', level: 1 });
    expect(fixture.nativeElement.textContent).toContain('trusted adult');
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
    expect(fixture.nativeElement.textContent).toContain('Let’s learn this together');
    expect(fixture.nativeElement.textContent).toContain('Jesus taught this prayer.');
    component.next();
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Well done');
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
  it('lets guests reveal flashcards without sending private progress writes', async () => {
    component.choose('family');
    const save = component.saveProfile(1);
    await flushLibrary();
    await save;
    const load = component.loadCards(false);
    http.expectOne(base + '/content/learn/cards?audience=family').flush({
      items: [
        {
          id: 'card-one',
          prompt: 'Question',
          answer: 'Answer',
          explanation: 'Explanation',
          sources: [],
        },
      ],
      nextCursor: null,
    });
    await load;
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).not.toContain('Explanation');
    component.revealed.set(true);
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Explanation');
    await component.review(true);
    expect(component.cards()?.items).toEqual([]);
  });
  it('requires sign-in to start saved learning without inventing a guest score', async () => {
    let requested = false;
    component.signIn.subscribe(() => (requested = true));
    await component.start(true);
    expect(requested).toBe(true);
    expect(component.run()).toBeNull();
  });
});
