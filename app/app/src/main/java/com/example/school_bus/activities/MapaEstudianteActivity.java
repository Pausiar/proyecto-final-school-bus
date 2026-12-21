package com.example.school_bus.activities;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.school_bus.R;
import com.example.school_bus.firebase.BusRepository;
import com.example.school_bus.models.Stop;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.DateUtils;
import com.example.school_bus.utils.EtaUtils;
import com.example.school_bus.utils.RoleUtils;
import com.example.school_bus.utils.SettingsPrefs;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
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

public class MapaEstudianteActivity extends AppCompatActivity {

    /** Estilo vectorial servido por OpenFreeMap: gratuito, sin clave y con uso en apps permitido. */
    private static final String MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty";
    private static final String COPYRIGHT_URL = "https://www.openstreetmap.org/copyright";

    private static final String COLLECTION_STOPS = "stops";
    private static final String PREFS_MAP = "map";
    private static final String PROXIMITY_CHANNEL_ID = "schoolbus_proximity_channel";
    private static final int PROXIMITY_NOTIFICATION_ID = 2002;
    private static final double PROXIMITY_RESET_METERS = 600;

    private MapView mapView;
    private MapLibreMap map;
    private Marker busMarker;
    private TextView tvServiceStatus;
    private TextView tvRouteInfo;
    private TextView tvLastUpdate;
    private TextView tvStopInfo;
    private TextView btnDirections;
    private ListenerRegistration busListener;
    private ListenerRegistration stopsListener;
    private String linkedDriverUid;

    private final List<Stop> stops = new ArrayList<>();
    private final List<Marker> stopMarkers = new ArrayList<>();
    private String currentRouteId = "";
    private BusRepository.BusState lastState;
    private boolean firstFixCentered;
    private boolean styleReady;
    private Double pendingLatitude;
    private Double pendingLongitude;
    private boolean arrivalNotified;

    // Parada elegida por la familia (se guarda por conductor).
    private String myStopId;
    private String myStopName;
    private double myStopLatitude;
    private double myStopLongitude;
    private double myStopRadius = 50;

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
        tvStopInfo = findViewById(R.id.tvStopInfo);
        btnDirections = findViewById(R.id.btnDirections);
        FloatingActionButton fabLocation = findViewById(R.id.fabLocation);
        FloatingActionButton fabStartRoute = findViewById(R.id.fabStartRoute);

        mapView = findViewById(R.id.map);
        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(this::onMapReady);

        TextView attribution = findViewById(R.id.mapAttribution);
        attribution.setText(R.string.map_attribution);
        attribution.setOnClickListener(v -> openCopyright());

        btnDirections.setOnClickListener(v -> openDirections());
        btnDirections.setVisibility(android.view.View.GONE);

        fabStartRoute.setVisibility(android.view.View.GONE);
        fabLocation.setOnClickListener(v -> centerOnBus());

