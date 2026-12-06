import {
  Component,
  ElementRef,
  HostListener,
  OnDestroy,
  OnInit,
  ViewChild,
  inject,
  signal,
} from '@angular/core';
import { AdminMessagesComponent } from './admin-messages.component';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';
import { HttpBackend, HttpClient, HttpErrorResponse } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
import { AdminInputComponent } from './admin-input.component';
import { ADMIN_QR_ENCODER, authenticatorUri } from './admin-qr';
import { ADMIN_IMAGE_PREPARER, AdminFeedbackError } from './admin-images';

type Row = Record<string, any>;
type Edition = {body: string; asset: string | null; playback: string | null};
type Availability = 'draft' | 'coming_soon' | 'archived' | 'published';
type RosaryEditor = {version: string; draft: Edition | null; hasLive: boolean; pending: boolean; status?: Availability; liveStatus?: string};
type Field = { name: string; type: string; required: boolean; generated: boolean };
type Dialog = 'discard' | 'publish' | 'terms' | null;
export const ADMIN_IDLE_MS = 8 * 60 * 60_000;

@Component({
  selector: 'app-admin-page',
  standalone: true,
  imports: [FormsModule, DatePipe, AdminInputComponent, AdminMessagesComponent],
  templateUrl: './admin-page.component.html',
  styleUrl: './admin-page.component.scss',
})
export class AdminPageComponent implements OnInit, OnDestroy {
  readonly Math = Math;
  // Admin session credentials are HttpOnly, scoped to /admin-api, never in browser storage/URLs.
  private readonly http = new HttpClient(inject(HttpBackend));
  private readonly origin = inject(SANCTUARY_API_BASE_URL);
  private readonly base = this.origin + '/admin-api';
  private readonly encodeQr = inject(ADMIN_QR_ENCODER);
  private readonly prepareImage = inject(ADMIN_IMAGE_PREPARER);
  readonly signedIn = signal(false);
  readonly checkingSession = signal(true);
  readonly busy = signal(false);
  readonly message = signal('');
  readonly error = signal(false);
  readonly uploading = signal(false);
  readonly sleepPreview = signal<{ imageUrl: string; audioUrl: string } | null>(null);
  private sleepPreviewRequest = 0;
  private readonly rosaryPreview = signal<{ row: Row; lang: string; id: string; url: string } | null>(null);

