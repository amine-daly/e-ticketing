import { ChangeDetectorRef, Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import {
  NgbDropdownModule,
  NgbModal,
  NgbModalModule,
} from '@ng-bootstrap/ng-bootstrap';
import { Subject, interval, takeUntil } from 'rxjs';
import { AddPosModalComponent } from './add-pos-modal/add-pos-modal.component';
import { DeletePosModalComponent } from './delete-pos-modal/delete-pos-modal.component';
import { AssignCustomerModalComponent } from './assign-customer-modal/assign-customer-modal.component';
import { KpiCardsComponent } from './components/kpi-cards.component';
import { AnalyticsChartCardComponent } from './components/analytics-chart-card.component';
import { TopRoutesCardComponent } from './components/top-routes-card.component';
import { AuthService } from 'src/app/modules/auth';
import { AccountType } from 'src/app/core/models/account.model';
import { CompanyType } from 'src/app/core/models/company.model';
import { RoleEnum } from 'src/app/core/models/user-type';
import {
  AnalyticsPeriod,
  AnalyticsService,
  ChartSeriesResponse,
  DashboardKpiResponse,
  StatusBreakdownResponse,
  TopRoutesResponse,
} from 'src/app/core/services/analytics.service';
import { getChartCssColor } from 'src/app/_metronic/partials/content/widgets/charts/chart-widget.utils';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    TranslateModule,
    NgbDropdownModule,
    NgbModalModule,
    KpiCardsComponent,
    AnalyticsChartCardComponent,
    TopRoutesCardComponent,
  ],
  templateUrl: './dashboard.component.html',
  styleUrls: ['./dashboard.component.scss'],
})
export class DashboardComponent implements OnInit, OnDestroy {
  private readonly destroy$ = new Subject<void>();
  private readonly autoRefreshMs = 60_000;

  currentCompany: CompanyType | null = null;
  currentAccount: AccountType | null = null;
  accounts: AccountType[] = [];
  isAdmin = false;

  // Global controls
  globalPeriod: AnalyticsPeriod = 'YEAR';
  selectedCurrency: string | null = null;
  availableCurrencies: string[] = ['TND'];
  lastUpdated: Date | null = null;
  refreshing = false;

  // Per-card periods (default YEAR per user decision)
  revenuePeriod: AnalyticsPeriod = 'YEAR';
  ordersPeriod: AnalyticsPeriod = 'YEAR';
  channelsPeriod: AnalyticsPeriod = 'YEAR';
  customersPeriod: AnalyticsPeriod = 'YEAR';
  statusPeriod: AnalyticsPeriod = 'YEAR';
  topRoutesPeriod: AnalyticsPeriod = 'YEAR';

  // Data state
  kpis: DashboardKpiResponse | null = null;
  revenueChart: ChartSeriesResponse | null = null;
  ordersChart: ChartSeriesResponse | null = null;
  channelsChart: ChartSeriesResponse | null = null;
  customersChart: ChartSeriesResponse | null = null;
  statusChart: StatusBreakdownResponse | null = null;
  topRoutes: TopRoutesResponse | null = null;

  // Loading flags
  loadingKpis = false;
  loadingRevenue = false;
  loadingOrders = false;
  loadingChannels = false;
  loadingCustomers = false;
  loadingStatus = false;
  loadingTopRoutes = false;

  // Error flags
  errorRevenue = false;
  errorOrders = false;
  errorChannels = false;
  errorCustomers = false;
  errorStatus = false;
  errorTopRoutes = false;

  // Chart colors
  readonly revenueColors: string[];
  readonly ordersColors: string[];
  readonly channelsColors: string[];
  readonly customersColors: string[];
  readonly statusColors: string[];

  constructor(
    private modalService: NgbModal,
    private authService: AuthService,
    private analyticsService: AnalyticsService,
    private translate: TranslateService,
    private cdr: ChangeDetectorRef,
  ) {
    this.revenueColors = [
      getChartCssColor('--bs-primary'),
      getChartCssColor('--bs-success'),
    ];
    this.ordersColors = [
      getChartCssColor('--bs-warning'),
      getChartCssColor('--bs-gray-300'),
    ];
    this.channelsColors = [
      getChartCssColor('--bs-info'),
      getChartCssColor('--bs-primary'),
    ];
    this.customersColors = [getChartCssColor('--bs-success')];
    this.statusColors = [
      getChartCssColor('--bs-warning'),
      getChartCssColor('--bs-primary'),
      getChartCssColor('--bs-success'),
      getChartCssColor('--bs-gray-400'),
      getChartCssColor('--bs-danger'),
    ];

    this.authService.accounts$
      .pipe(takeUntil(this.destroy$))
      .subscribe((accounts) => {
        this.accounts = accounts || [];
        this.currentAccount = accounts?.[0] || null;
      });

    this.authService.currentUser$
      .pipe(takeUntil(this.destroy$))
      .subscribe((user) => {
        this.isAdmin = user?.role === RoleEnum.ADMIN;
      });
  }

