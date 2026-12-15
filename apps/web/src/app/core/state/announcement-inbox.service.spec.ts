import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { AnnouncementInboxService } from './announcement-inbox.service';
import { SanctuaryAuthService } from '../auth/sanctuary-auth.service';
import { SANCTUARY_API_BASE_URL } from '../api/sanctuary-api.config';

const base = 'https://inbox.example.test';
const receipts = base + '/me/announcements';
const feed = base + '/announcements?page=';
const key = 'sanctuary-announcements-guest:' + base;
const empty = { readIds: [], clearedIds: [], clearedBefore: 0 };
const row = (id = 'one', time = 100) => ({
  id, title: 'An invitation', body: 'Full message',
  destination: 'https://mydailysanctuary.com/', published_at: time,
});
const settle = () => new Promise((resolve) => setTimeout(resolve, 0));

describe('Web announcement inbox', () => {
  let inbox: AnnouncementInboxService;
  let http: HttpTestingController;
  const auth = signal({ status: 'signed-out', email: '' });
  const guests = ['first@sanctuary.invalid', 'second@sanctuary.invalid'];
  const storageKeys = [key, key + ':installation-before', ...guests.map(email => key + ':pending:' + email)];

  function signIn(email = guests[0]) {
    auth.set({ status: 'authenticated', email });
    TestBed.tick();
  }
  async function deliver(items = [row()], hasMore = false) {
    await settle();
    http.expectOne(feed + '0').flush({ items, hasMore });
    await settle();
  }
  beforeEach(() => {
    storageKeys.forEach(k => localStorage.removeItem(k));
    auth.set({ status: 'signed-out', email: '' });
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(), provideHttpClientTesting(),
        { provide: SANCTUARY_API_BASE_URL, useValue: base },
        { provide: SanctuaryAuthService, useValue: { state: auth } },
      ],
    });
    inbox = TestBed.inject(AnnouncementInboxService);
    http = TestBed.inject(HttpTestingController);
    TestBed.tick();
  });
  afterEach(() => {
    http.verify();
    storageKeys.forEach(k => localStorage.removeItem(k));
  });

  it('does not fetch or mutate the inbox when signed out, including direct announcement links', async () => {
    await inbox.load();
    await inbox.openRequested('11111111-1111-4111-8111-111111111111');
    await inbox.change('read', 'one');
    http.expectNone(r => r.url.startsWith(base));
    expect(inbox.visible()).toEqual([]);
    expect(inbox.unread()).toBe(false);
  });

  it('shows the signed-in feed on a new browser and clears it at sign-out', async () => {
    signIn();
    http.expectOne(receipts).flush(empty);
    await deliver();
    expect(inbox.unread()).toBe(true);
    auth.set({ status: 'signed-out', email: '' });
    TestBed.tick();
    expect(inbox.visible()).toEqual([]);
    expect(inbox.unread()).toBe(false);
    http.expectNone(feed + '0');
  });

  it('honors server cutoffs across pages and keeps newer announcements available', async () => {
    signIn();
    http.expectOne(receipts).flush({ ...empty, clearedBefore: 200 });
    await deliver([row('new', 201), row('old', 200)], true);
    expect(inbox.visible().map(r => r.id)).toEqual(['new']);
    const next = inbox.load(true);
    http.expectOne(feed + '1').flush({ items: [row('older', 50)], hasMore: false });
    await next;
    expect(inbox.visible().map(r => r.id)).toEqual(['new']);
  });

  it('transfers legacy guest receipts without uploading the local cutoff', async () => {
    localStorage.setItem(key, JSON.stringify({ ...empty, clearedIds: ['one'] }));
    localStorage.setItem(key + ':installation-before', '100');
    signIn();
    const merge = http.expectOne(receipts + '/guest');
    expect(merge.request.body).toEqual({ ...empty, clearedIds: ['one'] });
    merge.flush({ ...empty, clearedIds: ['one'] });
    await deliver([row('one'), row('new', 101)]);
    expect(inbox.visible().map(r => r.id)).toEqual(['new']);
    expect(localStorage.getItem(key)).toBeNull();
  });

  it('retries legacy receipts only for the account that claimed them', async () => {
    localStorage.setItem(key, JSON.stringify({ ...empty, clearedIds: ['one'] }));
    signIn();
    http.expectOne(receipts + '/guest').flush({}, { status: 503, statusText: 'Offline' });
    await settle();
    signIn(guests[1]);
    http.expectOne(receipts).flush(empty);
    await deliver();
    expect(inbox.visible()).toHaveLength(1);
    signIn();
    http.expectOne(receipts + '/guest').flush({ ...empty, clearedIds: ['one'] });
    await deliver();
    expect(inbox.visible()).toEqual([]);
  });

  it('ignores a late receipt after sign-out', async () => {
    signIn();
    const pending = http.expectOne(receipts);
    auth.set({ status: 'signed-out', email: '' });
    pending.flush({ ...empty, readIds: ['one'] });
    await settle();
    TestBed.tick();
    http.expectNone(feed + '0');
    expect(inbox.state()).toEqual(empty);
  });

  it('freezes the clear-all cutoff at the reviewed announcement', async () => {
    signIn();
    http.expectOne(receipts).flush(empty);
    await deliver([row('reviewed', 100)]);
    const through = inbox.latest();
    inbox.items.set([row('new', 200), ...inbox.items()]);
    const save = inbox.change('clearAll', undefined, through);
    const request = http.expectOne({ method: 'POST', url: receipts });
    expect(request.request.body.throughId).toBe('reviewed');
    request.flush({ ...empty, clearedBefore: 100 });
    await save;
    expect(inbox.visible().map(r => r.id)).toEqual(['new']);
  });

  it('discards malformed legacy storage and allows retry after a failed feed request', async () => {
    localStorage.setItem(key, JSON.stringify({ readIds: null }));
    signIn();
    http.expectOne(receipts).flush(empty);
    await settle();
    http.expectOne(feed + '0').error(new ProgressEvent('error'));
    await settle();
    expect(inbox.error()).toContain('Could not load');
    const retry = inbox.load();
    http.expectOne(receipts).flush(empty);
    await deliver();
    await retry;
    expect(inbox.visible()).toHaveLength(1);
    expect(inbox.error()).toBe('');
  });
});
