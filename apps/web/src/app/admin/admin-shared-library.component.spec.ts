import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { AdminSharedLibraryComponent } from './admin-shared-library.component';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
describe('Shared library Admin', () => {
  let http: HttpTestingController;
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SANCTUARY_API_BASE_URL, useValue: 'https://api.test' },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => http.verify());
  it('explains one shared library without showing transfer or upload-package controls', async () => {
    const fixture = TestBed.createComponent(AdminSharedLibraryComponent);
    fixture.detectChanges();
    const req = http.expectOne('https://api.test/admin-api/shared-library');
    expect(req.request.withCredentials).toBe(true);
    req.flush({ configured: true, active: true, ready: true, entries: 13, history: [] });
    await vi.waitFor(() => expect(fixture.nativeElement.textContent).toContain('13 recordings'));
    expect(fixture.nativeElement.textContent).toContain('No transfers');
    expect(fixture.nativeElement.querySelector('input[type=file]')).toBeNull();
    fixture.destroy();
  });
  it('requires confirmation before one-time initialization', async () => {
    const fixture = TestBed.createComponent(AdminSharedLibraryComponent);
    fixture.detectChanges();
    http
      .expectOne('https://api.test/admin-api/shared-library')
      .flush({ configured: true, active: false, ready: false, canInitialize: true });
    await vi.waitFor(() => expect(fixture.componentInstance.busy).toBe(false));
    await fixture.componentInstance.initialize();
    http.expectNone('https://api.test/admin-api/shared-library/initialize');
    fixture.componentInstance.confirmed = true;
    const pending = fixture.componentInstance.initialize();
    const req = http.expectOne('https://api.test/admin-api/shared-library/initialize');
    expect(req.request.body.confirmation).toBe('COPY EXISTING CONTENT');
    req.flush({ configured: true, active: false, ready: true, entries: 13 });
    await pending;
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain(
      'Original content and user data are unchanged',
    );
    fixture.destroy();
  });
});
