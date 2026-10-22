package com.example.school_bus.utils;

import java.util.Locale;

/**
 * Cálculos de distancia y estimación de llegada del autobús.
 *
 * Son funciones puras (sin Android ni red) para poder probarlas con JUnit y
 * reutilizarlas desde cualquier pantalla.
 */
public final class EtaUtils {

    /** Velocidad media urbana asumida para la estimación: 25 km/h. */
    public static final double URBAN_METERS_PER_MINUTE = 416.7;

    /** Distancia a la que avisamos de que el autobús está llegando. */
    public static final double ARRIVING_METERS = 300;

    private static final double EARTH_RADIUS_METERS = 6371000;

    private EtaUtils() {
    }

    /** Distancia en metros entre dos coordenadas (fórmula de Haversine). */
    public static double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    /** Minutos estimados hasta la parada, redondeando hacia arriba. */
    public static int estimateMinutes(double meters) {
        if (meters <= 0) return 0;
        return (int) Math.ceil(meters / URBAN_METERS_PER_MINUTE);
    }

    /** Texto de distancia: «850 m» o «1,2 km». */
    public static String formatDistance(double meters) {
        if (meters < 0) meters = 0;
        if (meters < 1000) {
            long rounded = Math.round(meters / 10.0) * 10;
            return Math.max(10, rounded) + " m";
        }
        return String.format(Locale.getDefault(), "%.1f km", meters / 1000.0);
    }

    /** True si el autobús está dentro del umbral de aviso. */
    public static boolean isArriving(double meters) {
        return meters >= 0 && meters <= ARRIVING_METERS;
    }

    /** Texto corto de tiempo estimado. */
    public static String formatEta(int minutes) {
        return minutes <= 0 ? "< 1 min" : "≈ " + minutes + " min";
    }
}
