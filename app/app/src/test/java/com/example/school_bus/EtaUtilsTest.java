package com.example.school_bus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.school_bus.utils.EtaUtils;

import org.junit.Test;

public class EtaUtilsTest {

    @Test
    public void distanceBetweenSamePointIsZero() {
        assertEquals(0d, EtaUtils.distanceMeters(41.3851, 2.1734, 41.3851, 2.1734), 0.001);
    }

    @Test
    public void distanceIsApproximateForKnownPoints() {
        // Plaza de Cataluña → Sagrada Família: unos 2,1 km en línea recta.
        double meters = EtaUtils.distanceMeters(41.3870, 2.1701, 41.4036, 2.1744);
        assertTrue("Distancia inesperada: " + meters, meters > 1700 && meters < 2300);
    }

    @Test
    public void etaRoundsUpAndHandlesZero() {
        assertEquals(0, EtaUtils.estimateMinutes(0));
        assertEquals(0, EtaUtils.estimateMinutes(-10));
        assertEquals(1, EtaUtils.estimateMinutes(10));
        assertEquals(2, EtaUtils.estimateMinutes(700));
        assertEquals(3, EtaUtils.estimateMinutes(1000));
    }

    @Test
    public void distanceFormattingSwitchesToKilometres() {
        assertEquals("10 m", EtaUtils.formatDistance(3));
        assertEquals("850 m", EtaUtils.formatDistance(847));
        assertTrue(EtaUtils.formatDistance(1240).matches("1[.,]2 km"));
    }

    @Test
    public void arrivingThresholdIsThreeHundredMeters() {
        assertTrue(EtaUtils.isArriving(0));
        assertTrue(EtaUtils.isArriving(300));
        assertFalse(EtaUtils.isArriving(301));
        assertFalse(EtaUtils.isArriving(-1));
    }

    @Test
    public void etaTextIsShortAndReadable() {
        assertEquals("< 1 min", EtaUtils.formatEta(0));
        assertEquals("≈ 4 min", EtaUtils.formatEta(4));
    }
}
