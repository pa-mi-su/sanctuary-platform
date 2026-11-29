import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AdminLearningComponent } from './admin-learning.component';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
const base = 'https://learning.sanctuary.invalid/admin-api/learning';
const settle = () => new Promise((resolve) => setTimeout(resolve, 0));
const row = {
  id: 'lesson-one',
  revision: 1,
  editVersion: 1,
  state: 'draft',
  reviewedBy: null,
  questionIds: [],
  lesson: {
    slug: 'example',
    title: 'A lesson',
    summary: 'Summary',
    audience: 'family',
    unitKey: 'foundations',
    unitTitle: 'Foundations',
    position: 1,
    level: 1,
    reading: 'A reading',
    sources: [{ title: 'Source', url: 'https://www.vatican.va' }],
    questions: [1, 2, 3].map((i) => ({
      key: 'question-' + i,
      prompt: 'Question ' + i,
      options: ['First', 'Second'],
      correctOption: 0,
      explanation: 'Explanation',
      sources: [{ title: 'Source', url: 'https://www.vatican.va' }],
    })),
  },
};
describe('Learning editorial safeguards', () => {
  let component: AdminLearningComponent;
  let http: HttpTestingController;
  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SANCTUARY_API_BASE_URL, useValue: 'https://learning.sanctuary.invalid' },
      ],
    });
    const fixture = TestBed.createComponent(AdminLearningComponent);
    component = fixture.componentInstance;
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne(base + '/lessons?page=0').flush([row]);
    await settle();
    http.expectOne(base + '/daily').flush([]);
    await settle();
  });
  afterEach(() => http.verify());
  it('keeps unsaved work on a stale edit and sends cookie-backed admin headers', async () => {
    component.edit(structuredClone(row));
    component.draft!.reading = 'Changed reading';
    component.reason = 'Correct a lesson';
    const save = component.save();
    const request = http.expectOne(base + '/lessons/lesson-one');
    expect(request.request.method).toBe('PUT');
    expect(request.request.withCredentials).toBe(true);
    expect(request.request.headers.get('X-Sanctuary-Admin')).toBe('1');
    expect(request.request.body.expectedVersion).toBe(1);
    request.flush(
      { message: 'Reload the current draft.' },
      { status: 409, statusText: 'Conflict' },
    );
    await save;
    expect(component.hasDraft()).toBe(true);
    expect(component.draft!.reading).toBe('Changed reading');
    expect(component.notice()).toContain('Reload');
  });
  it('requires review and a saved draft before publishing and updates the list afterward', async () => {
    component.edit(structuredClone(row));
    component.reason = 'Reviewed accuracy and sources';
    component.reviewed = false;
    component.publish();
    http.expectNone(base + '/lessons/lesson-one/publish');
    component.reviewed = true;
    component.draft!.title = 'Unsaved edit';
    component.publish();
    http.expectNone(base + '/lessons/lesson-one/publish');
    component.draft!.title = row.lesson.title;
    const publish = component.publish();
    const request = http.expectOne(base + '/lessons/lesson-one/publish');
    expect(request.request.body).toEqual({
      expectedVersion: 1,
      reviewed: true,
      reason: 'Reviewed accuracy and sources',
    });
    request.flush({
      ...row,
      state: 'published',
      editVersion: 2,
      reviewedBy: 'editor',
      questionIds: ['one', 'two', 'three'],
    });
    await publish;
    expect(component.editing!.state).toBe('published');
    expect(component.rows()[0].state).toBe('published');
    expect(component.rows()[0].questionIds.length).toBe(3);
    expect(component.hasDraft()).toBe(false);
  });
  it('publishes an explicit five-question audience schedule and reloads coverage', async () => {
    component.selected = ['one', 'two', 'three', 'four', 'five'];
    component.day = '2026-12-01';
    component.dailyAudience = 'family';
    component.scheduleReason = 'Reviewed family challenge';
    const save = component.schedule();
    const request = http.expectOne(base + '/daily');
    expect(request.request.body.questionIds).toHaveLength(5);
    expect(request.request.body.audience).toBe('family');
    request.flush(null);
    await settle();
    http
      .expectOne(base + '/daily')
      .flush([
        {
          day: '2026-12-01',
          audience: 'family',
          questionIds: ['one', 'two', 'three', 'four', 'five'],
        },
      ]);
    await save;
    expect(component.selected).toEqual([]);
    expect(component.schedules()).toHaveLength(1);
  });
});