        linkedDriverUid = SessionManager.getLinkedDriverUid(this);
        loadMyStop();
        if (linkedDriverUid == null || linkedDriverUid.trim().isEmpty()) {
            showNotLinkedState();
        } else {
            loadStops();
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
        map.setOnMarkerClickListener(marker -> {
            String snippet = marker.getSnippet();
            if (snippet != null && snippet.startsWith("stop:")) {
                Stop stop = findStop(snippet.substring("stop:".length()));
                if (stop != null) {
                    showStopDialog(stop);
                    return true;
                }
            }
            return false;
        });
        map.setStyle(new Style.Builder().fromUri(MAP_STYLE_URL), style -> {
            styleReady = true;
            if (pendingLatitude != null && pendingLongitude != null) {
                updateMapMarker(pendingLatitude, pendingLongitude);
            }
            renderStopMarkers();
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
        tvStopInfo.setText(R.string.stop_info_none);
    }

    private void onBusState(BusRepository.BusState state) {
        lastState = state;
        tvRouteInfo.setOnClickListener(null);

        if (!state.exists || !state.hasLocation) {
            tvServiceStatus.setText(R.string.bus_service_inactive);
            tvServiceStatus.setTextColor(getColor(R.color.brand_grey));
            tvRouteInfo.setText(R.string.bus_waiting_location);
            tvLastUpdate.setText(R.string.bus_waiting_driver);
            updateStopInfo();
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

        String age = DateUtils.formatRelativeTime(state.ageMillis());
        tvLastUpdate.setText(getString(state.fromCache
                ? R.string.bus_last_update_offline
                : R.string.bus_last_update, age));

        if (state.routeId != null && !state.routeId.equals(currentRouteId)) {
            currentRouteId = state.routeId;
            loadStops();
        }

        updateStopInfo();
        checkArrival(state);
    }

    private void loadStops() {
        final String driverUid = linkedDriverUid;
        if (driverUid == null || driverUid.trim().isEmpty()) return;

        if (stopsListener != null) {
            stopsListener.remove();
            stopsListener = null;
        }

        // Escucha en tiempo real: el conductor puede añadir paradas durante el servicio.
        stopsListener = FirebaseFirestore.getInstance().collection(COLLECTION_STOPS)
                .whereEqualTo("ownerUid", driverUid)
                .addSnapshotListener((query, error) -> {
                    if (error != null) {
                        android.util.Log.w("MapaEstudiante", "No se pudieron cargar las paradas", error);
                        return;
                    }
                    if (query == null) return;

                    stops.clear();
                    for (com.google.firebase.firestore.QueryDocumentSnapshot doc : query) {
                        String routeId = doc.getString("routeId");
                        if (currentRouteId != null && !currentRouteId.isEmpty()
                                && routeId != null && !currentRouteId.equals(routeId)) {
                            continue;
                        }
                        Double lat = doc.getDouble("latitude");
                        Double lng = doc.getDouble("longitude");
                        if (lat == null || lng == null) continue;

                        Stop stop = new Stop();
                        stop.setId(doc.getId());
                        stop.setStopName(doc.getString("name"));
                        stop.setLatitude(lat);
                        stop.setLongitude(lng);
                        Double radius = doc.getDouble("radius");
                        stop.setRadius(radius == null ? 50 : radius);
                        stops.add(stop);
                    }
                    renderStopMarkers();
                    updateStopInfo();
                });
    }

    private void renderStopMarkers() {
        if (map == null || !styleReady) return;

        for (Marker marker : stopMarkers) {
            map.removeMarker(marker);
        }
        stopMarkers.clear();

        for (Stop stop : stops) {
            boolean mine = stop.getId() != null && stop.getId().equals(myStopId);
            String title = (mine ? "★ " : "") + (stop.getStopName() == null ? "" : stop.getStopName());
            Marker marker = map.addMarker(new MarkerOptions()
                    .position(new LatLng(stop.getLatitude(), stop.getLongitude()))
                    .title(title.isEmpty() ? getString(R.string.stops_title) : title)
                    .snippet("stop:" + stop.getId()));
            stopMarkers.add(marker);
        }
    }

    private void showStopDialog(Stop stop) {
        boolean mine = stop.getId() != null && stop.getId().equals(myStopId);
        String[] options = mine
                ? new String[]{getString(R.string.stop_unmark_mine), getString(R.string.stop_directions)}
                : new String[]{getString(R.string.stop_mark_mine), getString(R.string.stop_directions)};

        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.stop_dialog_title,
                        stop.getStopName() == null ? "" : stop.getStopName()))
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        if (mine) {
                            clearMyStop();
                        } else {
                            setMyStop(stop);
                        }
                    } else {
                        openDirections(stop.getLatitude(), stop.getLongitude(),
                                stop.getStopName() == null ? "" : stop.getStopName());
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void setMyStop(Stop stop) {
        myStopId = stop.getId();
        myStopName = stop.getStopName();
        myStopLatitude = stop.getLatitude();
        myStopLongitude = stop.getLongitude();
        myStopRadius = stop.getRadius();
        arrivalNotified = false;
        saveMyStop();

        renderStopMarkers();
        updateStopInfo();
        Toast.makeText(this, getString(R.string.stop_marked,
                stop.getStopName() == null ? "" : stop.getStopName()), Toast.LENGTH_SHORT).show();
    }

    private void clearMyStop() {
        myStopId = null;
        myStopName = null;
        myStopLatitude = 0;
        myStopLongitude = 0;
        myStopRadius = 50;
        arrivalNotified = false;
        saveMyStop();

        renderStopMarkers();
        updateStopInfo();
        Toast.makeText(this, R.string.stop_unmarked, Toast.LENGTH_SHORT).show();
    }

    private Stop findStop(String id) {
        for (Stop stop : stops) {
            if (stop.getId() != null && stop.getId().equals(id)) return stop;
        }
        return null;
    }

    private Stop selectedStop() {
        if (myStopId == null) return null;
        for (Stop stop : stops) {
            if (myStopId.equals(stop.getId())) return stop;
        }
        Stop stop = new Stop();
        stop.setId(myStopId);
        stop.setStopName(myStopName);
        stop.setLatitude(myStopLatitude);
        stop.setLongitude(myStopLongitude);
        stop.setRadius(myStopRadius);
        return stop;
    }

    private Stop nearestStopFor(BusRepository.BusState state) {
        Stop nearest = null;
        double best = Double.MAX_VALUE;
        for (Stop stop : stops) {
            double distance = EtaUtils.distanceMeters(state.latitude, state.longitude,
                    stop.getLatitude(), stop.getLongitude());
            if (distance < best) {
                best = distance;
                nearest = stop;
            }
        }
        return nearest;
    }

    private void updateStopInfo() {
        if (stops.isEmpty() && myStopId == null) {
            tvStopInfo.setText(R.string.stop_info_none);
            btnDirections.setVisibility(android.view.View.GONE);
            return;
        }

        Stop target = selectedStop();
        boolean mine = target != null;
        if (target == null && lastState != null && lastState.hasLocation) {
            target = nearestStopFor(lastState);
        }

        if (target == null) {
            tvStopInfo.setText(stops.isEmpty() ? R.string.stop_info_unavailable : R.string.stop_info_none);
            btnDirections.setVisibility(android.view.View.GONE);
            return;
        }

        String name = target.getStopName() == null ? "" : target.getStopName();
        if (lastState != null && lastState.hasLocation) {
            double meters = EtaUtils.distanceMeters(lastState.latitude, lastState.longitude,
                    target.getLatitude(), target.getLongitude());
            String distance = EtaUtils.formatDistance(meters);
            String eta = EtaUtils.formatEta(EtaUtils.estimateMinutes(meters));

            if (EtaUtils.isArriving(meters)) {
                tvStopInfo.setText(getString(R.string.stop_info_arriving, name, distance));
            } else if (mine) {
                tvStopInfo.setText(getString(R.string.stop_info_my, name, distance, eta));
            } else {
                tvStopInfo.setText(getString(R.string.stop_info_nearest, name, distance, eta));
            }
        } else {
            tvStopInfo.setText(getString(mine ? R.string.stop_info_my : R.string.stop_info_nearest,
                    name, "—", "—"));
        }

        btnDirections.setVisibility(android.view.View.VISIBLE);
    }

    private void checkArrival(BusRepository.BusState state) {
        if (myStopId == null || !state.hasLocation || !state.active) {
            return;
        }

        double meters = EtaUtils.distanceMeters(state.latitude, state.longitude,
                myStopLatitude, myStopLongitude);

        if (meters > PROXIMITY_RESET_METERS) {
            arrivalNotified = false;
            return;
        }

        if (!EtaUtils.isArriving(meters) || arrivalNotified) {
            return;
        }

        arrivalNotified = true;
        notifyArrival(meters);
    }

    private void notifyArrival(double meters) {
        if (!SettingsPrefs.notificationsEnabled(this)) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        createProximityChannel();

        Intent intent = new Intent(this, MapaEstudianteActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String stopName = myStopName == null ? "" : myStopName;
        String text = getString(R.string.proximity_text,
                EtaUtils.formatDistance(meters),
                stopName,
                EtaUtils.formatEta(EtaUtils.estimateMinutes(meters)));

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, PROXIMITY_CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(getString(R.string.proximity_title))
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pending);

        NotificationManagerCompat.from(this).notify(PROXIMITY_NOTIFICATION_ID, builder.build());
    }

    private void createProximityChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null || manager.getNotificationChannel(PROXIMITY_CHANNEL_ID) != null) return;

        NotificationChannel channel = new NotificationChannel(
                PROXIMITY_CHANNEL_ID,
                getString(R.string.proximity_channel_name),
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription(getString(R.string.proximity_channel_desc));
        manager.createNotificationChannel(channel);
    }

    private void openDirections() {
        Stop target = selectedStop();
        if (target == null) return;
        openDirections(target.getLatitude(), target.getLongitude(),
                target.getStopName() == null ? "" : target.getStopName());
    }

    private void openDirections(double latitude, double longitude, String label) {
        String query = latitude + "," + longitude + "(" + Uri.encode(label) + ")";
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + latitude + "," + longitude + "?q=" + query));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.stop_directions_unavailable, Toast.LENGTH_SHORT).show();
        }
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
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, 15));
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

    // --- Parada elegida (persistida por conductor) ---

    private SharedPreferences mapPrefs() {
        return getSharedPreferences(PREFS_MAP, MODE_PRIVATE);
    }

    private String key(String suffix) {
        return "mystop_" + suffix + "_" + (linkedDriverUid == null ? "" : linkedDriverUid);
    }

    private void loadMyStop() {
        myStopId = mapPrefs().getString(key("id"), null);
        if (myStopId == null || myStopId.isEmpty()) {
            myStopId = null;
            return;
        }
        myStopName = mapPrefs().getString(key("name"), "");
        myStopLatitude = Double.longBitsToDouble(mapPrefs().getLong(key("lat"), 0));
        myStopLongitude = Double.longBitsToDouble(mapPrefs().getLong(key("lng"), 0));
        myStopRadius = Double.longBitsToDouble(mapPrefs().getLong(key("radius"), 0));
        if (myStopRadius <= 0) myStopRadius = 50;
    }

    private void saveMyStop() {
        SharedPreferences.Editor editor = mapPrefs().edit();
        if (myStopId == null) {
            editor.remove(key("id"))
                    .remove(key("name"))
                    .remove(key("lat"))
                    .remove(key("lng"))
                    .remove(key("radius"));
        } else {
            editor.putString(key("id"), myStopId)
                    .putString(key("name"), myStopName)
                    .putLong(key("lat"), Double.doubleToRawLongBits(myStopLatitude))
                    .putLong(key("lng"), Double.doubleToRawLongBits(myStopLongitude))
                    .putLong(key("radius"), Double.doubleToRawLongBits(myStopRadius));
        }
        editor.apply();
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
            loadMyStop();
            loadStops();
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
        if (stopsListener != null) {
            stopsListener.remove();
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
