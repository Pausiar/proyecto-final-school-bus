package com.example.school_bus.firebase;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

/**
 * Fuente única de la ubicación del autobús.
 *
 * Cada conductor publica su posición en {@code buses/{driverUid}}. Las familias leen ese
 * mismo documento a través del UID del conductor vinculado, de modo que la app del
 * conductor y la del padre/estudiante comparten colección y estructura.
 */
public final class BusRepository {

    public static final String COL_BUSES = "buses";

    /** Marca de tiempo (ms) a partir de la cual consideramos la posición "antigua". */
    public static final long STALE_AFTER_MS = 2 * 60 * 1000L;

    private BusRepository() {
    }

    public interface Listener {
        void onBusUpdate(@NonNull BusState state);
    }

    /** Estado del autobús publicado por el conductor. */
    public static class BusState {
        public final boolean exists;
        public final boolean active;
        public final boolean hasLocation;
        public final double latitude;
        public final double longitude;
        public final long updatedAt;
        public final String driverName;
        public final String routeId;
        public final String routeName;
        /** True si el dato viene de la caché local de Firestore (sin conexión). */
        public final boolean fromCache;

        BusState(boolean exists, boolean active, boolean hasLocation, double latitude, double longitude,
                 long updatedAt, String driverName, String routeId, String routeName,
                 boolean fromCache) {
            this.exists = exists;
            this.active = active;
            this.hasLocation = hasLocation;
            this.latitude = latitude;
            this.longitude = longitude;
            this.updatedAt = updatedAt;
            this.driverName = driverName;
            this.routeId = routeId;
            this.routeName = routeName;
            this.fromCache = fromCache;
        }

        static BusState empty() {
            return new BusState(false, false, false, 0d, 0d, 0L, null, null, null, false);
        }

        /** True si hay una posición reciente y el servicio está en marcha. */
        public boolean isLive() {
            return active && hasLocation && isFresh();
        }

        public boolean isFresh() {
            return updatedAt > 0 && System.currentTimeMillis() - updatedAt <= STALE_AFTER_MS;
        }

        public long ageMillis() {
            return updatedAt <= 0 ? Long.MAX_VALUE : Math.max(0, System.currentTimeMillis() - updatedAt);
        }
    }

    private static FirebaseFirestore db() {
        return FirebaseFirestore.getInstance();
    }

    /** Publica la posición actual del conductor. */
    public static void publishLocation(@NonNull String driverUid, @Nullable String driverName,
                                       @Nullable String routeId, @Nullable String routeName,
                                       double latitude, double longitude) {
        Map<String, Object> data = new HashMap<>();
        data.put("lat", latitude);
        data.put("lng", longitude);
        data.put("actualizado", System.currentTimeMillis());
        data.put("activo", true);
        if (driverName != null && !driverName.trim().isEmpty()) {
            data.put("conductor", driverName.trim());
        }
        data.put("rutaId", routeId == null ? "" : routeId);
        data.put("rutaNombre", routeName == null ? "" : routeName);

        db().collection(COL_BUSES).document(driverUid)
                .set(data, SetOptions.merge())
                .addOnFailureListener(e ->
                        android.util.Log.w("BusRepository", "No se pudo publicar la ubicación", e));
    }

    /** El conductor ha detenido el servicio: se conserva la última posición pero se marca inactivo. */
    public static void stopPublishing(@NonNull String driverUid) {
        Map<String, Object> data = new HashMap<>();
        data.put("activo", false);
        data.put("actualizado", System.currentTimeMillis());

        db().collection(COL_BUSES).document(driverUid)
                .set(data, SetOptions.merge())
                .addOnFailureListener(e ->
                        android.util.Log.w("BusRepository", "No se pudo detener el servicio", e));
    }

    /** Escucha en tiempo real la posición del conductor indicado. */
    public static ListenerRegistration observe(@Nullable String driverUid, @NonNull Listener listener) {
        if (driverUid == null || driverUid.trim().isEmpty()) {
            listener.onBusUpdate(BusState.empty());
            return null;
        }

        return db().collection(COL_BUSES).document(driverUid)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        android.util.Log.w("BusRepository", "Error escuchando el autobús", error);
                        return;
                    }
                    listener.onBusUpdate(toState(snapshot));
                });
    }

    static BusState toState(@Nullable DocumentSnapshot snapshot) {
        if (snapshot == null || !snapshot.exists()) {
            return BusState.empty();
        }

        Double lat = snapshot.getDouble("lat");
        Double lng = snapshot.getDouble("lng");
        Long updated = snapshot.getLong("actualizado");
        Boolean active = snapshot.getBoolean("activo");

        return new BusState(
                true,
                Boolean.TRUE.equals(active),
                lat != null && lng != null,
                lat == null ? 0d : lat,
                lng == null ? 0d : lng,
                updated == null ? 0L : updated,
                snapshot.getString("conductor"),
                snapshot.getString("rutaId"),
                snapshot.getString("rutaNombre"),
                snapshot.getMetadata().isFromCache()
        );
    }
}
