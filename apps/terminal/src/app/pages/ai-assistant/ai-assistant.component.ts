import { CommonModule } from '@angular/common';
import { ChangeDetectorRef, Component } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  AiAskResponse,
  AiAssistantService,
  IngestResponse,
} from './ai-assistant.service';

interface ChatMessage {
  role: 'user' | 'assistant';
  text?: string;
  response?: AiAskResponse;
}

interface QuickPrompt {
  category: string;
  title: string;
  question: string;
}

@Component({
  selector: 'app-ai-assistant',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './ai-assistant.component.html',
  styleUrls: ['./ai-assistant.component.scss'],
})
export class AiAssistantComponent {
  question = '';
  loading = false;
  ingesting = false;
  error: string | null = null;
  ingestStatus: IngestResponse | null = null;
  messages: ChatMessage[] = [];
  selectedResponse: AiAskResponse | null = null;

  quickPrompts: QuickPrompt[] = [
    {
      category: 'Trips & Pricing',
      title: 'Scheduled trips & fares',
      question:
        'Which trips are currently scheduled and what are the segment & express prices?',
    },
    {
      category: 'Fleet',
      title: 'Buses & seat capacity',
      question: 'What buses do we have and what is their seat capacity?',
    },
    {
      category: 'Architecture',
      title: 'Bus locks & inventory',
      question:
        'How does the platform prevent double-assigning a bus or losing inventory?',
    },
  ];

  constructor(
    private aiService: AiAssistantService,
    private cdr: ChangeDetectorRef,
  ) {}

  askSample(sample: string): void {
    this.question = sample;
    this.submit();
  }

  selectResponse(response: AiAskResponse): void {
    this.selectedResponse = response;
  }

  clearChat(): void {
    this.messages = [];
    this.selectedResponse = null;
    this.error = null;
  }

  submit(): void {
    const q = this.question.trim();
    if (!q || this.loading) {
      return;
    }

    this.messages.push({ role: 'user', text: q });
    this.question = '';
    this.loading = true;
    this.error = null;

    this.aiService.ask(q).subscribe({
      next: (res) => {
        this.messages.push({ role: 'assistant', response: res });
        this.selectedResponse = res;
        this.loading = false;
        this.cdr.markForCheck();
      },
      error: (err) => {
        this.error =
          err?.error?.message ||
          err?.message ||
          'Failed to query Gemini RAG assistant.';
        this.loading = false;
        this.cdr.markForCheck();
      },
    });
  }

  reindex(): void {
    if (this.ingesting) {
      return;
    }
    this.ingesting = true;
    this.error = null;
    this.aiService.ingest().subscribe({
      next: (res) => {
        this.ingestStatus = res;
        this.ingesting = false;
        this.cdr.markForCheck();
      },
      error: (err) => {
        this.error =
          err?.error?.message ||
          err?.message ||
          'Failed to re-index company knowledge.';
        this.ingesting = false;
        this.cdr.markForCheck();
      },
    });
  }

  confidenceBadgeClass(confidence: string): string {
    const normalized = (confidence || '').toUpperCase();
    if (normalized === 'HIGH') {
      return 'badge-light-success';
    }
    if (normalized === 'LOW') {
      return 'badge-light-danger';
    }
    return 'badge-light-warning';
  }

  sourceBadgeClass(sourceType: string): string {
    switch ((sourceType || '').toUpperCase()) {
      case 'TRIP':
        return 'badge-light-primary';
      case 'BUS':
        return 'badge-light-info';
      case 'POLICY':
        return 'badge-light-success';
      default:
        return 'badge-light-secondary';
    }
  }

  scorePercent(score: number): number {
    return Math.max(0, Math.min(100, Math.round((score || 0) * 100)));
  }
}
