package com.example.school_bus.activities;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.school_bus.R;
import com.example.school_bus.firebase.BusRepository;
import com.example.school_bus.models.Route;
import com.example.school_bus.services.UbicacionService;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.DateUtils;
import com.example.school_bus.utils.PermisosUtils;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import org.maplibre.android.MapLibre;
import org.maplibre.android.annotations.Marker;
import org.maplibre.android.annotations.MarkerOptions;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;

import java.util.ArrayList;
import java.util.List;

public class MapaConductorActivity extends AppCompatActivity {

    /** Estilo vectorial servido por OpenFreeMap: gratuito, sin clave y con uso en apps permitido. */
    private static final String MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty";
    private static final String COPYRIGHT_URL = "https://www.openstreetmap.org/copyright";

    private static final int PERMISSION_REQUEST_CODE = 100;
    private static final String PREFS_ROUTE = "route";
    private static final String KEY_ROUTE_ACTIVE = "active";
    private static final String KEY_ROUTE_ID = "route_id";
    private static final String KEY_ROUTE_NAME = "route_name";
    private static final String PREFS_LEGAL = "legal";
    private static final String KEY_TRACKING_CONSENT = "tracking_consent";

    private MapView mapView;
    private MapLibreMap map;
    private Marker busMarker;
    private TextView tvServiceStatus;
    private TextView tvRouteInfo;
    private TextView tvLastUpdate;
    private FloatingActionButton fabStartRoute;
    private ListenerRegistration busListener;
    private String driverUid;
    private boolean routeActive;
    private boolean startRoutePending;
    private boolean firstFixCentered;
    private boolean styleReady;
    private Double pendingLatitude;
    private Double pendingLongitude;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Debe ejecutarse antes de inflar el MapView.
        MapLibre.getInstance(getApplicationContext());
        setContentView(R.layout.activity_bus_map);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        setTitle(R.string.driver_map_title);

        driverUid = resolveDriverUid();

        tvServiceStatus = findViewById(R.id.tvServiceStatus);
        tvRouteInfo = findViewById(R.id.tvRouteInfo);
        tvLastUpdate = findViewById(R.id.tvLastUpdate);
        fabStartRoute = findViewById(R.id.fabStartRoute);
        FloatingActionButton fabLocation = findViewById(R.id.fabLocation);

        mapView = findViewById(R.id.map);
        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(this::onMapReady);

        TextView attribution = findViewById(R.id.mapAttribution);
        attribution.setText(R.string.map_attribution);
        attribution.setOnClickListener(v -> openCopyright());

        routeActive = getSharedPreferences(PREFS_ROUTE, MODE_PRIVATE).getBoolean(KEY_ROUTE_ACTIVE, false);

        fabStartRoute.setOnClickListener(v -> toggleRoute());
        fabLocation.setOnClickListener(v -> centerOnBus());
        tvRouteInfo.setOnClickListener(v -> selectRoute());
        updateRouteUi();

        if (driverUid != null) {
            busListener = BusRepository.observe(driverUid, this::onBusState);
        }