  isGuidedRosary() {
    return this.entity === 'prayers' && this.values?.['category'] === 'rosary' &&
      /^rosary_(joyful|sorrowful|glorious|luminous)_mysteries$/.test(this.values['slug']);
  }
  // Timing marks belong to the exact row, language, recording and transcript being previewed.
  private marks: {row: Row; lang: string; asset: string; body: string; starts: number[]} | null = null;
  private alignment: {row:Row;lang:string;asset:string;body:string;state:string;
    suggestions:{text:string;heading:string;bead:string;startMs:number|null;review:boolean}[]} | null=null;
  showAllTimings=false;
  timingReview() {
    const a=this.alignment;
    return a && a.row===this.values && a.lang===this.language && a.asset===a.row['audio_media_id_'+a.lang] && a.body===a.row['body_'+a.lang] ? a : null;
  }
  async suggestTimings(start:boolean,file?:File) {
    const row=this.values,lang=this.language; if(!row || !this.rosaryEditions) return;
    const asset=row['audio_media_id_'+lang],body=row['body_'+lang];
    await this.run(async()=>{
      let payload:any={audioId:asset,body,start};
      if(file) {
        if(file.size>4000000) throw new Error('Word timing file is too large.');
        payload={audioId:asset,body,words:JSON.parse(await file.text())};
      }
      const result=await this.api('POST','/rosary-editions/'+encodeURIComponent(row['slug'])+'/'+lang+(file?'/align':'/timings'),payload);
      if(this.values!==row || this.language!==lang || row['body_'+lang]!==body || row['audio_media_id_'+lang]!==asset) return;
      this.alignment={row,lang,asset,body,state:result.state,suggestions:result.suggestions??[]};
      this.showAllTimings=false;
    });
  }
  canApplySuggestions(audio:HTMLAudioElement) {
    const a=this.timingReview(); let prev=-1;
    return !!a?.suggestions.length && Number.isFinite(audio.duration) && a.suggestions.every(s=>{
      if(s.review || s.startMs===null || !Number.isSafeInteger(s.startMs) || s.startMs<=prev || s.startMs>=audio.duration*1000) return false;
      prev=s.startMs;return true;
    });
  }
  async useSuggestions(audio:HTMLAudioElement) {
    const a=this.timingReview(); if(!a || !this.canApplySuggestions(audio)) return;
    const hash=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(a.body))),b=>b.toString(16).padStart(2,'0')).join('');
    if(a!==this.timingReview() || !this.canApplySuggestions(audio))return;
    a.row['playback_'+a.lang]=a.asset+'|'+hash+'|p:'+a.suggestions.map(s=>s.startMs).join(',');
    this.message.set('Follow-along timings attached. Choose availability and save below.');
  }
  rosaryPublished() {
    const row = this.values, lang = this.language;
    return !!row?.['audio_media_id_' + lang] && String(row['playback_' + lang] || '').split('|')[0] === row['audio_media_id_' + lang];
  }
  toggleRosaryPublication(enabled: boolean) {
    if (this.values) this.values['playback_' + this.language] = enabled ? this.values['audio_media_id_' + this.language] : null;
  }
  spokenParagraphs() {
    const text = String(this.values?.['body_' + this.language] ?? '').replace(/\r\n/g,'\n').trim();
    const result: string[] = [];
    for (const part of text.split(/\n[ \t]*\n+/).map(p => p.trim()).filter(Boolean)) {
      if (/^(Scripture for meditation:|Pasajes bíblicos para meditar:|Pismo Święte do rozważania:)/.test(part)) break;
      result.push(part);
    }
    return result;
  }
  timingStarts() {
    const m = this.marks, r = this.values, l = this.language;
    return m && m.row === r && m.lang === l && m.body === r?.['body_' + l] && m.asset === r?.['audio_media_id_' + l] ? m.starts : [];
  }
  markTime(audio: HTMLAudioElement) {
    if (!this.values || !Number.isFinite(audio.duration) || audio.currentTime >= audio.duration) return;
    const starts = this.timingStarts(), ms = Math.round(audio.currentTime * 1000);
    if (starts.length >= this.spokenParagraphs().length || (starts.length && ms <= starts[starts.length-1])) return;
    this.marks = { row: this.values, lang: this.language, asset: this.values['audio_media_id_' + this.language],
      body: this.values['body_' + this.language], starts: [...starts,ms] };
  }
  undoMark() { this.timingStarts().pop(); }
  async applyRosaryTimings() {
    const marks = this.marks, starts = [...this.timingStarts()];
    if (!marks || !starts.length || starts.length !== this.spokenParagraphs().length) return;
    const hash = Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(marks.body))),
      b => b.toString(16).padStart(2,'0')).join('');
    if (this.marks !== marks || this.timingStarts().length !== starts.length) return;
    marks.row['playback_' + marks.lang] = [marks.asset,hash,starts.join(',')].join('|');
    this.message.set('Verified timings attached. Save the entry to publish them.');
  }
  rosaryPreviewUrl() {
    const p = this.rosaryPreview();
    return p && p.row === this.values && p.lang === this.language && p.id === this.values?.['audio_media_id_' + p.lang] ? p.url : '';
  }
  async previewRosaryAudio() {
    if (!this.values || !this.isGuidedRosary()) return;
    const row = this.values, lang = this.language, id = row['audio_media_id_' + lang];
    if (!id) return;
    await this.run(async () => {
      const path = this.rosaryEditions ? '/rosary-editions/'+encodeURIComponent(row['slug'])+'/'+lang+'/preview' : '/sleep-media/preview';
      const result = await this.api('POST', path, { audioId: id });
      if (row === this.values && lang === this.language && row['audio_media_id_' + lang] === id)
        this.rosaryPreview.set({ row, lang, id, url: result.audioUrl });
    });
  }
  removeRosaryAudio() {
    if (!this.values || !this.isGuidedRosary()) return;
    this.toggleRosaryPublication(false);
    this.values['audio_media_id_' + this.language] = null;
    this.rosaryPreview.set(null);
  }
  rosaryEditions: Record<string,RosaryEditor> | null = null;
  private rosaryCardVersion = '';
  private readonly cardField = /^(image_url|source_title|source_type|(title|alternate_title|note)_(en|es|pl))$/;
  rosaryStatus(): Availability { return this.values?.['rosary_status_'+this.language] ?? 'draft'; }
  rosarySaveLabel() {
    return {draft:'Save draft',coming_soon:'Save transcript preview',archived:'Archive recording',published:'Publish recording'}[this.rosaryStatus()];
  }
  rosaryEffect() {
    return {
      draft:'Only editors see these changes. The current public version stays as it is.',
      coming_soon:'Readers will see the transcript without a Play button. The recording stays private.',
      archived:'The shared guided edition is hidden. The original written Rosary remains available without playback.',
      published:'Listeners will be able to read the transcript and play the recording.',
    }[this.rosaryStatus()];
  }
  rosaryNeedsAudio() { return !!this.rosaryEditions && this.rosaryStatus()==='published' && !this.values?.['audio_media_id_'+this.language]; }
  rosaryHasChanges() {
    if (!this.rosaryEditions || !this.original) return false;
    const before=JSON.parse(this.original), now=JSON.parse(this.snapshot()), lang=this.language;
    return JSON.stringify(now.tags)!==JSON.stringify(before.tags) ||
      Object.keys(now.values).some(key=>(this.cardField.test(key) || ['body_','playback_','audio_media_id_','rosary_status_'].some(prefix=>key===prefix+lang)) && before.values[key]!==now.values[key]);
  }
  private editionValues(row: Row, lang: string): Edition {
    return {body: row['body_'+lang] ?? '', asset:row['audio_media_id_'+lang] || null, playback:row['playback_'+lang] || null};
  }
  private applyEdition(row: Row, lang: string, v: Edition) {
    row['body_'+lang]=v.body; row['audio_media_id_'+lang]=v.asset; row['playback_'+lang]=v.playback;
  }
  private async saveEdition() {
    const row=this.values, lang=this.language, action=this.rosaryStatus(), editors=this.rosaryEditions;
    if (!row || !editors?.[lang]) return;
    const edition=this.editionValues(row,lang);
    edition.playback=edition.asset ? edition.playback || edition.asset : null;
    const before=JSON.parse(this.original), saved=JSON.parse(this.snapshot());
    const response=await this.api('PUT','/rosary-editions/'+encodeURIComponent(row['slug'])+'/'+lang+'/review',{
      edit:{action,edition,reason:this.reason,version:editors[lang].version},
      card:{version:this.version,draftVersion:this.rosaryCardVersion,tags:saved.tags,
        values:Object.fromEntries(Object.entries(row).filter(([key])=>this.cardField.test(key)))}
    });
    const result: RosaryEditor=response.editor;
    if (row!==this.values || editors!==this.rosaryEditions || !result.draft) return;
    this.version=response.card.version;
    this.rosaryCardVersion=response.card.draftVersion;
    editors[lang]=result;
    this.applyEdition(row,lang,result.draft);
    this.applyEdition(saved.values,lang,result.draft);
    row['rosary_status_'+lang]=saved.values['rosary_status_'+lang]=action==='archived'?'archived':'draft';
    for(const other of Object.keys(editors).filter(l=>l!==lang)) {
      for(const prefix of ['body_','audio_media_id_','playback_','rosary_status_']) {
        const key=prefix+other;
        if(key in before.values) saved.values[key]=before.values[key]; else delete saved.values[key];
      }
    }
    this.original=JSON.stringify(this.canonical(saved));
    this.closeDialog();
    this.message.set(({draft:'Draft saved',coming_soon:'Transcript preview published',published:'Recording published',archived:'Recording archived'})[action]+' · '+lang.toUpperCase()+'.');
  }
  sharedSleep = false;
  sleepFilter = 'all';
  sleepCounts: Record<string, number> = {};
  readonly sleepFilters = [
    ['all', 'All'],
    ['audio_needed', 'Audio needed'],
    ['draft', 'Drafts'],
    ['published', 'Published'],
    ['coming_soon', 'Coming soon'],
    ['archived', 'Archived'],
  ];
  async filterSleep(value: string) {
    this.sleepFilter = value;
    await this.search();
  }
  contentImage(row: Row): string {
    const cover = String(row['cover_key'] || '');
    return this.entity === 'sleep-stories' &&
      this.sharedSleep &&
      /^asset:[0-9a-f-]{36}$/.test(cover)
      ? this.origin + '/content/sleep-covers/' + cover.substring(6)
      : row['image_url'] || '';
  }
  sleepPublished(row: Row): boolean {
    return row['live_status'] === 'published' || row['status'] === 'published';
  }
  sleepAudioNeeded(row: Row): boolean {
    return !row['audio_media_id'] && row['status'] !== 'archived';
  }
  sleepMissingFields(): string[] {
    if (
      this.entity !== 'sleep-stories' ||
      !this.values ||
      !['published', 'coming_soon'].includes(this.values['status'])
    )
      return [];
    const v = this.values,
      missing: string[] = [];
    if (!String(v['title_en'] || '').trim()) missing.push('English title');
    if (!v['cover_key']) missing.push('cover image');
    if (!String(v['transcript_en'] || '').trim()) missing.push('English transcript');
    if (v['kind'] === 'scripture') {
      if (!String(v['scripture_reference'] || '').trim()) missing.push('Bible reference');
      if (!String(v['bible_translation'] || '').trim()) missing.push('Bible translation');
    }
    if (v['status'] === 'published' && !v['audio_media_id']) missing.push('audio recording');
    return missing;
  }
  hasPublishedSleepVersion = false;
  readonly sleepCovers = [
    ['garden-v1', 'Monastery garden'],
    ['galilee-v1', 'Galilee lantern'],
    ['bethlehem-v1', 'Bethlehem room'],
    ['shepherd-v1', 'The Good Shepherd'],
    ['evening-trust-v1', 'Evening trust'],
    ['rest-christ-v1', 'Rest in Christ'],
  ];
  readonly qrCode = signal('');
  readonly qrError = signal(false);
  mode = '';
  newPassword = '';
  confirmPassword = '';
  email = '';
  password = '';
  code = '';
  challenge = '';
  secret = '';
  section = 'content';
  entity = 'prayers';
  query = '';
  page = 0;
  hasMore = false;
  rows: Row[] = [];
  fields: Field[] = [];
  values: Row | null = null;
  version = '';
  editingId = '';
  creating = false;
  reason = '';
  confirmPublish = false;
  language = 'en';
  dayFields: Field[] = [];
  newDays: Row[] = [];
  novenaDays: Row[] = [];
  parentNovena: Row | null = null;
  links: Record<string, string[]> = {};
  terms: Record<string, Record<string, Row>> = {};
  tags = '';
  summary: Row = {};
  user: Row | null = null;
  userPage = 0;
  userId = '';
  statusFilter = 'all';
  activityFilter = 'all';
  syncedAt = '';
  auditSnapshot: Row | null = null;
  auditFilter = '';
  auditKind = '';
  auditChanges() {
    const read = (raw: any) => {
      try {
        const value = typeof raw === 'string' ? JSON.parse(raw) : raw;
        return value?.values
          ? {
              ...value.values,
              ...(Object.keys(value.links || {}).length ? { linked_content: value.links } : {}),
            }
          : value || {};
      } catch {
        return {};
      }
    };
    const before = read(this.auditSnapshot?.['before_value']),
      after = read(this.auditSnapshot?.['after_value']);
    return [...new Set([...Object.keys(before), ...Object.keys(after)])]
      .filter((key) => JSON.stringify(before[key]) !== JSON.stringify(after[key]))
      .map((key) => ({
        field: this.label(key),
        before:
          typeof before[key] === 'object'
            ? JSON.stringify(before[key], null, 2)
            : String(before[key] ?? ''),
        after:
          typeof after[key] === 'object'
            ? JSON.stringify(after[key], null, 2)
            : String(after[key] ?? ''),
      }));
  }
  auditTitle(row: Row) {
    return row['title'] || row['record_id'];
  }
  auditCollection(row: Row) {
    return row['entity'] === 'sleep-media'
      ? row['media_kind'] === 'audio'
        ? 'Audio upload'
        : 'Cover upload'
      : row['entity'] === 'sleep-stories'
        ? 'Sleep library'
        : row['entity'] === 'content-release'
          ? 'Content release'
          : this.label(row['entity']);
  }
  dialog: Dialog = null;
  dialogError = '';
  private discardAnswer?: (leave: boolean) => void;
  private lastFocused?: HTMLElement;
  private termSearchTimer?: ReturnType<typeof setTimeout>;
  pickerKind = 'intentions';
  pickerQuery = '';
  pickerRows: Row[] = [];
  pickerPage = 0;
  pickerMore = false;
  pickerSelection: string[] = [];
  termStage = 'choose';
  termDraft: Row = {};
  termVersion = '';
  termEditingId = '';
  termReason = '';
  private original = '';
  private generation = 0;
  private qrGeneration = 0;
  private lastActivity = Date.now();
  private lastHeartbeat = Date.now();
  private expiresAt = 0;
  private readonly failedImages = new Set<string>();
  private readonly timeout = setInterval(() => this.checkTimeout(), 60_000);
  readonly languages = [
    ['en', 'English'],
    ['es', 'Español'],
    ['pl', 'Polski'],
  ];
  readonly collections = [
    ['prayers', 'Prayers & rosary'],
    ['saints', 'Saints'],
    ['novenas', 'Novenas'],
    ['sleep-stories', 'Bible Stories for Sleep'],
    ['intentions', 'Intentions'],
    ['patronages', 'Patronages'],
  ];
  @ViewChild(AdminMessagesComponent) messagesComposer?: AdminMessagesComponent;
  @ViewChild('editorHeading') editorHeading?: ElementRef<HTMLElement>;
  @ViewChild('dialogPanel') set dialogElement(value: ElementRef<HTMLElement> | undefined) {
    if (value)
      setTimeout(() => {
        if (this.dialog && value.nativeElement.isConnected) value.nativeElement.focus();
      });
  }
  @HostListener('document:wheel', ['$event'])
  @HostListener('document:pointerdown', ['$event'])
  @HostListener('document:keydown', ['$event'])
  activity(event?: Event) {
    if (event && !event.isTrusted) return;
    if (this.signedIn() && this.expired()) {
      void this.logout('Your session expired. Please sign in again.');
      return;
    }
    this.lastActivity = Date.now();
  }
  @HostListener('window:beforeunload', ['$event']) beforeUnload(event: BeforeUnloadEvent) {
    if (this.isDirty()) {
      event.preventDefault();
      event.returnValue = '';
    }
  }
  @HostListener('document:keydown', ['$event']) dialogKeys(event: KeyboardEvent) {
    if (!this.dialog) return;
    if (event.key === 'Escape' && !this.busy()) {
      event.preventDefault();
      this.closeDialog();
    }
    if (event.key !== 'Tab') return;
    const panel = document.querySelector<HTMLElement>('.admin-dialog');
    const elements = panel
      ? Array.from(
          panel.querySelectorAll<HTMLElement>(
            'button:not(:disabled), input:not(:disabled), textarea:not(:disabled), select:not(:disabled), [tabindex="0"]',
          ),
        ).filter((el) => !el.hidden && el.getAttribute('aria-hidden') !== 'true')
      : [];
    if (!elements.length) {
      event.preventDefault();
      panel?.focus();
      return;
    }
    const first = elements[0],
      last = elements[elements.length - 1];
    if (event.shiftKey && (document.activeElement === first || document.activeElement === panel)) {
      event.preventDefault();
      last.focus();
    } else if (
      !event.shiftKey &&
      (document.activeElement === last || document.activeElement === panel)
    ) {
      event.preventDefault();
      first.focus();
    }
  }
  ngOnInit() {
    void this.restoreSession();
  }
  ngOnDestroy() {
    clearInterval(this.timeout);
    clearTimeout(this.termSearchTimer);
    this.clear();
  }
  private expired() {
    return (
      Date.now() - this.lastActivity >= ADMIN_IDLE_MS ||
      (!!this.expiresAt && Date.now() >= this.expiresAt)
    );
  }
  private checkTimeout() {
    if (!this.signedIn()) return;
    if (this.expired()) {
      void this.logout('Your session expired. Please sign in again.');
      return;
    }
    // Only actual interaction authorizes a heartbeat; idle polling never extends a session.
    if (
      !this.busy() &&
      this.lastActivity > this.lastHeartbeat &&
      Date.now() - this.lastHeartbeat >= 5 * 60_000
    ) {
      this.lastHeartbeat = Date.now();
      void this.api('GET', '/session').catch((error) => {
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.clear();
          this.message.set('Your session expired. Please sign in again.');
        }
      });
    }
  }
  private async api<T = any>(method: string, path: string, body?: unknown): Promise<T> {
    const generation = this.generation;
    const result = await firstValueFrom(
      this.http.request<T>(method, this.base + path, {
        body,
        withCredentials: true,
        headers: { 'X-Sanctuary-Admin': '1', 'X-Sanctuary-Admin-Client': 'cookie-v2' },
      }),
    );
    if (generation !== this.generation) {
      if (path === '/verify') {
        try {
          await firstValueFrom(
            this.http.post(
              this.base + '/logout',
              {},
              {
                withCredentials: true,
                headers: { 'X-Sanctuary-Admin': '1', 'X-Sanctuary-Admin-Client': 'cookie-v2' },
              },
            ),
          );
        } catch {
          /* Server-side lifetime remains authoritative if the network is unavailable. */
        }
      }
      throw new Error('Session ended');
    }
    return result;
  }
  private async run(action: () => Promise<void>) {
    if (this.busy()) return;
    this.busy.set(true);
    this.message.set('');
    this.error.set(false);
    this.dialogError = '';
    try {
      await action();
    } catch (error) {
      const text =
        error instanceof HttpErrorResponse
          ? error.error?.message || 'Could not complete this request. Please try again.'
          : error instanceof AdminFeedbackError
            ? error.message
            : 'Could not complete this action. Please try again.';
      if (error instanceof HttpErrorResponse && error.status === 401 && this.signedIn())
        this.clear();
      if (this.dialog) this.dialogError = text;
      else {
        this.error.set(true);
        this.message.set(text);
      }
    } finally {
      this.busy.set(false);
    }
  }
  private async restoreSession() {
    try {
      const info = await this.api('GET', '/session');
      this.acceptSession(info);
      await this.run(() => this.load());
    } catch (error) {
      if (!(error instanceof HttpErrorResponse && error.status === 401)) {
        this.message.set('Could not check your session. You can sign in below.');
      }
    } finally {
      this.checkingSession.set(false);
    }
  }
  private acceptSession(info: Row) {
    this.expiresAt = Date.parse(info['expiresAt']);
    this.signedIn.set(true);
    this.lastActivity = Date.now();
    this.lastHeartbeat = Date.now();
  }
  private async applyChallenge(result: Row) {
    this.challenge = result['challenge'];
    this.secret = result['secret'] || '';
    this.mode = result['mode'];
    this.qrCode.set('');
    this.qrError.set(false);
    const qrGeneration = ++this.qrGeneration;
    if (this.secret) {
      try {
        const image = await this.encodeQr(authenticatorUri(this.secret, this.email));
        if (qrGeneration === this.qrGeneration) this.qrCode.set(image);
      } catch {
        if (qrGeneration === this.qrGeneration) this.qrError.set(true);
      }
    }
  }
  async login() {
    await this.run(async () => {
      const result = await this.api('POST', '/login', {
        email: this.email,
        password: this.password,
      });
      this.password = '';
      await this.applyChallenge(result);
    });
    this.password = '';
  }
  passwordChecks() {
    return [
      { label: 'At least 14 characters', met: this.newPassword.length >= 14 },
      { label: 'An uppercase letter', met: /[A-Z]/.test(this.newPassword) },
      { label: 'A lowercase letter', met: /[a-z]/.test(this.newPassword) },
      { label: 'A number', met: /[0-9]/.test(this.newPassword) },
      { label: 'A symbol', met: /[^A-Za-z0-9\s]/.test(this.newPassword) },
    ];
  }
  passwordReady() {
    return (
      this.passwordChecks().every((check) => check.met) && this.newPassword === this.confirmPassword
    );
  }
  async setPassword() {
    if (!this.passwordReady()) {
      this.error.set(true);
      this.message.set('Meet all password requirements and make sure the passwords match.');
      return;
    }
    await this.run(async () => {
      const result = await this.api('POST', '/password', {
        challenge: this.challenge,
        password: this.newPassword,
      });
      await this.applyChallenge(result);
    });
    this.newPassword = '';
    this.confirmPassword = '';
  }
  async verify() {
    await this.run(async () => {
      const info = await this.api('POST', '/verify', {
        challenge: this.challenge,
        code: this.code,
      });
      this.acceptSession(info);
      this.restart();
      this.email = '';
      await this.load();
    });
    this.code = '';
  }
  async logout(message = 'You have signed out.') {
    this.clear();
    this.message.set(message);
    try {
      await firstValueFrom(
        this.http.post(
          this.base + '/logout',
          {},
          {
            withCredentials: true,
            headers: { 'X-Sanctuary-Admin': '1', 'X-Sanctuary-Admin-Client': 'cookie-v2' },
          },
        ),
      );
    } catch (error) {
      if (!(error instanceof HttpErrorResponse && error.status === 401))
        this.message.set(
          message + ' Server sign-out was unavailable; the session expires automatically.',
        );
    }
  }
  private clear() {
    this.generation++;
    this.restart();
    this.signedIn.set(false);
    this.email = '';
    this.password = '';
    this.rows = [];
    this.fields = [];
    this.values = null;
    this.sleepPreview.set(null);
    this.newDays = [];
    this.novenaDays = [];
    this.parentNovena = null;
    this.links = {};
    this.terms = {};
    this.tags = '';
    this.summary = {};
    this.user = null;
    this.auditSnapshot = null;
    this.original = '';
    this.query = '';
    this.reason = '';
    this.confirmPublish = false;
    this.expiresAt = 0;
    this.resolveDiscard(false);
    this.dialog = null;
    this.rosaryEditions = null;
    this.dialogError = '';
    this.pickerRows = [];
    this.pickerSelection = [];
    this.pickerQuery = '';
    this.termDraft = {};
    this.termReason = '';
    this.termVersion = '';
    this.termEditingId = '';
    this.failedImages.clear();
    clearTimeout(this.termSearchTimer);
  }
  restart() {
    this.qrGeneration++;
    this.qrCode.set('');
    this.qrError.set(false);
    this.mode = '';
    this.newPassword = '';
    this.confirmPassword = '';
    this.challenge = '';
    this.secret = '';
    this.code = '';
  }
  private canonical(value: any): any {
    if (value == null) return '';
    if (Array.isArray(value)) return value.map((v) => this.canonical(v));
    if (typeof value === 'object')
      return Object.fromEntries(
        Object.keys(value)
          .sort()
          .map((key) => [key, this.canonical(value[key])]),
      );
    return value;
  }
  private snapshot() {
    const links = Object.fromEntries(
      Object.entries(this.links).map(([key, ids]) => [key, [...new Set(ids)].sort()]),
    );
    return JSON.stringify(
      this.canonical({
        values: this.values,
        links,
        tags: [
          ...new Set(
            this.tags
              .split(',')
              .map((tag) => tag.trim())
              .filter(Boolean),
          ),
        ].sort(),
        days: this.newDays,
      }),
    );
  }
  isDirty() {
    if (this.section === 'messages') return this.messagesComposer?.hasDraft() ?? false;
    return !!this.values && this.original !== this.snapshot();
  }
  private capture() {
    this.original = this.snapshot();
  }
  private openDialog(dialog: Dialog) {
    this.lastFocused = document.activeElement as HTMLElement;
    this.dialog = dialog;
    this.dialogError = '';
  }
  closeDialog() {
    clearTimeout(this.termSearchTimer);
    this.resolveDiscard(false);
    this.dialog = null;
    this.dialogError = '';
    this.termDraft = {};
    this.termReason = '';
    this.pickerRows = [];
    const focus = this.lastFocused;
    setTimeout(() => {
      if (focus?.isConnected) focus.focus();
    });
  }
  private resolveDiscard(answer: boolean) {
    const resolve = this.discardAnswer;
    this.discardAnswer = undefined;
    resolve?.(answer);
  }
  decideDiscard(leave: boolean) {
    this.resolveDiscard(leave);
    this.closeDialog();
  }
  private async discard(): Promise<boolean> {
    if (!this.isDirty()) return true;
    this.openDialog('discard');
    return new Promise((resolve) => {
      this.discardAnswer = resolve;
    });
  }
  async navigate(section: string) {
    if (!(await this.discard())) return;
    await this.run(async () => {
      if (this.entity === 'novena-days') this.entity = 'novenas';
      this.parentNovena = null;
      this.novenaDays = [];
      this.section = section;
      this.rows = [];
      this.page = 0;
      this.query = '';
      this.values = null;
      this.sleepPreview.set(null);
      this.user = null;
      this.auditSnapshot = null;
      await this.load();
    });
  }
  async search() {
    await this.run(async () => {
      this.rows = [];
      this.page = 0;
      await this.load();
    });
  }
  async chooseCollection(entity: string) {
    if (!(await this.discard())) return;
    this.entity = entity;
    this.sleepFilter = 'all';
    this.sleepCounts = {};
    this.values = null;
    this.sleepPreview.set(null);
    this.fields = [];
    this.rows = [];
    this.query = '';
    await this.search();
  }
  private async load(refresh = false) {
    const generation = this.generation;
    if (this.section === 'messages') return;
    if (this.section === 'content') {
      const [result, fields, dayFields] = await Promise.all([
        this.api(
          'GET',
          `/content/${this.entity}?q=${encodeURIComponent(this.query)}&page=${this.page}${this.entity === 'sleep-stories' ? '&filter=' + this.sleepFilter : ''}`,
        ),
        this.api<Field[]>('GET', `/schema/${this.entity}`),
        this.entity === 'novenas'
          ? this.api<Field[]>('GET', '/schema/novena-days')
          : Promise.resolve([]),
      ]);
      if (generation !== this.generation) return;
      this.rows = result.items;
      this.sharedSleep = this.entity === 'sleep-stories' && result.shared === true;
      this.sleepCounts = result.counts || {};
      this.hasMore = result.hasMore;
      this.fields = fields;
      this.dayFields = dayFields.filter((f) => !['id', 'novena_id', 'day_number'].includes(f.name));
    } else if (this.section === 'users') {
      const result = await this.api(
        'GET',
        `/directory?q=${encodeURIComponent(this.query)}&page=${this.page}&status=${this.statusFilter}&activity=${this.activityFilter}&refresh=${refresh}`,
      );
      if (generation !== this.generation) return;
      this.rows = result.items;
      this.hasMore = result.hasMore;
      this.summary = result.summary;
      this.syncedAt = result.syncedAt;
    } else {
      const result = await this.api(
        'GET',
        `/audit?page=${this.page}&q=${encodeURIComponent(this.auditFilter)}&entity=${encodeURIComponent(this.auditKind)}`,
      );
      if (generation !== this.generation) return;
      this.rows = result.items;
      this.hasMore = result.hasMore;
    }
  }
  async refreshUsers() {
    await this.run(async () => {
      this.page = 0;
      await this.load(true);
    });
  }
  async turnPage(delta: number) {
    await this.run(async () => {
      const before = this.page;
      this.page += delta;
      try {
        await this.load();
      } catch (error) {
        this.page = before;
        throw error;
      }
    });
  }
  private cacheTerms(kind: string, rows: Row[]) {
    this.terms[kind] ||= {};
    for (const row of rows) this.terms[kind][String(row['id'])] = row;
  }
  private acceptContent(result: Row) {
    this.sharedSleep = this.entity === 'sleep-stories' && result['shared'] === true;
    this.hasPublishedSleepVersion = result['hasPublishedVersion'] === true;
    this.links = result['links'] || {};
    this.tags = (this.links['tags'] || []).join(', ');
    for (const [kind, rows] of Object.entries(result['related'] || {}))
      this.cacheTerms(kind, rows as Row[]);
    this.values = result['values'];
    this.rosaryEditions = this.isGuidedRosary() ? result['rosaryEditions'] ?? null : null;
    this.rosaryCardVersion=result['rosaryCardVersion'] ?? '';
    if(this.rosaryEditions && result['rosaryCardDraft']) {
      Object.assign(this.values!,result['rosaryCardDraft'].values);
      if(result['rosaryCardDraft'].tags) this.tags=result['rosaryCardDraft'].tags.join(', ');
    }
    for(const [lang, editor] of Object.entries(this.rosaryEditions ?? {})) {
      if(editor.draft) this.applyEdition(this.values!,lang,editor.draft);
      this.values!['rosary_status_'+lang]=editor.status==='archived'?'archived':'draft';
    }
    this.version = result['version'];
    this.editingId = String(this.values!['id']);
    this.creating = false;
    this.reason = '';
    this.confirmPublish = false;
    this.newDays = [];
    this.language = 'en';
    this.capture();
    if (this.entity === 'sleep-stories')
      setTimeout(() => {
        void this.refreshSleepPreview();
      });
    setTimeout(() => {
      const heading = this.editorHeading?.nativeElement;
      if (heading?.isConnected) {
        heading.focus({ preventScroll: true });
        heading.scrollIntoView({ block: 'start' });
      }
    });
  }
  async edit(row: Row) {
    if (!(await this.discard())) return;
    await this.run(async () => {
      const id = encodeURIComponent(row['id']);
      const result = await this.api('GET', `/content/${this.entity}/${id}`);
      const days =
        this.entity === 'novenas' ? await this.api('GET', `/novenas/${id}/days`) : { items: [] };
      this.acceptContent(result);
      this.novenaDays = days.items;
    });
  }
  async create() {
    if (!this.fields.length) return;
    if (!(await this.discard())) return;
    this.newDays =
      this.entity === 'novenas'
        ? Array.from({ length: 9 }, (_, i) =>
            Object.fromEntries(
              this.dayFields.map((f) => [
                f.name,
                f.name === 'title_en'
                  ? `Day ${i + 1}`
                  : f.name === 'title_es'
                    ? `Día ${i + 1}`
                    : f.name === 'title_pl'
                      ? `Dzień ${i + 1}`
                      : '',
              ]),
            ),
          )
        : [];
    this.links = {};
    if (['prayers', 'saints', 'novenas'].includes(this.entity)) this.links['tags'] = [];
    for (const kind of this.relationKinds()) this.links[kind] = [];
    this.tags = '';
    this.values = {};
    this.creating = true;
    this.rosaryEditions = null;
    this.editingId = '';
    this.reason = '';
    this.confirmPublish = false;
    this.language = 'en';
    for (const field of this.fields)
      if (!field.generated) this.values[field.name] = field.type === 'text' ? '' : null;
    if (this.entity === 'novenas') this.values['duration_days'] = 9;
    if (this.entity === 'sleep-stories') {
      this.values['status'] = 'draft';
      this.values['sort_order'] = 0;
      this.values['kind'] = 'story';
    }
    this.capture();
  }
  relationKinds() {
    return ['saints', 'novenas'].includes(this.entity) ? ['intentions', 'patronages'] : [];
  }

  selectedTerms(kind: string) {
    return (this.links[kind] || []).map(
      (id) => this.terms[kind]?.[id] || { id, title: 'Term ' + id },
    );
  }
  unlink(kind: string, id: string) {
    this.links[kind] = this.links[kind].filter((value) => value !== id);
  }
  async openPicker(kind: string) {
    this.pickerKind = kind;
    this.pickerQuery = '';
    this.pickerPage = 0;
    this.pickerRows = [];
    this.pickerSelection = [...(this.links[kind] || [])];
    this.termStage = 'choose';
    this.openDialog('terms');
    await this.searchTerms();
  }
  scheduleTermSearch() {
    clearTimeout(this.termSearchTimer);
    this.termSearchTimer = setTimeout(() => {
      if (this.dialog !== 'terms' || this.termStage !== 'choose') return;
      if (this.busy()) {
        this.scheduleTermSearch();
        return;
      }
      void this.searchTerms();
    }, 300);
  }
  async searchTerms(page = 0) {
    clearTimeout(this.termSearchTimer);
    const query = this.pickerQuery;
    await this.run(async () => {
      const result = await this.api(
        'GET',
        `/content/${this.pickerKind}?q=${encodeURIComponent(this.pickerQuery)}&page=${page}`,
      );
      if (query !== this.pickerQuery) return;
      this.pickerRows = page === 0 ? result.items : [...this.pickerRows, ...result.items];
      this.pickerPage = page;
      this.pickerMore = result.hasMore;
      this.cacheTerms(this.pickerKind, result.items);
    });
  }
  togglePicker(id: string, checked: boolean) {
    this.pickerSelection = checked
      ? [...new Set([...this.pickerSelection, id])]
      : this.pickerSelection.filter((value) => value !== id);
  }
  applyTerms() {
    this.links[this.pickerKind] = [...this.pickerSelection];
    this.closeDialog();
  }
  createTerm() {
    this.termDraft = { label_en: this.pickerQuery, label_es: '', label_pl: '' };
    this.termEditingId = '';
    this.termReason = '';
    this.termStage = 'edit';
    this.dialogError = '';
  }
  async editSelectedTerm(kind: string, row: Row) {
    this.pickerKind = kind;
    this.pickerSelection = [...(this.links[kind] || [])];
    this.pickerRows = [];
    this.pickerQuery = '';
    this.pickerMore = false;
    this.termStage = 'choose';
    this.openDialog('terms');
    await this.editTerm(row);
  }
  async editTerm(row: Row) {
    await this.run(async () => {
      const result = await this.api('GET', `/content/${this.pickerKind}/${row['id']}`);
      this.termDraft = result.values;
      this.termVersion = result.version;
      this.termEditingId = String(row['id']);
      this.termReason = '';
      this.termStage = 'edit';
    });
  }
  async saveTerm() {
    await this.run(async () => {
      const result = this.termEditingId
        ? await this.api('PUT', `/content/${this.pickerKind}/${this.termEditingId}`, {
            values: this.termDraft,
            version: this.termVersion,
            reason: this.termReason,
            links: {},
          })
        : await this.api('POST', `/terms/${this.pickerKind}`, {
            labels: this.termDraft,
            reason: this.termReason,
          });
      const row = { id: String(result.values.id), title: result.values.label_en };
      this.cacheTerms(this.pickerKind, [row]);
      if (!this.termEditingId)
        this.pickerSelection = [...new Set([...this.pickerSelection, row.id])];
      this.pickerRows = [row, ...this.pickerRows.filter((existing) => existing['id'] !== row.id)];
      this.termStage = 'choose';
      this.termDraft = {};
      this.termReason = '';
      this.message.set('Shared term saved. Apply the selection to link it to this item.');
    });
  }
  private ensureIdentifiers() {
    if (
      !this.creating ||
      !this.values ||
      !['saints', 'prayers', 'novenas', 'intentions', 'patronages', 'sleep-stories'].includes(
        this.entity,
      )
    )
      return;
    const name = String(
      this.values['name_en'] || this.values['title_en'] || this.values['label_en'] || '',
    );
    const slug =
      name
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '')
        .toLowerCase()
        .replace(/[^a-z0-9]+/g, '-')
        .replace(/^-|-$/g, '') || 'content';
    this.values['slug'] ||= slug + '-' + crypto.randomUUID().slice(0, 8);
    if (this.fields.some((f) => f.name === 'id' && !f.generated))
      this.values['id'] ||= this.values['slug'];
    if (this.entity === 'saints') this.values['name'] ||= name;
  }
  isSleepDraft() {
    return this.entity === 'sleep-stories' && this.values?.['status'] !== 'published';
  }
  reviewPublish() {
    if (this.rosaryEditions && (!this.rosaryHasChanges() || this.rosaryNeedsAudio() || !this.values?.['body_'+this.language]?.trim())) {
      this.error.set(true); this.message.set('Check the selected language, transcript and recording before saving.'); return;
    }
    const missing = this.sleepMissingFields();
    if (missing.length) {
      this.error.set(true);
      this.message.set(
        'Before publishing, add: ' +
          missing.join(', ') +
          '. You can save a draft while these are missing.',
      );
      return;
    }
    this.reason = '';
    this.confirmPublish = false;
    this.openDialog('publish');
  }
  async publish() {
    if (!this.values || !this.confirmPublish || this.reason.trim().length < 3) return;
    await this.run(async () => {
      if (this.rosaryEditions) { await this.saveEdition(); return; }
      this.ensureIdentifiers();
      const path =
        `/content/${this.entity}` + (this.creating ? '' : '/' + encodeURIComponent(this.editingId));
      const result = await this.api(this.creating ? 'POST' : 'PUT', path, {
        values: this.values,
        ...(this.creating && this.entity === 'novenas' ? { days: this.newDays } : {}),
        links: {
          ...this.links,
          ...('tags' in this.links
            ? {
                tags: this.tags
                  .split(',')
                  .map((t) => t.trim())
                  .filter(Boolean),
              }
            : {}),
        },
        version: this.version,
        reason: this.reason,
      });
      this.acceptContent(result);
      this.closeDialog();
      this.message.set(
        result.message ||
          (this.entity === 'sleep-stories'
            ? this.sleepSaveMessage()
            : 'Published. The updated content will appear when the app refreshes.'),
      );
    });
  }
  sleepSaveLabel(): string {
    switch (this.values?.['status']) {
      case 'published':
        return 'Publish recording';
      case 'coming_soon':
        return 'Save members-only preview';
      case 'archived':
        return 'Archive recording';
      default:
        return 'Save draft';
    }
  }
  sleepSaveMessage(): string {
    switch (this.values?.['status']) {
      case 'published':
        return 'Recording published for registered users.';
      case 'coming_soon':
        return 'Members-only preview saved. Audio remains Coming soon.';
      case 'archived':
        return 'Recording archived and hidden. Restore it by changing Availability and saving.';
      default:
        return 'Draft saved. It remains hidden from the apps.';
    }
  }
  async refreshSleepPreview() {
    const request = ++this.sleepPreviewRequest;
    this.sleepPreview.set(null);
    if (this.entity !== 'sleep-stories' || !this.values) return;
    const values = this.values,
      generation = this.generation;
    if (!values['cover_key'] && !values['audio_media_id']) return;
    try {
      const preview = await this.api('POST', '/sleep-media/preview', {
        coverKey: values['cover_key'] || '',
        audioId: values['audio_media_id'] || '',
      });
      if (
        request === this.sleepPreviewRequest &&
        generation === this.generation &&
        values === this.values
      )
        this.sleepPreview.set(preview);
    } catch {
      if (
        request === this.sleepPreviewRequest &&
        generation === this.generation &&
        values === this.values
      ) {
        this.error.set(true);
        this.message.set('Could not load the media preview. Try selecting the cover again.');
      }
    }
  }
  async uploadSleepMedia(event: Event, kind: 'cover' | 'audio', rosaryLanguage?: string) {
    const input = event.target as HTMLInputElement,
      file = input.files?.[0];
    if (!file || !this.values) return;
    if (rosaryLanguage && (!this.isGuidedRosary() || kind !== 'audio' || !['en','es','pl'].includes(rosaryLanguage))) return;
    const max = (kind === 'cover' ? 5 : 64) * 1024 * 1024;
    if (file.size > max) {
      this.error.set(true);
      this.message.set(`Choose a ${kind} up to ${kind === 'cover' ? 5 : 64} MB.`);
      input.value = '';
      return;
    }
    const values = this.values,
      generation = this.generation;
    this.uploading.set(true);
    await this.run(async () => {
      const data = new FormData();
      data.append('file', file);
      const result = await this.api('POST', rosaryLanguage && this.rosaryEditions ? '/rosary-media/audio' : '/sleep-media/' + kind, data);
      if (generation !== this.generation || values !== this.values) return;
      if (rosaryLanguage) {
        values['playback_' + rosaryLanguage] = null;
        values['audio_media_id_' + rosaryLanguage] = result.id;
        this.rosaryPreview.set(null);
        this.message.set('Recording uploaded for ' + rosaryLanguage.toUpperCase() + '. Preview it, then save the entry to attach it.');
        return;
      }
      if (kind === 'cover') values['cover_key'] = result.coverKey;
      else values['audio_media_id'] = result.id;
      this.message.set(
        'Private media uploaded. Preview it, then save the entry. Choose Published when the recording is ready.',
      );
    });
    this.uploading.set(false);
    input.value = '';
    if (!rosaryLanguage) await this.refreshSleepPreview();
  }
  removeSleepAudio() {
    if (!this.values) return;
    this.values['audio_media_id'] = null;
    if (this.values['status'] === 'published') this.values['status'] = 'coming_soon';
    void this.refreshSleepPreview();
  }
  archiveSleepRecording() {
    if (!this.values) return;
    this.values['status'] = 'archived';
    this.reviewPublish();
  }
  async uploadImage(event: Event) {
    const input = event.target as HTMLInputElement,
      file = input.files?.[0];
    if (!file || !this.values) return;
    if (!['image/jpeg', 'image/png'].includes(file.type) || file.size > 5 * 1024 * 1024) {
      this.error.set(true);
      this.message.set('Choose a JPEG or PNG image up to 5 MB.');
      input.value = '';
      return;
    }
    this.uploading.set(true);
    const generation = this.generation;
    const values = this.values;
    await this.run(async () => {
      const prepared = await this.prepareImage(file);
      if (generation !== this.generation || values !== this.values) return;
      const form = new FormData();
      form.append('image', prepared);
      const result = await this.api('POST', '/images', form);
      this.values!['image_url'] = this.origin + result.path;
      this.message.set('Image uploaded. Publish this item to replace its current image.');
    });
    this.uploading.set(false);
    input.value = '';
  }
  imageFailed(url: string) {
    this.failedImages.add(url);
  }
  imageVisible(url: string) {
    return !!url && !this.failedImages.has(url);
  }
  hasImage() {
    return ['saints', 'prayers', 'novenas'].includes(this.entity);
  }
  dayTitle(row: Row) {
    const day = 'Day ' + row['day_number'];
    const title = row['title']?.trim();
    return title && title.toLowerCase() !== day.toLowerCase() ? day + ' · ' + title : day;
  }
  async editNovenaDay(row: Row) {
    if (!(await this.discard())) return;
    await this.run(async () => {
      const parent = { id: this.editingId, title: this.editorTitle() };
      const [result, fields] = await Promise.all([
        this.api('GET', `/content/novena-days/${encodeURIComponent(row['id'])}`),
        this.api<Field[]>('GET', '/schema/novena-days'),
      ]);
      this.parentNovena = parent;
      this.entity = 'novena-days';
      this.fields = fields;
      this.acceptContent(result);
    });
  }
  async backToNovena() {
    if (!this.parentNovena || !(await this.discard())) return;
    const id = encodeURIComponent(this.parentNovena['id']);
    await this.run(async () => {
      const [result, fields, days] = await Promise.all([
        this.api('GET', `/content/novenas/${id}`),
        this.api<Field[]>('GET', '/schema/novenas'),
        this.api('GET', `/novenas/${id}/days`),
      ]);
      this.entity = 'novenas';
      this.fields = fields;
      this.acceptContent(result);
      this.novenaDays = days.items;
      this.parentNovena = null;
    });
  }
  async openUser(id: string, page = 0) {
    await this.run(async () => {
      this.user = await this.api('GET', `/users/${encodeURIComponent(id)}?page=${page}`);
      this.userId = id;
      this.userPage = page;
    });
  }
  async openAudit(id: number) {
    await this.run(async () => {
      this.auditSnapshot = await this.api('GET', `/audit/${id}`);
    });
  }
  stats() {
    return [
      ['Registered accounts', this.summary['registrations']],
      ['Email verified', this.summary['verified']],
      ['Active in 7 days', this.summary['active_7d']],
      ['Active in 30 days', this.summary['active_30d']],
      ['Praying a novena', this.summary['active_novenas']],
      ['Completed novenas', this.summary['completed_novenas']],
    ];
  }
  rowMeta(row: Row) {
    if (['intentions', 'patronages'].includes(this.entity))
      return `${row['saint_count'] ?? 0} saints · ${row['novena_count'] ?? 0} novenas`;
    if (this.entity === 'saints' && row['feast_month'] && row['feast_day'])
      return (
        'Feast · ' +
        new Intl.DateTimeFormat('en', { month: 'short', day: 'numeric', timeZone: 'UTC' }).format(
          new Date(Date.UTC(2000, row['feast_month'] - 1, row['feast_day'])),
        )
      );
    if (this.entity === 'novenas') return `${row['duration_days'] || 9}-day novena`;
    if (this.entity === 'sleep-stories')
      return `Bible story · ${this.statusLabel(row['status'])}`;
    if (this.entity === 'prayers') return this.statusLabel(row['category'] || 'Prayer');
    return 'Day ' + (row['day_number'] || '—');
  }
  collectionTitle() {
    if (this.entity === 'novena-days') return 'Novena day';
    return this.collections.find((collection) => collection[0] === this.entity)?.[1] || 'Content';
  }
  editorTitle() {
    if (this.entity === 'novena-days' && this.values)
      return this.dayTitle({ ...this.values, title: this.values['title_en'] });
    return (
      this.values?.['name_en'] ||
      this.values?.['title_en'] ||
      this.values?.['label_en'] ||
      'Untitled'
    );
  }
  generalFields() {
    return this.fields.filter(
      (field) =>
        !/_(en|es|pl)$/.test(field.name) &&
        !['id', 'slug', 'image_url'].includes(field.name) &&
        !(
          this.entity === 'sleep-stories' &&
          ['cover_key', 'audio_media_id', 'audio_url', 'kind'].includes(field.name)
        ) &&
        !(this.entity === 'novena-days' && field.name === 'novena_id'),
    );
  }
  localizedFields() {
    return this.fields.filter((field) => field.name.endsWith('_' + this.language) && !/^(audio_media_id_|playback_)/.test(field.name));
  }
  dayLanguageFields() {
    return this.dayFields.filter((field) => field.name.endsWith('_' + this.language));
  }
  essential(name: string) {
    return (
      /^(name_en|title_en|label_en|novena_id|day_number|feast_month|feast_day|duration_days|category)$/.test(
        name,
      ) && !(this.entity === 'novena-days' && name === 'title_en')
    );
  }
  label(name: string) {
    if (this.isGuidedRosary() && name.startsWith('body_')) return 'Guided prayer transcript';
    if (this.isGuidedRosary() && name.startsWith('note_')) return 'Rosary card description';
    if (name.startsWith('audio_media_id_')) return 'Narration (' + name.slice(-2).toUpperCase() + ')';
    if (name === 'name') return 'Canonical name';
    const result = name.replace(/_(en|es|pl)$/, '').replace(/_/g, ' ');
    return result.charAt(0).toUpperCase() + result.slice(1);
  }
  statusLabel(value: string) {
    return (value || 'Unknown')
      .toLowerCase()
      .replace(/_/g, ' ')
      .replace(/^./, (char) => char.toUpperCase());
  }
  readonlyField(field: Field) {
    return (
      (this.entity === 'novenas' && field.name === 'duration_days') ||
      (!this.creating && ['id', 'slug', 'novena_id', 'day_number'].includes(field.name))
    );
  }
  longField(name: string) {
    return /body|prayer_|reflection|scripture|biography|summary|description|note_|transcript_/.test(
      name,
    );
  }
}
