import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output } from '@angular/core';
import { TranslateModule } from '@ngx-translate/core';
import {
  AnalyticsPeriod,
  TopRouteDto,
} from 'src/app/core/services/analytics.service';

@Component({
  selector: 'app-top-routes-card',
  standalone: true,
  imports: [CommonModule, TranslateModule],
  templateUrl: './top-routes-card.component.html',
})
export class TopRoutesCardComponent {
  @Input() routes: TopRouteDto[] = [];
  @Input() currency = 'TND';
  @Input() period: AnalyticsPeriod = 'YEAR';
  @Input() loading = false;
  @Input() error = false;

  @Output() periodChange = new EventEmitter<AnalyticsPeriod>();
  @Output() retry = new EventEmitter<void>();

  selectPeriod(next: AnalyticsPeriod): void {
    if (this.period === next || this.loading) {
      return;
    }
    this.periodChange.emit(next);
  }
}
