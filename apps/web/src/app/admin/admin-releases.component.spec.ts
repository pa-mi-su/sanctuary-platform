import { ChangeDetectorRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AdminReleasesComponent } from './admin-releases.component';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
const base = 'https://api.example.org/admin-api/releases';
describe('Admin content releases', () => {
  let component: AdminReleasesComponent, http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: ChangeDetectorRef, useValue: { markForCheck: vi.fn() } },
        { provide: SANCTUARY_API_BASE_URL, useValue: 'https://api.example.org' },
      ],
    });
    component = TestBed.runInInjectionContext(() => new AdminReleasesComponent());
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => {
    component.ngOnDestroy();
    http.verify();
  });
  it('renders library results when the asynchronous load completes', async () => {
    const fixture = TestBed.createComponent(AdminReleasesComponent);
    fixture.detectChanges();
    http
      .expectOne(base + '/library')
      .flush({
        items: [
          {
            id: 'one',
            title: 'Keeper of the Night',
            kind: 'scripture',
            status: 'draft',
            has_audio: false,
          },
        ],
      });
    http.expectOne(base).flush({ items: [] });
    await vi.waitFor(() => expect(fixture.nativeElement.textContent).toContain('Keeper of the Night'));
    expect(fixture.nativeElement.textContent).not.toContain('Loading releases…');
    fixture.destroy();
  });
  it('loads source selection with cookie-only Admin headers', async () => {
    component.ngOnInit();
    const req = http.expectOne(base + '/library');
    expect(req.request.withCredentials).toBe(true);
    expect(req.request.headers.get('X-Sanctuary-Admin')).toBe('1');
    expect(req.request.headers.has('Authorization')).toBe(false);
    req.flush({ items: [{ id: 'one' }, { id: 'two' }] });
    http.expectOne(base).flush({ items: [] });
    await Promise.resolve();
    await Promise.resolve();
    component.selectAll();
    expect(component.selected).toEqual(['one', 'two']);
    component.toggle('one');
    expect(component.selected).toEqual(['two']);
  });
  it('requires an explicit review confirmation and reason before apply', async () => {
    component.review = { id: 'release-1', state: 'preview' };
    await component.act();
    http.expectNone(base + '/release-1/apply');
    component.confirmed = true;
    component.reason = 'Reviewed DEV library';
    const pending = component.act();
    const req = http.expectOne(base + '/release-1/apply');
    expect(req.request.body).toEqual({ reason: 'Reviewed DEV library' });
    req.flush({ id: 'release-1', state: 'applied' });
    await Promise.resolve();
    await Promise.resolve();
    http.expectOne(base + '/library').flush({ items: [] });
    http.expectOne(base).flush({ items: [] });
    await pending;
    expect(component.confirmed).toBe(false);
    expect(component.review?.['state']).toBe('applied');
  });
  it('shows conflicts and keeps the preview without claiming success', async () => {
    component.review = { id: 'release-1', state: 'preview' };
    component.confirmed = true;
    component.reason = 'Review this release';
    const pending = component.act();
    http
      .expectOne(base + '/release-1/apply')
      .flush(
        { message: 'Content changed after preview.' },
        { status: 409, statusText: 'Conflict' },
      );
    await pending;
    expect(component.error).toBe(true);
    expect(component.message).toContain('Content changed');
    expect(component.review?.['state']).toBe('preview');
  });
  it('uses rollback only for applied releases', async () => {
    component.review = { id: 'release-1', state: 'applied' };
    component.confirmed = true;
    component.reason = 'Restore prior content';
    const pending = component.act();
    http
      .expectOne(base + '/release-1/rollback')
      .flush(
        { message: 'A recording changed after this release.' },
        { status: 409, statusText: 'Conflict' },
      );
    await pending;
    expect(component.error).toBe(true);
  });
});
