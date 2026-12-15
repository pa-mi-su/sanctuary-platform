import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AdminPageComponent, ADMIN_IDLE_MS } from './admin-page.component';
import { ADMIN_QR_ENCODER, authenticatorUri } from './admin-qr';
import { ADMIN_IMAGE_PREPARER } from './admin-images';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';

const base = 'https://api.example.org/admin-api';
const info = () => ({
  email: 'owner@example.test',
  expiresAt: new Date(Date.now() + 24 * 60 * 60_000).toISOString(),
  idleHours: 8,
  maximumHours: 24,
});
const content = () => ({
  values: {
    id: 'saint-1',
    slug: 'saint-1',
    name_en: 'Saint Example',
    biography_en: 'Original biography',
    image_url: 'https://example.org/old.jpg',
  },
  version: 'v1',
  links: { tags: [], intentions: ['7'], patronages: [] },
  related: { intentions: [{ id: '7', title: 'Peace' }], patronages: [] },
});

describe('Admin workspace behavior', () => {
  let component: AdminPageComponent;
  let http: HttpTestingController;
  let encoder: ReturnType<typeof vi.fn>;
  beforeEach(() => {
    encoder = vi.fn().mockResolvedValue('data:image/png;base64,synthetic');
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: SANCTUARY_API_BASE_URL, useValue: 'https://api.example.org' },
        { provide: ADMIN_QR_ENCODER, useValue: encoder },
        { provide: ADMIN_IMAGE_PREPARER, useValue: (file: File) => Promise.resolve(file) },
      ],
    });
    component = TestBed.runInInjectionContext(() => new AdminPageComponent());
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => {
    component.ngOnDestroy();
    http.verify();
    vi.useRealTimers();
  });
  async function edit() {
    component.entity = 'saints';
    const pending = component.edit({ id: 'saint-1' });
    await Promise.resolve();
    http.expectOne(base + '/content/saints/saint-1').flush(content());
    await pending;
  }
  it('renders QR locally with issuer, correct label and a synthetic secret', async () => {
    component.email = 'owner@example.test';
    component.password = 'not-a-real-password';
    const pending = component.login();
    const request = http.expectOne(base + '/login');
    expect(request.request.withCredentials).toBe(true);
    expect(request.request.headers.has('Authorization')).toBe(false);
    request.flush({ challenge: 'challenge', secret: 'JBSWY3DPEHPK3PXP', mode: 'enroll' });
    await pending;
    const uri = new URL(encoder.mock.calls[0][0]);
    expect(uri.protocol).toBe('otpauth:');
    expect(uri.searchParams.get('secret')).toBe('JBSWY3DPEHPK3PXP');
    expect(uri.searchParams.get('issuer')).toBe('Sanctuary');
    expect(decodeURIComponent(uri.pathname)).toContain('owner@example.test');
    expect(component.qrCode()).toContain('data:image/png');
    expect(component.password).toBe('');
    expect(component.signedIn()).toBe(false);
    component.restart();
    expect(component.qrCode()).toBe('');
    expect(component.secret).toBe('');
  });
  it('checks all password requirements and the confirmation independently', () => {
    component.newPassword = 'short';
    expect(component.passwordReady()).toBe(false);
    expect(
      component.passwordChecks().find((check) => check.label === 'A lowercase letter')?.met,
    ).toBe(true);
    component.newPassword = 'ExamplePassword123!';
    component.confirmPassword = 'different';
    expect(component.passwordReady()).toBe(false);
    component.confirmPassword = component.newPassword;
    expect(component.passwordReady()).toBe(true);
  });
  it('does not warn when an existing item was only opened', async () => {
    await edit();
    expect(component.isDirty()).toBe(false);
    const pending = component.navigate('audit');
    await Promise.resolve();
    expect(component.dialog).toBeNull();
    http.expectOne(base + '/audit?page=0&q=&entity=').flush({ items: [], hasMore: false });
    await pending;
  });
  it('warns only for real changes, preserves work on cancel, and recognizes a reverted edit', async () => {
    await edit();
    component.values!['biography_en'] = 'Changed';
    expect(component.isDirty()).toBe(true);
    const pending = component.navigate('audit');
    expect(component.dialog).toBe('discard');
    component.decideDiscard(false);
    await pending;
    expect(component.values!['biography_en']).toBe('Changed');
    component.values!['biography_en'] = 'Original biography';
    expect(component.isDirty()).toBe(false);
  });
  it('does not treat tag/relationship ordering or a shared display-name update as edits', async () => {
    await edit();
    component.terms['intentions']['7']['title'] = 'Corrected name';
    expect(component.isDirty()).toBe(false);
    component.unlink('intentions', '7');
    expect(component.isDirty()).toBe(true);
    component.links['intentions'] = ['7'];
    expect(component.isDirty()).toBe(false);
  });
  it('keeps picker changes local until Apply and never deletes a shared record on unlink', async () => {
    await edit();
    const pending = component.openPicker('intentions');
    http.expectOne(base + '/content/intentions?q=&page=0').flush({
      items: [
        { id: '7', title: 'Peace' },
        { id: '8', title: 'Family' },
      ],
      hasMore: false,
    });
    await pending;
    component.togglePicker('8', true);
    expect(component.links['intentions']).toEqual(['7']);
    component.applyTerms();
    expect(component.links['intentions']).toEqual(['7', '8']);
    component.unlink('intentions', '7');
    expect(component.links['intentions']).toEqual(['8']);
    expect(component.terms['intentions']['7']['title']).toBe('Peace');
  });
  it('creates a shared term without publishing the parent or losing existing selections', async () => {
    await edit();
    component.pickerKind = 'intentions';
    component.pickerSelection = ['7'];
    component.dialog = 'terms';
    component.termDraft = { label_en: 'Teachers', label_es: 'Docentes', label_pl: 'Nauczyciele' };
    component.termReason = 'Add teachers intention';
    const pending = component.saveTerm();
    const request = http.expectOne(base + '/terms/intentions');
    expect(request.request.body.reason).toBe('Add teachers intention');
    request.flush({ values: { id: 9, label_en: 'Teachers' }, version: 'term-v1' });
    await pending;
    expect(component.links['intentions']).toEqual(['7']);
    expect(component.pickerSelection).toEqual(['7', '9']);
    component.applyTerms();
    expect(component.links['intentions']).toEqual(['7', '9']);
  });
  it('uploads using multipart, previews the replacement and leaves publication explicit', async () => {
    await edit();
    const file = new File(['synthetic'], 'portrait.png', { type: 'image/png' });
    const input = { files: [file], value: 'portrait.png' };
    const pending = component.uploadImage({ target: input } as unknown as Event);
    await Promise.resolve();
    const request = http.expectOne(base + '/images');
    expect(request.request.body instanceof FormData).toBe(true);
    request.flush({ path: '/content/images/synthetic-id' });
    await pending;
    expect(component.values!['image_url']).toBe(
      'https://api.example.org/content/images/synthetic-id',
    );
    expect(component.isDirty()).toBe(true);
  });
  it('discards a prepared upload and shared-term drafts after sign-out', async () => {
    await edit();
    let finish!: (file: File) => void;
    (component as any).prepareImage = () => new Promise<File>((resolve) => (finish = resolve));
    component.termDraft = { label_en: 'Private draft' };
    component.pickerSelection = ['7'];
    const file = new File(['synthetic'], 'portrait.png', { type: 'image/png' });
    const pending = component.uploadImage({
      target: { files: [file], value: 'portrait.png' },
    } as unknown as Event);
    const signOut = component.logout();
    http.expectOne(base + '/logout').flush({});
    await signOut;
    finish(file);
    await pending;
    http.expectNone(base + '/images');
    expect(component.values).toBeNull();
    expect(component.termDraft).toEqual({});
    expect(component.pickerSelection).toEqual([]);
  });
  it('restores a cookie-backed session and loads the workspace without browser token storage', async () => {
    component.ngOnInit();
    http.expectOne(base + '/session').flush(info());
    await Promise.resolve();
    await Promise.resolve();
    http.expectOne(base + '/content/prayers?q=&page=0').flush({ items: [], hasMore: false });
    http.expectOne(base + '/schema/prayers').flush([]);
    await Promise.resolve();
    expect(component.signedIn()).toBe(true);
    expect(ADMIN_IDLE_MS).toBe(8 * 60 * 60_000);
  });
  it('does not extend idle sessions with background heartbeats', () => {
    vi.useFakeTimers();
    component.signedIn.set(true);
    vi.advanceTimersByTime(10 * 60_000);
    http.expectNone(base + '/session');
  });
  it('does not restore secrets or sessions after a late verification response', async () => {
    component.challenge = 'challenge';
    component.code = '123456';
    const verification = component.verify();
    const request = http.expectOne(base + '/verify');
    const signOut = component.logout();
    http.expectOne(base + '/logout').flush({});
    await signOut;
    request.flush(info());
    await Promise.resolve();
    await Promise.resolve();
    http.expectOne(base + '/logout').flush({});
    await verification;
    expect(component.signedIn()).toBe(false);
    expect(component.code).toBe('');
    expect(component.qrCode()).toBe('');
  });
  it('creates sleep stories as drafts with editable media fields', async () => {
    expect(component.collections.some(([id]) => id === 'sleep-stories')).toBe(true);
    component.entity = 'sleep-stories';
    component.fields = [
      { name: 'id', type: 'text', required: true, generated: false },
      { name: 'title_en', type: 'text', required: true, generated: false },
      { name: 'image_url', type: 'text', required: false, generated: false },
      { name: 'audio_url', type: 'text', required: false, generated: false },
      { name: 'status', type: 'text', required: true, generated: true },
      { name: 'sort_order', type: 'integer', required: true, generated: true },
    ];
    await component.create();
    expect(component.values?.['status']).toBe('draft');
    expect(component.values?.['kind']).toBe('story');
    expect(component.longField('transcript_en')).toBe(true);
    expect(component.isSleepDraft()).toBe(true);
    expect(component.values?.['sort_order']).toBe(0);
    expect(component.generalFields().map((field) => field.name)).not.toContain('audio_url');
    expect(component.sleepSaveLabel()).toBe('Save draft');
    expect(component.readonlyField(component.fields[3])).toBe(false);
  });

  it('shows missing publication requirements and leaves drafts saveable', () => {
    component.entity = 'sleep-stories';
    component.values = { title_en: 'New reading', kind: 'scripture', status: 'published' };
    expect(component.sleepMissingFields()).toEqual([
      'cover image',
      'English transcript',
      'Bible reference',
      'Bible translation',
      'audio recording',
    ]);
    component.reviewPublish();
    expect(component.dialog).toBeNull();
    expect(component.message()).toContain('audio recording');
    component.values['status'] = 'draft';
    expect(component.sleepMissingFields()).toEqual([]);
  });
  it('filters the entire shared library through the API and resets pagination', async () => {
    component.entity = 'sleep-stories';
    component.page = 2;
    const pending = component.filterSleep('audio_needed');
    http
      .expectOne(base + '/content/sleep-stories?q=&page=0&filter=audio_needed')
      .flush({
        items: [{ id: 'draft-1', status: 'draft' }],
        hasMore: false,
        shared: true,
        counts: { all: 13, audio_needed: 10 },
      });
    http.expectOne(base + '/schema/sleep-stories').flush([]);
    await pending;
    expect(component.page).toBe(0);
    expect(component.sleepCounts['audio_needed']).toBe(10);
    expect(component.sharedSleep).toBe(true);
  });
  it('uses stable cover thumbnails and distinguishes live publication from pending edits', () => {
    component.entity = 'sleep-stories';
    component.sharedSleep = true;
    const row = {
      cover_key: 'asset:00000000-0000-0000-0000-000000000001',
      status: 'draft',
      live_status: 'published',
      pending_changes: true,
      audio_media_id: null,
    };
    expect(component.contentImage(row)).toBe(
      'https://api.example.org/content/sleep-covers/00000000-0000-0000-0000-000000000001',
    );
    expect(component.sleepPublished(row)).toBe(true);
    expect(component.sleepAudioNeeded(row)).toBe(true);
  });
  it('saves and publishes a shared Rosary edition without uploading twice or changing other languages', async () => {
    const slug='rosary_joyful_mysteries', asset='22222222-2222-2222-2222-222222222222';
    const empty={version:'',draft:null,hasLive:false,pending:false};
    component.entity='prayers';
    const opening=component.edit({id:slug}); await Promise.resolve();
    http.expectOne(base+'/content/prayers/'+slug).flush({values:{id:slug,slug,category:'rosary',body_en:'English',body_es:'Español',body_pl:'Polski'},
      version:'local',links:{tags:[]},related:{},rosaryEditions:{en:empty,es:empty,pl:empty}});
    await opening;
    component.language='es';
    const upload=component.uploadSleepMedia({target:{files:[new File(['ID3test'],'voz.mp3')],value:'selected'}} as unknown as Event,'audio','es');
    await Promise.resolve();
    http.expectOne(base+'/rosary-media/audio').flush({id:asset}); await upload;
    http.expectOne(base+'/rosary-editions/'+slug+'/es/preview').flush({audioUrl:'https://example.org/spanish'});
    component.values!['body_pl']='Unsaved Polish edit';
    component.tags='rosary, mary';
    for(const action of ['draft','coming_soon','published','archived'] as const) {
      component.values!['rosary_status_es']=action;
      expect(component.rosaryHasChanges()).toBe(true);
      component.reviewPublish(); component.reason='Reviewed audio'; component.confirmPublish=true;
      const saving=component.publish();await Promise.resolve();
      const call=http.expectOne(base+'/rosary-editions/'+slug+'/es/review');
      expect(call.request.body.edit.action).toBe(action);
      expect(call.request.body.edit.version).toBe(({draft:'',coming_soon:'draft',published:'coming_soon',archived:'published'})[action]);
      expect(call.request.body.edit.edition).toEqual({body:'Español',asset,playback:asset});
      expect(call.request.body.card.tags).toEqual(['mary','rosary']);
      expect(call.request.body.card.values.body_pl).toBeUndefined();
      call.flush({editor:{draft:call.request.body.edit.edition,version:action,status:action},card:{version:'local',draftVersion:''}});
      await saving;
    }
    expect(component.isDirty()).toBe(true); // Polish changes survived every save.
    expect(component.rosaryHasChanges()).toBe(false); // No second metadata save.
    component.language='pl';
    expect(component.rosaryHasChanges()).toBe(true);
    component.values!['rosary_status_pl']='published';
    expect(component.rosaryNeedsAudio()).toBe(true);
    component.values!['rosary_status_pl']='draft';
    component.values!['body_pl']='Polski';
    expect(component.isDirty()).toBe(false);
    http.expectNone(base+'/content/prayers/'+slug);
  });

  it('opens the saved recording without a preview click, and ignores tickets from the previous language', async () => {
    const slug='rosary_glorious_mysteries', empty={version:'',draft:null,pending:false,hasLive:false};
    const edition=(id:string)=>({...empty,status:'published',hasLive:true,draft:{asset:id,body:'Amen.',playback:id+'|approved-timings'}});
    component.entity='prayers';
    const opening=component.edit({id:slug}); await Promise.resolve();
    http.expectOne(base+'/content/prayers/'+slug).flush({values:{id:slug,slug,category:'rosary'},version:'v',links:{tags:[]},
      rosaryEditions:{en:edition('en-id'),es:edition('es-id'),pl:empty}});
    await opening;
    expect(component.rosaryStatus()).toBe('published');
    const en=http.expectOne(base+'/rosary-editions/'+slug+'/en/preview');
    component.changeEditorLanguage('es');
    const es=http.expectOne(base+'/rosary-editions/'+slug+'/es/preview');
    es.flush({audioUrl:'https://example.org/es.mp3'}); en.flush({audioUrl:'https://example.org/en.mp3'});
    await new Promise(resolve=>setTimeout(resolve,0));
    expect(component.rosaryPreviewUrl()).toBe('https://example.org/es.mp3');
    expect(component.isDirty()).toBe(false);
    component.removeRosaryAudio();
    expect(component.rosaryPreviewUrl()).toBe('');
    expect(component.rosaryStatus()).toBe('coming_soon');
    expect(component.values!['playback_en']).toBe('en-id|approved-timings');
    component.changeEditorLanguage('pl'); expect(component.rosaryPreviewUrl()).toBe('');
  });

  it('edits a Rosary transcript and attaches, previews, or removes audio in only the selected language', async () => {
    component.entity = 'prayers';
    component.values = {category: 'rosary', slug: 'rosary_joyful_mysteries', audio_media_id_en: 'original', body_es: 'Recemos.'};
    component.fields = ['body_es', 'audio_media_id_es', 'note_es'].map(name => ({name, type:'text', required:false, generated:false}));
    component.language = 'es';
    expect(component.localizedFields().map(f => f.name)).toEqual(['body_es', 'note_es']);
    expect(component.label('body_es')).toBe('Guided prayer transcript');
    const event = {target: {files: [new File(['ID3test'], 'voz.mp3')], value:'selected'}} as unknown as Event;
    const uploaded = component.uploadSleepMedia(event, 'audio', 'es');
    component.language = 'pl'; // Do not attach a late upload to the tab now on screen.
    await Promise.resolve();
    const request = http.expectOne(base + '/sleep-media/audio');
    expect(request.request.withCredentials).toBe(true);
    request.flush({id: '22222222-2222-2222-2222-222222222222'});
    await uploaded;
    expect(component.values['audio_media_id_pl']).toBeUndefined();
    component.language = 'es';
    const preview = component.previewRosaryAudio();
    await Promise.resolve();
    const ticket = http.expectOne(base + '/sleep-media/preview');
    expect(ticket.request.body.audioId).toBe(component.values['audio_media_id_es']);
    ticket.flush({audioUrl:'https://example.org/private-preview'}); await preview;
    expect(component.rosaryPreviewUrl()).toContain('private-preview');
    expect(component.rosaryPublished()).toBe(false);
    component.toggleRosaryPublication(true);
    expect(component.rosaryPublished()).toBe(true);
    component.language = 'en'; expect(component.rosaryPreviewUrl()).toBe('');
    component.language = 'es'; component.removeRosaryAudio();
    expect(component.values['audio_media_id_en']).toBe('original');
    expect(component.values['audio_media_id_es']).toBeNull();
    expect(component.values['body_es']).toBe('Recemos.');
  });
  it('uploads private narration directly from the sleep editor and previews it', async () => {
    component.entity = 'sleep-stories';
    component.values = {
      id: 'one',
      title_en: 'One',
      status: 'coming_soon',
      cover_key: 'garden-v1',
      audio_media_id: null,
    };
    const file = new File(['ID3synthetic'], 'narration.mp3', { type: 'audio/mpeg' });
    const pending = component.uploadSleepMedia(
      { target: { files: [file], value: 'selected' } } as unknown as Event,
      'audio',
    );
    await Promise.resolve();
    const upload = http.expectOne(base + '/sleep-media/audio');
    expect(upload.request.body instanceof FormData).toBe(true);
    expect(upload.request.withCredentials).toBe(true);
    upload.flush({ id: '11111111-1111-1111-1111-111111111111' });
    await vi.waitFor(() => {
      http.expectOne(base + '/sleep-media/preview').flush({
        imageUrl: 'https://example.org/sleep-media/cover-ticket',
        audioUrl: 'https://example.org/sleep-media/audio-ticket',
      });
    });
    await pending;
    expect(component.values?.['audio_media_id']).toBe('11111111-1111-1111-1111-111111111111');
    expect(component.sleepPreview()?.audioUrl).toContain('/sleep-media/');
    component.removeSleepAudio();
    await Promise.resolve();
    http
      .expectOne(base + '/sleep-media/preview')
      .flush({ imageUrl: 'https://example.org/sleep-media/cover-ticket', audioUrl: '' });
    await Promise.resolve();
    expect(component.values?.['audio_media_id']).toBeNull();
  });
  it('archives through the existing reviewed save flow and can be restored', () => {
    component.entity = 'sleep-stories';
    component.values = { status: 'published' };
    component.archiveSleepRecording();
    expect(component.values?.['status']).toBe('archived');
    expect(component.sleepSaveLabel()).toBe('Archive recording');
    component.values!['status'] = 'coming_soon';
    expect(component.sleepSaveLabel()).toBe('Save members-only preview');
  });
  it('keeps days inside their parent and preserves dirty edits on cancelled navigation', async () => {
    expect(component.collections.some(([id]) => id === 'novena-days')).toBe(false);
    component.entity = 'novenas';
    const parent = {
      values: { id: 'joseph', title_en: 'St Joseph Novena', duration_days: 30 },
      version: 'v1',
      links: {},
    };
    const opening = component.edit({ id: 'joseph' });
    await Promise.resolve();
    http.expectOne(base + '/content/novenas/joseph').flush(parent);
    await Promise.resolve();
    await Promise.resolve();
    http
      .expectOne(base + '/novenas/joseph/days')
      .flush({ items: [{ id: '30', day_number: 30, title: '' }] });
    await opening;
    expect(component.dayTitle(component.novenaDays[0])).toBe('Day 30');
    const editing = component.editNovenaDay(component.novenaDays[0]);
    await Promise.resolve();
    http.expectOne(base + '/content/novena-days/30').flush({
      values: {
        id: 30,
        novena_id: 'joseph',
        day_number: 30,
        title_en: '',
        prayer_en: 'Original',
      },
      version: 'd1',
      links: {},
    });
    http.expectOne(base + '/schema/novena-days').flush([]);
    await editing;
    expect(component.editorTitle()).toBe('Day 30');
    expect(component.parentNovena?.['id']).toBe('joseph');
    component.values!['prayer_en'] = 'Changed';
    const cancelled = component.backToNovena();
    component.decideDiscard(false);
    await cancelled;
    expect(component.values!['prayer_en']).toBe('Changed');
    component.values!['prayer_en'] = 'Original';
    const returning = component.backToNovena();
    await Promise.resolve();
    http.expectOne(base + '/content/novenas/joseph').flush(parent);
    http.expectOne(base + '/schema/novenas').flush([]);
    http.expectOne(base + '/novenas/joseph/days').flush({ items: [] });
    await returning;
    expect(component.entity).toBe('novenas');
    expect(component.editorTitle()).toBe('St Joseph Novena');
    expect(component.parentNovena).toBeNull();
  });
  it('encodes reserved characters in authenticator labels', () => {
    const uri = new URL(authenticatorUri('SYNTHETIC', 'owner+test@example.test'));
    expect(uri.searchParams.get('secret')).toBe('SYNTHETIC');
    expect(decodeURIComponent(uri.pathname)).toContain('owner+test@example.test');
  });
});