  ngOnInit(): void {
    this.authService.company$
      .pipe(takeUntil(this.destroy$))
      .subscribe((company) => {
        const companyChanged = this.currentCompany?.id !== company?.id;
        this.currentCompany = company;
        if (companyChanged || !this.kpis) {
          this.selectedCurrency = null;
          this.refreshAll();
        }
      });

    // Visibility-aware background refresh every 60 seconds
    interval(this.autoRefreshMs)
      .pipe(takeUntil(this.destroy$))
      .subscribe(() => {
        if (typeof document !== 'undefined' && document.visibilityState === 'visible') {
          this.refreshAll(true);
        }
      });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  onCurrencyChange(currency: string): void {
    if (this.selectedCurrency === currency) {
      return;
    }
    this.selectedCurrency = currency;
    this.loadKpis();
    this.loadRevenueChart();
    this.loadChannelsChart();
    this.loadTopRoutes();
  }

  onGlobalPeriodChange(period: AnalyticsPeriod): void {
    this.globalPeriod = period;
    this.revenuePeriod = period;
    this.ordersPeriod = period;
    this.channelsPeriod = period;
    this.customersPeriod = period;
    this.statusPeriod = period;
    this.topRoutesPeriod = period;
    this.refreshAll();
  }

  refreshAll(silent = false): void {
    this.refreshing = !silent;
    this.loadKpis(silent);
    this.loadRevenueChart(silent);
    this.loadOrdersChart(silent);
    this.loadChannelsChart(silent);
    this.loadCustomersChart(silent);
    this.loadStatusChart(silent);
    this.loadTopRoutes(silent);
  }

  onRevenuePeriodChange(period: AnalyticsPeriod): void {
    this.revenuePeriod = period;
    this.loadRevenueChart();
  }

  onOrdersPeriodChange(period: AnalyticsPeriod): void {
    this.ordersPeriod = period;
    this.loadOrdersChart();
  }

  onChannelsPeriodChange(period: AnalyticsPeriod): void {
    this.channelsPeriod = period;
    this.loadChannelsChart();
  }

  onCustomersPeriodChange(period: AnalyticsPeriod): void {
    this.customersPeriod = period;
    this.loadCustomersChart();
  }

  onStatusPeriodChange(period: AnalyticsPeriod): void {
    this.statusPeriod = period;
    this.loadStatusChart();
  }

  onTopRoutesPeriodChange(period: AnalyticsPeriod): void {
    this.topRoutesPeriod = period;
    this.loadTopRoutes();
  }

  get activeCurrency(): string {
    return this.selectedCurrency || this.kpis?.currency || 'TND';
  }

  get revenueSubtitle(): string {
    if (!this.revenueChart) {
      return this.translate.instant('DASHBOARD.ANALYTICS.LOADING');
    }
    const rev = Number(this.revenueChart.subtitleTotal || 0).toLocaleString(
      undefined,
      { minimumFractionDigits: 2, maximumFractionDigits: 2 },
    );
    const tkt = Number(this.revenueChart.secondaryTotal || 0).toLocaleString();
    return `${rev} ${this.revenueChart.currency || this.activeCurrency} · ${tkt} ${this.translate.instant('DASHBOARD.ANALYTICS.UNITS.TICKETS')}`;
  }

  get ordersSubtitle(): string {
    if (!this.ordersChart) {
      return this.translate.instant('DASHBOARD.ANALYTICS.LOADING');
    }
    return `${Number(this.ordersChart.subtitleTotal || 0).toLocaleString()} ${this.translate.instant('DASHBOARD.ANALYTICS.UNITS.CONFIRMED_ORDERS')}`;
  }

  get channelsSubtitle(): string {
    if (!this.channelsChart) {
      return this.translate.instant('DASHBOARD.ANALYTICS.LOADING');
    }
    const total =
      Number(this.channelsChart.subtitleTotal || 0) +
      Number(this.channelsChart.secondaryTotal || 0);
    return `${total.toLocaleString(undefined, {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    })} ${this.channelsChart.currency || this.activeCurrency}`;
  }

  get customersSubtitle(): string {
    if (!this.customersChart) {
      return this.translate.instant('DASHBOARD.ANALYTICS.LOADING');
    }
    return `${Number(this.customersChart.subtitleTotal || 0).toLocaleString()} ${this.translate.instant('DASHBOARD.ANALYTICS.UNITS.NEW_CUSTOMERS')}`;
  }

  get statusSubtitle(): string {
    if (!this.statusChart) {
      return this.translate.instant('DASHBOARD.ANALYTICS.LOADING');
    }
    return `${Number(this.statusChart.total || 0).toLocaleString()} ${this.translate.instant('DASHBOARD.ANALYTICS.UNITS.TICKETS')} · ${this.statusChart.pendingRefunds} ${this.translate.instant('DASHBOARD.ANALYTICS.UNITS.PENDING_REFUNDS')}`;
  }

  loadKpis(silent = false): void {
    if (!silent) {
      this.loadingKpis = true;
    }
    this.analyticsService
      .getKpis({
        period: this.globalPeriod,
        companyId: this.currentCompany?.id,
        currency: this.selectedCurrency,
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.kpis = res;
          this.availableCurrencies =
            res.availableCurrencies && res.availableCurrencies.length > 0
              ? res.availableCurrencies
              : [res.currency || 'TND'];
          if (!this.selectedCurrency) {
            this.selectedCurrency = res.currency || this.availableCurrencies[0];
          }
          this.lastUpdated = new Date();
          this.loadingKpis = false;
          this.refreshing = false;
          this.cdr.markForCheck();
        },
        error: () => {
          this.loadingKpis = false;
          this.refreshing = false;
          this.cdr.markForCheck();
        },
      });
  }

