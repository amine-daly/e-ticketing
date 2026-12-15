import {
  buildExpressBookedBySegmentId,
  buildPhysicalOccupancyBySegmentId,
  computeRouteAvailableSeats,
  computeTripMaxPhysicalOccupancy,
} from './trip-inventory.helper';
import { SegmentType, TripType } from '../models/trip.model';

describe('trip-inventory.helper', () => {
  const sampleSegments: SegmentType[] = [
    {
      segmentId: 'seg-1',
      sequence: 1,
      departureTime: '2026-11-24T08:00:00Z',
      arrivalTime: '2026-11-24T10:00:00Z',
      maxBooking: 50,
      bookedCount: 10,
      basePrice: 15,
      distanceKm: 140,
      durationMinutes: 120,
    },
    {
      segmentId: 'seg-2',
      sequence: 2,
      departureTime: '2026-11-24T10:15:00Z',
      arrivalTime: '2026-11-24T12:15:00Z',
      maxBooking: 50,
      bookedCount: 18,
      basePrice: 20,
      distanceKm: 130,
      durationMinutes: 120,
    },
  ];

  const sampleTrip: Pick<TripType, 'bus' | 'segments' | 'expressSegments'> = {
    bus: { busId: 'bus-1', name: 'Comfort 50', totalSeats: 50 },
    segments: sampleSegments,
    expressSegments: [
      {
        expressSegmentId: 'exp-1',
        segmentsCovered: ['seg-1', 'seg-2'],
        price: 30,
        bookedCount: 5,
        validFrom: null,
        validUntil: null,
        active: true,
      },
    ],
  };

  it('builds express booked counts per covered segment', () => {
    const map = buildExpressBookedBySegmentId(sampleTrip);
    expect(map.get('seg-1')).toBe(5);
    expect(map.get('seg-2')).toBe(5);
  });

  it('builds physical occupancy combining local and express bookings', () => {
    const map = buildPhysicalOccupancyBySegmentId(sampleTrip);
    expect(map.get('seg-1')).toBe(15); // 10 local + 5 express
    expect(map.get('seg-2')).toBe(23); // 18 local + 5 express
  });

  it('computes max physical occupancy across all segments', () => {
    expect(computeTripMaxPhysicalOccupancy(sampleTrip)).toBe(23);
    expect(computeTripMaxPhysicalOccupancy(null)).toBe(0);
  });

  it('computes route available seats using bottleneck segment capacity', () => {
    // seg-1 remaining = 50 - 10 - 5 = 35; seg-2 remaining = 50 - 18 - 5 = 27
    expect(computeRouteAvailableSeats(sampleTrip, sampleSegments)).toBe(27);
  });

  it('returns 0 available seats when trip or segments are missing', () => {
    expect(computeRouteAvailableSeats(null, sampleSegments)).toBe(0);
    expect(computeRouteAvailableSeats(sampleTrip, [])).toBe(0);
  });
});
