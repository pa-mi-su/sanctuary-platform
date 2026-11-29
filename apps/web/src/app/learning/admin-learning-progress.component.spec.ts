import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { AdminLearningProgressComponent } from './admin-learning-progress.component';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
const base = 'https://admin.sanctuary.invalid/admin-api/learning/progress';
const overview = {
  accounts: 1,
  activeLearners: 1,
  lessonAttempts: 2,
  lessonCompletions: 1,
  dailyCompletions: 0,
  answers: 5,
  accuracy: 80,
  reviewEvents: 2,
  publishedLessons: 3,
  activity: [],
  questions: [],
};
const user = {
  userId: 'owner',
  name: 'Test learner',
  email: 'learner@example.invalid',
  audience: 'family',
  level: 1,
  lessonAttempts: 2,
  completedLessons: 1,
  dailyAttempts: 0,
  completedDailies: 0,
  answers: 5,
  correctAnswers: 4,
  accuracy: 80,
  reviewCards: 3,
  dueCards: 1,
  reviewEvents: 2,
  readingLessons: 1,
  lastActivity: null,
};
describe('Protected learning reports', () => {
  let http: HttpTestingController;
  let fixture: ReturnType<typeof TestBed.createComponent<AdminLearningProgressComponent>>;
  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SANCTUARY_API_BASE_URL, useValue: 'https://admin.sanctuary.invalid' },
      ],
    });
    fixture = TestBed.createComponent(AdminLearningProgressComponent);
    http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne(base + '/overview').flush(overview);
    http.expectOne(base + '/learners').flush({ items: [user], nextCursor: 'next' });
    await new Promise((r) => setTimeout(r, 0));
    fixture.detectChanges();
  });
  afterEach(() => http.verify());
  it('loads account records through the admin cookie boundary and bounds pagination', async () => {
    const p = fixture.componentInstance.nextLearners();
    const req = http.expectOne(base + '/learners?query=&after=next');
    expect(req.request.withCredentials).toBe(true);
    expect(req.request.headers.get('X-Sanctuary-Admin')).toBe('1');
    expect(req.request.headers.get('X-Sanctuary-Admin-Client')).toBe('cookie-v2');
    req.flush({ items: [], nextCursor: null });
    await p;
    expect(fixture.componentInstance.learners().nextCursor).toBeNull();
  });
  it('shows per-account reading, attempts and reviews without treating views as mastery', async () => {
    const p = fixture.componentInstance.select('owner');
    http.expectOne(base + '/learners/owner').flush(user);
    for (const kind of ['attempts', 'reading', 'reviews'])
      http.expectOne(base + '/learners/owner/' + kind).flush({ items: [], nextCursor: null });
    await p;
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Unique lessons completed');
    expect(fixture.nativeElement.textContent).toContain('does not measure comprehension');
    expect(fixture.nativeElement.textContent).toContain('No attempts yet.');
  });
  it('expires the admin session on a rejected request', async () => {
    let expired = false;
    fixture.componentInstance.sessionExpired.subscribe(() => (expired = true));
    const p = fixture.componentInstance.search();
    http
      .expectOne(base + '/learners?query=')
      .flush({}, { status: 401, statusText: 'Unauthorized' });
    await p;
    expect(expired).toBe(true);
    expect(fixture.componentInstance.error()).toContain('Could not load');
  });
});
