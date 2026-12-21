package com.example.school_bus.utils;

import android.content.Context;

import com.example.school_bus.activities.MapaConductorActivity;
import com.example.school_bus.activities.MapaEstudianteActivity;
import com.example.school_bus.session.SessionManager;

/**
 * Utilidades de rol. Un conductor comparte su ubicación; padres y estudiantes la consultan.
 */
public final class RoleUtils {

    public static final String ROLE_DRIVER = "driver";
    public static final String ROLE_PARENT = "parent";
    public static final String ROLE_STUDENT = "student";

    private RoleUtils() {
    }

    public static boolean isDriver(Context context) {
        return ROLE_DRIVER.equalsIgnoreCase(SessionManager.getRole(context));
    }

    public static boolean isDriver(String role) {
        return ROLE_DRIVER.equalsIgnoreCase(role);
    }

    /** Pantalla de mapa que corresponde al rol del usuario. */
    public static Class<?> mapActivity(Context context) {
        return isDriver(context) ? MapaConductorActivity.class : MapaEstudianteActivity.class;
    }

    /** Texto legible del rol para mostrar en la interfaz. */
    public static String displayName(String role) {
        if (role == null) return "";
        switch (role.toLowerCase(java.util.Locale.ROOT)) {
            case ROLE_DRIVER:
                return "Conductor";
            case ROLE_PARENT:
                return "Padre / Tutor";
            case ROLE_STUDENT:
                return "Estudiante";
            default:
                return role;
        }
    }
}
