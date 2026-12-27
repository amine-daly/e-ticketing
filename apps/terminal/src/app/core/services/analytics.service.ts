import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from 'src/environments/environment';

export type AnalyticsPeriod = 'YEAR' | 'MONTH' | 'WEEK';

export interface DashboardKpiResponse {
  period: AnalyticsPeriod;
  currency: string;
  availableCurrencies: string[];
  revenue: number;
  revenueDeltaPct: number;
  ticketsSold: number;
  ticketsDeltaPct: number;
  ordersCount: number;
  ordersDeltaPct: number;
  newCustomers: number;
  customersDeltaPct: number;
  pendingRefunds: number;
  cancellationRatePct: number;
  activeTrips: number;
  generatedAt: string;
}

export interface SeriesDto {
  name: string;
  data: number[];
}

export interface ChartSeriesResponse {
  period: AnalyticsPeriod;
  currency?: string | null;
  availableCurrencies: string[];
  categories: string[];
  series: SeriesDto[];
  subtitleTotal: number;
  secondaryTotal: number;
}

export interface StatusBreakdownResponse {
  period: AnalyticsPeriod;
  labels: string[];
  counts: number[];
  total: number;
  pendingRefunds: number;
}

export interface TopRouteDto {
  tripId: string;
  routeLabel: string;
  ticketsSold: number;
  revenue: number;
  currency: string;
  departureDate?: string | null;
}

export interface TopRoutesResponse {
  period: AnalyticsPeriod;
  currency: string;
  routes: TopRouteDto[];
}

export interface AnalyticsQueryParams {
  period: AnalyticsPeriod;
  companyId?: string | null;
  posId?: string | null;
  currency?: string | null;
  limit?: number;
}

@Injectable({
  providedIn: 'root',
})
export class AnalyticsService {
  private readonly baseUrl = `${environment.apiBase}/analytics`;

  constructor(private http: HttpClient) {}

  getKpis(query: AnalyticsQueryParams): Observable<DashboardKpiResponse> {
    return this.http.get<DashboardKpiResponse>(`${this.baseUrl}/kpis`, {
      params: this.buildParams(query),
    });
  }

  getRevenueAndTickets(
    query: AnalyticsQueryParams,
  ): Observable<ChartSeriesResponse> {
    return this.http.get<ChartSeriesResponse>(
      `${this.baseUrl}/revenue-tickets`,
      { params: this.buildParams(query) },
    );
  }

  getOrders(query: AnalyticsQueryParams): Observable<ChartSeriesResponse> {
    return this.http.get<ChartSeriesResponse>(`${this.baseUrl}/orders`, {
      params: this.buildParams(query),
    });
  }

  getChannels(query: AnalyticsQueryParams): Observable<ChartSeriesResponse> {
    return this.http.get<ChartSeriesResponse>(`${this.baseUrl}/channels`, {
      params: this.buildParams(query),
    });
  }

  getCustomers(query: AnalyticsQueryParams): Observable<ChartSeriesResponse> {
    return this.http.get<ChartSeriesResponse>(`${this.baseUrl}/customers`, {
      params: this.buildParams(query),
    });
  }

  getTicketStatus(
    query: AnalyticsQueryParams,
  ): Observable<StatusBreakdownResponse> {
    return this.http.get<StatusBreakdownResponse>(
      `${this.baseUrl}/ticket-status`,
      { params: this.buildParams(query) },
    );
  }

  getTopRoutes(query: AnalyticsQueryParams): Observable<TopRoutesResponse> {
    return this.http.get<TopRoutesResponse>(`${this.baseUrl}/top-routes`, {
      params: this.buildParams(query),
    });
  }

  private buildParams(query: AnalyticsQueryParams): HttpParams {
    let params = new HttpParams().set('period', query.period);
    if (query.companyId) {
      params = params.set('companyId', query.companyId);
    }
    if (query.posId) {
      params = params.set('posId', query.posId);
    }
    if (query.currency) {
      params = params.set('currency', query.currency);
    }
    if (query.limit) {
      params = params.set('limit', String(query.limit));
    }
    return params;
  }
}
