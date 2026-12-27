import { CommonModule } from '@angular/common';
import {
  Component,
  EventEmitter,
  Input,
  OnChanges,
  Output,
  SimpleChanges,
} from '@angular/core';
import { TranslateModule } from '@ngx-translate/core';
import { NgApexchartsModule } from 'ng-apexcharts';
import { AnalyticsPeriod } from 'src/app/core/services/analytics.service';
import { getChartCssColor } from 'src/app/_metronic/partials/content/widgets/charts/chart-widget.utils';

@Component({
  selector: 'app-analytics-chart-card',
  standalone: true,
  imports: [CommonModule, TranslateModule, NgApexchartsModule],
  templateUrl: './analytics-chart-card.component.html',
})
export class AnalyticsChartCardComponent implements OnChanges {
  @Input() title = '';
  @Input() subtitle = '';
  @Input() chartType: 'bar' | 'area' | 'donut' = 'bar';
  @Input() height = 320;
  @Input() categories: string[] = [];
  @Input() series: { name: string; data: number[] }[] = [];
  @Input() donutLabels: string[] = [];
  @Input() donutValues: number[] = [];
  @Input() colors: string[] = [];
  @Input() currency?: string | null;
  @Input() isCurrencySeries: boolean[] = [];
  @Input() period: AnalyticsPeriod = 'YEAR';
  @Input() loading = false;
  @Input() error = false;
  @Input() showPeriodButtons = true;

  @Output() periodChange = new EventEmitter<AnalyticsPeriod>();
  @Output() retry = new EventEmitter<void>();

  chartOptions: any = null;
  isEmpty = true;

  ngOnChanges(_changes: SimpleChanges): void {
    this.buildChartOptions();
  }

  selectPeriod(next: AnalyticsPeriod): void {
    if (this.period === next || this.loading) {
      return;
    }
    this.periodChange.emit(next);
  }

  private buildChartOptions(): void {
    const labelColor = getChartCssColor('--bs-gray-500');
    const borderColor = getChartCssColor('--bs-gray-200');
    const resolvedColors =
      this.colors.length > 0
        ? this.colors
        : [
            getChartCssColor('--bs-primary'),
            getChartCssColor('--bs-gray-300'),
          ];

    if (this.chartType === 'donut') {
      const total = (this.donutValues || []).reduce(
        (acc, val) => acc + (Number(val) || 0),
        0,
      );
      this.isEmpty = total === 0;
      this.chartOptions = {
        series: this.donutValues,
        labels: this.donutLabels,
        chart: {
          fontFamily: 'inherit',
          type: 'donut',
          height: this.height,
        },
        colors: resolvedColors,
        legend: {
          show: true,
          position: 'bottom',
          labels: {
            colors: labelColor,
          },
        },
        dataLabels: {
          enabled: false,
        },
        stroke: {
          width: 2,
          colors: ['#ffffff'],
        },
        plotOptions: {
          pie: {
            donut: {
              size: '65%',
              labels: {
                show: true,
                total: {
                  show: true,
                  label: 'Total',
                  color: labelColor,
                  formatter: () => total.toLocaleString(),
                },
              },
            },
          },
        },
        tooltip: {
          style: { fontSize: '12px' },
          y: {
            formatter: (val: number) => `${val.toLocaleString()} tickets`,
          },
        },
      };
      return;
    }

    const total = (this.series || []).reduce(
      (sum, s) =>
        sum + (s.data || []).reduce((acc, v) => acc + (Number(v) || 0), 0),
      0,
    );
    this.isEmpty = total === 0;

    const currencyCode = this.currency;
    const isCurrencyFlags = this.isCurrencySeries;

    this.chartOptions = {
      series: this.series,
      chart: {
        fontFamily: 'inherit',
        type: this.chartType,
        height: this.height,
        toolbar: { show: false },
      },
      plotOptions:
        this.chartType === 'bar'
          ? {
              bar: {
                horizontal: false,
                columnWidth: '35%',
                borderRadius: 5,
              },
            }
          : {},
      legend: {
        show: this.series.length > 1,
        position: 'top',
        horizontalAlign: 'left',
        labels: { colors: labelColor },
      },
      dataLabels: { enabled: false },
      stroke:
        this.chartType === 'area'
          ? {
              curve: 'smooth',
              show: true,
              width: 3,
              colors: resolvedColors,
            }
          : {
              show: true,
              width: 2,
              colors: ['transparent'],
            },
      xaxis: {
        categories: this.categories,
        axisBorder: { show: false },
        axisTicks: { show: false },
        labels: {
          rotate: this.categories.length > 12 ? -45 : 0,
          style: { colors: labelColor, fontSize: '11px' },
        },
      },
      yaxis: {
        labels: {
          style: { colors: labelColor, fontSize: '12px' },
          formatter: (val: number) =>
            Number.isInteger(val) ? val.toLocaleString() : val.toFixed(0),
        },
      },
      fill:
        this.chartType === 'area'
          ? {
              type: 'gradient',
              gradient: {
                shadeIntensity: 1,
                opacityFrom: 0.3,
                opacityTo: 0.05,
                stops: [0, 100],
              },
            }
          : { opacity: 1 },
      tooltip: {
        style: { fontSize: '12px' },
        y: {
          formatter: (val: number, opts?: { seriesIndex?: number }) => {
            const idx = opts?.seriesIndex ?? 0;
            const formatAsCurrency =
              isCurrencyFlags.length > idx
                ? isCurrencyFlags[idx]
                : Boolean(currencyCode);
            if (formatAsCurrency && currencyCode) {
              return `${Number(val).toLocaleString(undefined, {
                minimumFractionDigits: 2,
                maximumFractionDigits: 2,
              })} ${currencyCode}`;
            }
            return Number(val).toLocaleString();
          },
        },
      },
      colors: resolvedColors,
      grid: {
        borderColor,
        strokeDashArray: 4,
        yaxis: { lines: { show: true } },
      },
    };
  }
}