  loadRevenueChart(silent = false): void {
    if (!silent) {
      this.loadingRevenue = true;
    }
    this.errorRevenue = false;
    this.analyticsService
      .getRevenueAndTickets({
        period: this.revenuePeriod,
        companyId: this.currentCompany?.id,
        currency: this.selectedCurrency,
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.revenueChart = res;
          this.loadingRevenue = false;
          this.cdr.markForCheck();
        },
        error: () => {
          this.errorRevenue = true;
          this.loadingRevenue = false;
          this.cdr.markForCheck();
        },
      });
  }

  loadOrdersChart(silent = false): void {
    if (!silent) {
      this.loadingOrders = true;
    }
    this.errorOrders = false;
    this.analyticsService
      .getOrders({
        period: this.ordersPeriod,
        companyId: this.currentCompany?.id,
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.ordersChart = res;
          this.loadingOrders = false;
          this.cdr.markForCheck();
        },
        error: () => {
          this.errorOrders = true;
          this.loadingOrders = false;
          this.cdr.markForCheck();
        },
      });
  }

  loadChannelsChart(silent = false): void {
    if (!silent) {
      this.loadingChannels = true;
    }
    this.errorChannels = false;
    this.analyticsService
      .getChannels({
        period: this.channelsPeriod,
        companyId: this.currentCompany?.id,
        currency: this.selectedCurrency,
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.channelsChart = res;
          this.loadingChannels = false;
          this.cdr.markForCheck();
        },
        error: () => {
          this.errorChannels = true;
          this.loadingChannels = false;
          this.cdr.markForCheck();
        },
      });
  }

  loadCustomersChart(silent = false): void {
    if (!silent) {
      this.loadingCustomers = true;
    }
    this.errorCustomers = false;
    this.analyticsService
      .getCustomers({
        period: this.customersPeriod,
        companyId: this.currentCompany?.id,
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.customersChart = res;
          this.loadingCustomers = false;
          this.cdr.markForCheck();
        },
        error: () => {
          this.errorCustomers = true;
          this.loadingCustomers = false;
          this.cdr.markForCheck();
        },
      });
  }

  loadStatusChart(silent = false): void {
    if (!silent) {
      this.loadingStatus = true;
    }
    this.errorStatus = false;
    this.analyticsService
      .getTicketStatus({
        period: this.statusPeriod,
        companyId: this.currentCompany?.id,
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.statusChart = res;
          this.loadingStatus = false;
          this.cdr.markForCheck();
        },
        error: () => {
          this.errorStatus = true;
          this.loadingStatus = false;
          this.cdr.markForCheck();
        },
      });
  }

  loadTopRoutes(silent = false): void {
    if (!silent) {
      this.loadingTopRoutes = true;
    }
    this.errorTopRoutes = false;
    this.analyticsService
      .getTopRoutes({
        period: this.topRoutesPeriod,
        companyId: this.currentCompany?.id,
        currency: this.selectedCurrency,
        limit: 5,
      })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (res) => {
          this.topRoutes = res;
          this.loadingTopRoutes = false;
          this.cdr.markForCheck();
        },
        error: () => {
          this.errorTopRoutes = true;
          this.loadingTopRoutes = false;
          this.cdr.markForCheck();
        },
      });
  }

  openAddPosModal(): void {
    const modalRef = this.modalService.open(AddPosModalComponent, {
      centered: true,
      size: 'md',
    });
    modalRef.componentInstance.account = this.currentAccount;
    modalRef.componentInstance.accounts = this.accounts;
  }

  openDeletePosModal(): void {
    const modalRef = this.modalService.open(DeletePosModalComponent, {
      centered: true,
      size: 'md',
    });
    modalRef.componentInstance.accounts = this.accounts;
    modalRef.result.then(
      (result) => {
        if (result) {
          this.refreshAll();
        }
      },
      () => {},
    );
  }

  openAssignCustomerModal(): void {
    const modalRef = this.modalService.open(AssignCustomerModalComponent, {
      centered: true,
      size: 'lg',
    });
    modalRef.componentInstance.account = this.currentAccount;
    modalRef.componentInstance.accounts = this.accounts;
  }
}
