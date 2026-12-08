package au.ridefare.app

import au.ridefare.app.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class FareEngineTest {
    // Tue 2026-12-08, 2pm: quiet weekday
    private val quiet = LocalDateTime.of(2026, 12, 8, 13, 0)
    private val fri11pm = LocalDateTime.of(2026, 12, 11, 23, 0)

    private fun input(dt: LocalDateTime, km: Double = 10.0, min: Double = 15.0) =
        FareInput(distanceKm = km, freeFlowMin = min, departure = dt)

    @Test fun offPeakMatchesRateCardBallpark() {
        // taxi-fare.com.au: 10 km / 20 min UberX is roughly $27-28 off-peak.
        val r = FareEngine.estimate(input(quiet, 10.0, 17.0))
        assertTrue("uber likely ${r.uber.band.likely}", r.uber.band.likelyPoint in 25.0..32.0)
        assertTrue(r.didi.band.likelyPoint < r.uber.band.likelyPoint)
        assertEquals(Service.DIDI, r.cheaper)
    }

    @Test fun bandsAreOrdered() {
        for (dt in listOf(quiet, fri11pm, LocalDateTime.of(2026, 12, 12, 1, 0))) {
            val r = FareEngine.estimate(input(dt))
            for (e in listOf(r.uber, r.didi)) {
                val b = e.band
                assertTrue(b.low.lo <= b.likely.lo)
                assertTrue(b.likely.lo <= b.likely.hi)
                assertTrue(b.likely.hi <= b.high.hi)
                assertTrue(b.lowPoint <= b.likelyPoint && b.likelyPoint <= b.highPoint)
            }
        }
    }

    @Test fun fridayNightCostsMoreThanQuietAfternoon() {
        val a = FareEngine.estimate(input(quiet)).uber.band.likelyPoint
        val b = FareEngine.estimate(input(fri11pm)).uber.band.likelyPoint
        assertTrue("$b > $a", b > a * 1.2)
    }

    @Test fun minimumFareApplies() {
        val r = FareEngine.estimate(input(quiet, 0.3, 1.0))
        assertTrue(r.uber.band.likelyPoint >= 9.0)
    }

    @Test fun newYearsEveSpike() {
        assertTrue(FareEngine.demandMultiplier(LocalDateTime.of(2026, 12, 31, 23, 0)) >= 2.0)
    }

    @Test fun xlForFivePassengers() {
        val r = FareEngine.estimate(input(quiet).copy(passengers = 5))
        assertEquals("UberXL", r.uber.product)
    }

    @Test fun holidays() {
        assertTrue(Holidays.isHoliday(java.time.LocalDate.of(2026, 12, 25)))
        assertTrue(Holidays.isHoliday(java.time.LocalDate.of(2026, 4, 3))) // Good Friday 2026
        assertFalse(Holidays.isHoliday(java.time.LocalDate.of(2026, 12, 8)))
    }

    @Test fun calibrationScalesFare() {
        val a = FareEngine.estimate(input(quiet)).uber.band.likelyPoint
        val b = FareEngine.estimate(input(quiet).copy(uberCalibration = 1.2)).uber.band.likelyPoint
        assertEquals(a * 1.2, b, 0.01)
    }

    @Test fun bestTimeFindsCheaperSlot() {
        val bt = FareEngine.bestTime(input(LocalDateTime.of(2026, 12, 8, 16, 30)))
        assertNotNull(bt)
        assertTrue(bt!!.departure.isAfter(LocalDateTime.of(2026, 12, 8, 16, 30)))
    }
}
