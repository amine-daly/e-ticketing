import { CommonModule } from '@angular/common';
import { Component, Input } from '@angular/core';
import { TranslateModule } from '@ngx-translate/core';
import { DashboardKpiResponse } from 'src/app/core/services/analytics.service';

@Component({
  selector: 'app-kpi-cards',
  standalone: true,
  imports: [CommonModule, TranslateModule],
  templateUrl: './kpi-cards.component.html',
})
export class KpiCardsComponent {
  @Input() kpis: DashboardKpiResponse | null = null;
  @Input() loading = false;

  getDeltaBadgeClass(delta: number | undefined): string {
    const val = delta ?? 0;
    if (val > 0) {
      return 'badge-light-success text-success';
    }
    if (val < 0) {
      return 'badge-light-danger text-danger';
    }
    return 'badge-light-secondary text-gray-600';
  }

  formatDelta(delta: number | undefined): string {
    const val = delta ?? 0;
    const sign = val > 0 ? '+' : '';
    return `${sign}${val.toFixed(1)}%`;
  }
}
