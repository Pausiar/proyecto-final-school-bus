package com.example.school_bus.activities;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.school_bus.R;
import com.example.school_bus.firebase.BusRepository;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.DateUtils;
import com.example.school_bus.utils.RoleUtils;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.firestore.ListenerRegistration;

import org.maplibre.android.MapLibre;
import org.maplibre.android.annotations.Marker;
import org.maplibre.android.annotations.MarkerOptions;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;

public class MapaEstudianteActivity extends AppCompatActivity {

    /** Estilo vectorial servido por OpenFreeMap: gratuito, sin clave y con uso en apps permitido. */
    private static final String MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty";
    private static final String COPYRIGHT_URL = "https://www.openstreetmap.org/copyright";

    private MapView mapView;
    private MapLibreMap map;
    private Marker busMarker;
    private TextView tvServiceStatus;
    private TextView tvRouteInfo;
    private TextView tvLastUpdate;
    private ListenerRegistration busListener;
    private String linkedDriverUid;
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
        setTitle(RoleUtils.isDriver(this)
                ? R.string.driver_map_title
                : R.string.family_map_title);

        tvServiceStatus = findViewById(R.id.tvServiceStatus);
        tvRouteInfo = findViewById(R.id.tvRouteInfo);
        tvLastUpdate = findViewById(R.id.tvLastUpdate);
        FloatingActionButton fabLocation = findViewById(R.id.fabLocation);
        FloatingActionButton fabStartRoute = findViewById(R.id.fabStartRoute);

        mapView = findViewById(R.id.map);
        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(this::onMapReady);

        TextView attribution = findViewById(R.id.mapAttribution);
        attribution.setText(R.string.map_attribution);
        attribution.setOnClickListener(v -> openCopyright());

        fabStartRoute.setVisibility(android.view.View.GONE);
        fabLocation.setOnClickListener(v -> centerOnBus());

        linkedDriverUid = SessionManager.getLinkedDriverUid(this);
        if (linkedDriverUid == null || linkedDriverUid.trim().isEmpty()) {
            showNotLinkedState();
        } else {
            busListener = BusRepository.observe(linkedDriverUid, this::onBusState);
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

    private void showNotLinkedState() {
        tvServiceStatus.setText(R.string.bus_tracking_title);
        tvServiceStatus.setTextColor(getColor(R.color.brand_grey));
        tvRouteInfo.setText(R.string.bus_link_required);
        tvRouteInfo.setOnClickListener(v ->
                startActivity(new Intent(this, UsarCodigoActivity.class)));
        tvLastUpdate.setText(R.string.bus_link_hint);
    }

    private void onBusState(BusRepository.BusState state) {
        tvRouteInfo.setOnClickListener(null);

        if (!state.exists || !state.hasLocation) {
            tvServiceStatus.setText(R.string.bus_service_inactive);
            tvServiceStatus.setTextColor(getColor(R.color.brand_grey));
            tvRouteInfo.setText(R.string.bus_waiting_location);
            tvLastUpdate.setText(R.string.bus_waiting_driver);
            return;
        }

        updateMapMarker(state.latitude, state.longitude);

        if (state.isLive()) {
            tvServiceStatus.setText(R.string.bus_service_active);
            tvServiceStatus.setTextColor(getColor(R.color.brand_green));
        } else if (state.active && !state.isFresh()) {
            tvServiceStatus.setText(R.string.bus_signal_lost);
            tvServiceStatus.setTextColor(getColor(R.color.brand_amber));
        } else {
            tvServiceStatus.setText(R.string.bus_service_inactive);
            tvServiceStatus.setTextColor(getColor(R.color.brand_grey));
        }

        String routeName = state.routeName == null ? "" : state.routeName.trim();
        if (!routeName.isEmpty()) {
            tvRouteInfo.setText(getString(R.string.bus_route_label, routeName));
        } else if (state.driverName != null && !state.driverName.trim().isEmpty()) {
            tvRouteInfo.setText(getString(R.string.bus_driver_label, state.driverName.trim()));
        } else {
            tvRouteInfo.setText(R.string.bus_route_tracking);
        }

        tvLastUpdate.setText(getString(R.string.bus_last_update,
                DateUtils.formatRelativeTime(state.ageMillis())));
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

        // Permite volver de "vincular código" y empezar a seguir sin reiniciar la pantalla.
        String current = SessionManager.getLinkedDriverUid(this);
        if ((linkedDriverUid == null || linkedDriverUid.isEmpty())
                && current != null && !current.isEmpty() && busListener == null) {
            linkedDriverUid = current;
            busListener = BusRepository.observe(linkedDriverUid, this::onBusState);
        }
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
