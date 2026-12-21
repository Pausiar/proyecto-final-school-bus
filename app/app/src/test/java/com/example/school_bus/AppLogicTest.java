package com.example.school_bus;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.school_bus.models.Stop;
import com.example.school_bus.utils.DateUtils;
import com.example.school_bus.utils.RoleUtils;
import com.example.school_bus.utils.SettingsPrefs;
import com.example.school_bus.utils.ValidationUtils;

/**
 * Pruebas de la lógica de negocio sin dependencias de Android.
 */
public class AppLogicTest {

    // --- Validación de rutas -------------------------------------------------

    @Test
    public void rutaValidaNoDevuelveError() {
        assertNull(ValidationUtils.validateRoute("Línea Norte", "Ruta de mañana", "07:30", "08:45"));
    }

    @Test
    public void rutaSinNombreFalla() {
        assertEquals("el nombre de la ruta es obligatorio",
                ValidationUtils.validateRoute(" ", "desc", "07:30", "08:45"));
    }

    @Test
    public void rutaConHoraInvalidaFalla() {
        assertEquals("la hora de inicio no es válida",
                ValidationUtils.validateRoute("Línea", "desc", "25:00", "08:45"));
        assertEquals("la hora de fin no es válida",
                ValidationUtils.validateRoute("Línea", "desc", "07:30", "8h45"));
    }

    @Test
    public void rutaConHorasInvertidasFalla() {
        assertEquals("la hora de inicio debe ser anterior a la hora de fin",
                ValidationUtils.validateRoute("Línea", "desc", "09:00", "08:00"));
    }

    // --- Tiempo relativo -----------------------------------------------------

    @Test
    public void tiempoRelativoDescribeSegundosMinutosYHoras() {
        assertEquals("ahora mismo", DateUtils.formatRelativeTime(3_000));
        assertEquals("hace 42 s", DateUtils.formatRelativeTime(42_000));
        assertEquals("hace 5 min", DateUtils.formatRelativeTime(5 * 60_000));
        assertEquals("hace 3 h", DateUtils.formatRelativeTime(3 * 3_600_000L));
        assertEquals("hace 2 días", DateUtils.formatRelativeTime(2 * 86_400_000L));
    }

    @Test
    public void tiempoRelativoSinDatos() {
        assertEquals("sin datos", DateUtils.formatRelativeTime(0));
        assertEquals("sin datos", DateUtils.formatRelativeTime(Long.MAX_VALUE));
    }

    // --- Distancias ----------------------------------------------------------

    @Test
    public void distanciaEntreParadasEsCoherente() {
        // Puerta del Sol (Madrid) y Plaza Cataluña (Barcelona): ~505 km
        Stop madrid = new Stop("r1", "Madrid", "", 40.4168, -3.7038, 1);
        double km = madrid.getDistanceTo(41.3874, 2.1686) / 1000.0;
        assertTrue("Distancia inesperada: " + km, km > 490 && km < 520);
    }

    @Test
    public void radioDeParadaFunciona() {
        Stop stop = new Stop("r1", "Parada", "", 40.4168, -3.7038, 1);
        stop.setRadius(100);
        assertTrue(stop.isWithinRadius(40.4169, -3.7038));
        assertFalse(stop.isWithinRadius(40.4268, -3.7038));
    }

    // --- Accesibilidad / ajustes --------------------------------------------

    @Test
    public void intervaloDeUbicacionSeAcotaAlRangoSeguro() {
        assertEquals(SettingsPrefs.INTERVAL_MIN_SECONDS, SettingsPrefs.clampInterval(0));
        assertEquals(SettingsPrefs.INTERVAL_MAX_SECONDS, SettingsPrefs.clampInterval(9999));
        assertEquals(30, SettingsPrefs.clampInterval(30));
    }

    @Test
    public void nombresDeRolLegibles() {
        assertEquals("Conductor", RoleUtils.displayName("driver"));
        assertEquals("Padre / Tutor", RoleUtils.displayName("parent"));
        assertEquals("Estudiante", RoleUtils.displayName("student"));
        assertTrue(RoleUtils.isDriver("DRIVER"));
        assertFalse(RoleUtils.isDriver("parent"));
    }
}
