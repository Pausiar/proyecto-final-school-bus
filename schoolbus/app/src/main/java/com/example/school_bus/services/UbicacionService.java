package com.example.school_bus.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.location.Location;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.example.school_bus.R;
import com.example.school_bus.activities.MapaConductorActivity;
import com.example.school_bus.firebase.BusRepository;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.SettingsPrefs;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.firebase.auth.FirebaseAuth;

/**
 * Servicio en primer plano que comparte la posición del autobús mientras el conductor
 * tiene la ruta activa. La frecuencia se configura en «Configuración» (por defecto 15 s).
 */
public class UbicacionService extends Service {

    private static final String CHANNEL_ID = "ubicacion_service_channel";
    private static final int NOTIFICATION_ID = 1001;
    private static final String PREFS_ROUTE = "route";

    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                for (Location location : locationResult.getLocations()) {
                    publicarUbicacion(location);
                }
            }
        };
    }

    private void publicarUbicacion(Location location) {
        if (location == null) return;

        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            // Sesión cerrada: no se comparte nada más.
            BusRepository.stopPublishing(SessionManager.getUid(this));
            stopSelf();
            return;
        }

        String uid = FirebaseAuth.getInstance().getCurrentUser().getUid();
        String routeId = getSharedPreferences(PREFS_ROUTE, MODE_PRIVATE).getString("route_id", "");
        String routeName = getSharedPreferences(PREFS_ROUTE, MODE_PRIVATE).getString("route_name", "");

        BusRepository.publishLocation(
                uid,
                SessionManager.getDisplayName(this),
                routeId,
                routeName,
                location.getLatitude(),
                location.getLongitude()
        );
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        if (tienePermisosUbicacion()) {
            iniciarActualizacionesUbicacion();
        } else {
            android.util.Log.w("UbicacionService", "Permisos de ubicación no concedidos");
            stopSelf();
        }

        // No se reinicia solo: compartir ubicación requiere acción expresa del conductor.
        return START_NOT_STICKY;
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MapaConductorActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(
                this, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        int interval = SettingsPrefs.locationIntervalSeconds(this);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.bus_service_active))
                .setContentText(getString(R.string.bus_tracking_notification, interval))
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentIntent(pending)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .build();
    }

    private boolean tienePermisosUbicacion() {
        return android.content.pm.PackageManager.PERMISSION_GRANTED ==
                androidx.core.content.ContextCompat.checkSelfPermission(
                        this, android.Manifest.permission.ACCESS_FINE_LOCATION);
    }

    private void iniciarActualizacionesUbicacion() {
        long intervalMillis = SettingsPrefs.locationIntervalSeconds(this) * 1000L;

        LocationRequest locationRequest = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, intervalMillis)
                .setMinUpdateIntervalMillis(intervalMillis)
                .setMaxUpdateDelayMillis(intervalMillis * 2)
                .build();

        try {
            fusedLocationClient.requestLocationUpdates(
                    locationRequest,
                    locationCallback,
                    Looper.getMainLooper()
            );
        } catch (SecurityException e) {
            android.util.Log.w("UbicacionService", "SecurityException al solicitar actualizaciones", e);
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        if (fusedLocationClient != null && locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.location_service_channel_name),
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(getString(R.string.location_service_channel_desc));
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }
}