        // Si el servicio estaba activo, aseguramos que sigue publicando.
        if (routeActive && PermisosUtils.tienePermisosUbicacion(this)) {
            startLocationService();
        }
    }

    private void onMapReady(MapLibreMap readyMap) {
        map = readyMap;
        map.getUiSettings().setLogoEnabled(false);
        // La atribución se muestra con el TextView del layout, que enlaza a la licencia.
        map.getUiSettings().setAttributionEnabled(false);
        map.getUiSettings().setCompassEnabled(false);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(41.3851, 2.1734), 14));
        map.setStyle(new Style.Builder().fromUri(MAP_STYLE_URL), style -> {
            styleReady = true;
            if (pendingLatitude != null && pendingLongitude != null) {
                updateMapMarker(pendingLatitude, pendingLongitude);
            }
        });
    }

    private void openCopyright() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(COPYRIGHT_URL)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_browser, Toast.LENGTH_SHORT).show();
        }
    }

    private String resolveDriverUid() {
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            return FirebaseAuth.getInstance().getCurrentUser().getUid();
        }
        return emptyToNull(SessionManager.getUid(this));
    }

    private String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value;
    }

    private void toggleRoute() {
        if (routeActive) {
            stopTracking();
            return;
        }

        if (!hasTrackingConsent()) {
            showTrackingConsentDialog();
            return;
        }

        if (!PermisosUtils.tienePermisosUbicacion(this)) {
            startRoutePending = true;
            PermisosUtils.solicitarPermisosUbicacion(this, PERMISSION_REQUEST_CODE);
            return;
        }

        startTracking();
    }

    private boolean hasTrackingConsent() {
        return getSharedPreferences(PREFS_LEGAL, MODE_PRIVATE)
                .getBoolean(KEY_TRACKING_CONSENT, false);
    }

    private void showTrackingConsentDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.tracking_consent_title)
                .setMessage(R.string.tracking_consent_message)
                .setPositiveButton(R.string.tracking_consent_accept, (dialog, which) -> {
                    getSharedPreferences(PREFS_LEGAL, MODE_PRIVATE)
                            .edit()
                            .putBoolean(KEY_TRACKING_CONSENT, true)
                            .apply();
                    toggleRoute();
                })
                .setNeutralButton(R.string.legal_privacy, (dialog, which) ->
                        startActivity(new Intent(this, LegalActivity.class)
                                .putExtra(LegalActivity.EXTRA_DOCUMENT, LegalActivity.DOC_PRIVACY)))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void startTracking() {
        if (driverUid == null) {
            Toast.makeText(this, R.string.session_expired, Toast.LENGTH_SHORT).show();
            return;
        }
        startLocationService();
        setRouteActive(true);
        Toast.makeText(this, R.string.tracking_started, Toast.LENGTH_SHORT).show();
    }

    private void stopTracking() {
        stopService(new Intent(this, UbicacionService.class));
        setRouteActive(false);
        if (driverUid != null) {
            BusRepository.stopPublishing(driverUid);
        }
        Toast.makeText(this, R.string.tracking_stopped, Toast.LENGTH_SHORT).show();
    }

    private void startLocationService() {
        Intent intent = new Intent(this, UbicacionService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
    }

    private void setRouteActive(boolean active) {
        routeActive = active;
        getSharedPreferences(PREFS_ROUTE, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ROUTE_ACTIVE, active)
                .apply();
        updateRouteUi();
    }

    private void updateRouteUi() {
        tvServiceStatus.setText(routeActive ? R.string.bus_service_active : R.string.bus_service_inactive);
        tvServiceStatus.setTextColor(getColor(routeActive ? R.color.brand_green : R.color.brand_grey));
        fabStartRoute.setImageResource(routeActive
                ? android.R.drawable.ic_media_pause
                : android.R.drawable.ic_media_play);
        fabStartRoute.setContentDescription(getString(
                routeActive ? R.string.action_stop_route : R.string.action_start_route));

        String routeName = getSharedPreferences(PREFS_ROUTE, MODE_PRIVATE).getString(KEY_ROUTE_NAME, "");
        if (routeName == null || routeName.trim().isEmpty()) {
            tvRouteInfo.setText(R.string.bus_no_route_tap);
        } else {
            tvRouteInfo.setText(routeName);
        }

        if (!routeActive) {
            tvLastUpdate.setText(R.string.bus_not_sharing);
        }
    }

    private void onBusState(BusRepository.BusState state) {
        if (state.hasLocation) {
            updateMapMarker(state.latitude, state.longitude);

            if (state.updatedAt > 0) {
                tvLastUpdate.setText(getString(R.string.bus_last_update,
                        DateUtils.formatRelativeTime(state.ageMillis())));
            }
        } else if (routeActive) {
            tvLastUpdate.setText(R.string.bus_waiting_location);
        }
    }

    private void selectRoute() {
        if (driverUid == null) return;

        FirebaseFirestore.getInstance().collection("routes")
                .whereEqualTo("ownerUid", driverUid)
                .get()
                .addOnSuccessListener(query -> {
                    final List<Route> routes = new ArrayList<>();
                    for (com.google.firebase.firestore.QueryDocumentSnapshot doc : query) {
                        Route route = new Route();
                        route.setId(doc.getId());
                        route.setName(doc.getString("name"));
                        routes.add(route);
                    }

                    if (routes.isEmpty()) {
                        new AlertDialog.Builder(this)
                                .setTitle(R.string.bus_no_routes_title)
                                .setMessage(R.string.bus_no_routes_message)
                                .setPositiveButton(R.string.bus_create_route, (d, w) ->
                                        startActivity(new Intent(this, GestionRutasActivity.class)))
                                .setNegativeButton(R.string.cancel, null)
                                .show();
                        return;
                    }

                    String[] labels = new String[routes.size() + 1];
                    labels[0] = getString(R.string.bus_no_route);
                    for (int i = 0; i < routes.size(); i++) {
                        labels[i + 1] = routes.get(i).getName();
                    }

                    new AlertDialog.Builder(this)
                            .setTitle(R.string.bus_choose_route)
                            .setItems(labels, (dialog, which) -> {
                                if (which == 0) {
                                    saveRoute(null);
                                } else {
                                    saveRoute(routes.get(which - 1));
                                }
                                updateRouteUi();
                            })
                            .show();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, R.string.routes_load_error, Toast.LENGTH_SHORT).show());
    }

    private void saveRoute(Route route) {
        getSharedPreferences(PREFS_ROUTE, MODE_PRIVATE)
                .edit()
                .putString(KEY_ROUTE_ID, route == null ? "" : route.getId())
                .putString(KEY_ROUTE_NAME, route == null ? "" : route.getName())
                .apply();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != PERMISSION_REQUEST_CODE) return;

        if (PermisosUtils.tienePermisosUbicacion(this)) {
            if (startRoutePending) {
                startTracking();
            }
        } else {
            showLocationDeniedDialog();
        }
        startRoutePending = false;
    }

    private void showLocationDeniedDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.location_denied_title)
                .setMessage(R.string.location_denied_message)
                .setPositiveButton(R.string.open_settings, (dialog, which) -> {
                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", getPackageName(), null));
                    startActivity(intent);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void updateMapMarker(double lat, double lng) {
        pendingLatitude = lat;
        pendingLongitude = lng;

        if (map == null || !styleReady) {
            return;
        }

        LatLng point = new LatLng(lat, lng);
        if (busMarker == null) {
            busMarker = map.addMarker(new MarkerOptions()
                    .position(point)
                    .title(getString(R.string.bus_marker_title)));
        } else {
            busMarker.setPosition(point);
        }

        if (!firstFixCentered) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, 16));
            firstFixCentered = true;
        }
    }

    private void centerOnBus() {
        if (busMarker == null || map == null) {
            Toast.makeText(this, R.string.bus_location_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }
        map.animateCamera(CameraUpdateFactory.newLatLng(busMarker.getPosition()));
    }

    @Override
    protected void onStart() {
        super.onStart();
        mapView.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapView.onResume();
        updateRouteUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mapView.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        mapView.onStop();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (busListener != null) {
            busListener.remove();
        }
        mapView.onDestroy();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        mapView.onLowMemory();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        mapView.onSaveInstanceState(outState);
    }
}
