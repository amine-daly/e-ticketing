import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import {
  HttpTestingController,
  provideHttpClientTesting,
} from '@angular/common/http/testing';
import { BookingService } from './booking.service';
import { environment } from '../../environments/environment';
import {
  FrontofficeCreateHoldRequest,
  FrontofficeHoldResponse,
} from '../models/booking.model';

describe('BookingService', () => {
  let service: BookingService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        BookingService,
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    service = TestBed.inject(BookingService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('posts to single hold endpoint when passengers array is empty', () => {
    const payload: FrontofficeCreateHoldRequest = {
      holdToken: 'hold-abc',
      tripId: 'trip-1',
      originPlaceId: 'tunis',
      destinationPlaceId: 'sfax',
      pickupPointId: 'pickup-1',
      dropoffPointId: 'dropoff-1',
      contact: {
        firstName: 'Amine',
        lastName: 'Dali',
        email: 'amine@example.com',
        seatNo: '12',
      },
      passengers: [],
    };
    const mockResponse = { holdToken: 'hold-abc' } as FrontofficeHoldResponse;

    service.createFrontofficeHold(payload).subscribe((res) => {
      expect(res.holdToken).toBe('hold-abc');
    });

    const req = httpMock.expectOne(`${environment.apiBase}/frontoffice/bookings`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual(payload);
    req.flush(mockResponse);
  });

  it('posts to group hold endpoint when passengers array has entries', () => {
    const payload: FrontofficeCreateHoldRequest = {
      holdToken: 'hold-group',
      tripId: 'trip-1',
      originPlaceId: 'tunis',
      destinationPlaceId: 'sfax',
      pickupPointId: 'pickup-1',
      dropoffPointId: 'dropoff-1',
      contact: {
        firstName: 'Amine',
        lastName: 'Dali',
        email: 'amine@example.com',
        seatNo: '1A',
      },
      passengers: [
        { firstName: 'Sara', lastName: 'Ben Ali', seatNo: '1B' },
      ],
    };

    service.createFrontofficeHold(payload).subscribe();

    const req = httpMock.expectOne(
      `${environment.apiBase}/frontoffice/bookings/group`,
    );
    expect(req.request.method).toBe('POST');
    req.flush({ orderId: 'order-1', groupBooking: true });
  });

  it('confirms a group hold with company target payload', () => {
    const hold = {
      groupBooking: true,
      orderId: 'order-99',
      companyId: 'comp-1',
    } as FrontofficeHoldResponse;

    service.confirmFrontofficeHold(hold).subscribe();

    const req = httpMock.expectOne(
      `${environment.apiBase}/frontoffice/bookings/group/order-99/confirm`,
    );
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ target: { company: 'comp-1' } });
    req.flush({ ...hold, status: 'CONFIRMED' });
  });

  it('fetches route occupied seats with query params', () => {
    service
      .getRouteOccupiedSeats('trip-1', 'tunis', 'sousse')
      .subscribe((seats) => {
        expect(seats).toEqual(['1A', '2B']);
      });

    const req = httpMock.expectOne(
      (r) =>
        r.url ===
          `${environment.apiBase}/frontoffice/bookings/route-occupied-seats` &&
        r.params.get('tripId') === 'trip-1' &&
        r.params.get('originPlaceId') === 'tunis' &&
        r.params.get('destinationPlaceId') === 'sousse',
    );
    expect(req.request.method).toBe('GET');
    req.flush(['1A', '2B']);
  });
});
