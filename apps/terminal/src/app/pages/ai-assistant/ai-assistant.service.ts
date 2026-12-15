import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

export interface AiCitation {
  sourceType: string;
  title: string;
  snippet: string;
}

export interface RetrievedChunk {
  sourceType: string;
  sourceId: string;
  title: string;
  content: string;
  score: number;
}

export interface AiAskResponse {
  answer: string;
  confidence: string;
  tenantId: string;
  model: string;
  citations: AiCitation[];
  retrievedChunks: RetrievedChunk[];
}

export interface IngestResponse {
  tenantId: string;
  chunksIndexed: number;
  embeddingModel: string;
}

@Injectable({ providedIn: 'root' })
export class AiAssistantService {
  private readonly baseUrl = `${environment.apiBase}/ai`;

  constructor(private http: HttpClient) {}

  ask(question: string): Observable<AiAskResponse> {
    return this.http.post<AiAskResponse>(`${this.baseUrl}/ask`, { question });
  }

  ingest(): Observable<IngestResponse> {
    return this.http.post<IngestResponse>(`${this.baseUrl}/ingest`, {});
  }
}
