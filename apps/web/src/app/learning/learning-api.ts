import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom, timeout } from 'rxjs';
import { SANCTUARY_API_BASE_URL } from '../core/api/sanctuary-api.config';
export type Audience = 'family' | 'explore' | 'deepen';
export interface LearningProfile {
  audience?: Audience;
  level?: number;
}
export interface LearningSource {
  title: string;
  url: string;
}
export interface LearningSummary {
  id: string;
  slug: string;
  title: string;
  summary: string;
  audience: Audience;
  unitKey: string;
  unitTitle: string;
  position: number;
  level: number;
  completed: boolean;
}
export interface LearningPrompt {
  id: string;
  prompt: string;
  options: string[];
}
export interface LearningFeedback {
  questionId: string;
  selected: number;
  correctOption: number;
  correct: boolean;
  explanation: string;
  sources: LearningSource[];
}
export interface LearningLesson {
  id: string;
  title: string;
  reading: string;
  sources: LearningSource[];
  questions: LearningPrompt[];
}
export interface LearningRun {
  id: string;
  mode: string;
  lessonId: string | null;
  day: string | null;
  questions: LearningPrompt[];
  answers: LearningFeedback[];
  score: number;
  completed: boolean;
}
export interface LearningCard {
  id: string;
  prompt: string;
  answer: string;
  explanation: string;
  sources: LearningSource[];
}
export interface LearningPage<T> {
  items: T[];
  nextCursor: string | null;
}
export interface LearningDaily {
  day: string;
  resetsAt: string;
  questions: LearningPrompt[];
}
@Injectable({ providedIn: 'root' })
export class LearningApi {
  private http = inject(HttpClient);
  private base = inject(SANCTUARY_API_BASE_URL);
  request<T>(path: string, method = 'GET', body?: unknown): Promise<T> {
    return firstValueFrom(
      this.http
        .request<T>(method, this.base + path, body === undefined ? {} : { body })
        .pipe(timeout(20000)),
    );
  }
}
