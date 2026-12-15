import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { SeatService } from './seat.service';

describe('SeatService', () => {
  let service: SeatService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [SeatService, provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(SeatService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('gets seat map for a trip', () => {
    service.getMap('trip-7').subscribe((res) => {
      expect(res).toEqual({ tripId: 'trip-7', seats: [] });
    });

    const req = httpMock.expectOne('/api/trips/trip-7/seats');
    expect(req.request.method).toBe('GET');
    req.flush({ tripId: 'trip-7', seats: [] });
  });

  it('reserves seats for a trip', () => {
    const payload = { seats: [{ row: 1, col: 2 }], holdSeconds: 600 } as never;

    service.reserve('trip-7', payload).subscribe();

    const req = httpMock.expectOne('/api/trips/trip-7/seats:reserve');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(payload);
    req.flush({ ok: true });
  });
});
