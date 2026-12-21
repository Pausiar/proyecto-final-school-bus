package com.example.school_bus.activities;

import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.school_bus.R;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.PermisosUtils;
import com.example.school_bus.utils.RoleUtils;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Paradas del conductor. Cada parada pertenece a un conductor y, opcionalmente, a una ruta.
 */
public class GestionarParadasActivity extends AppCompatActivity {

    private FirebaseFirestore db;
    private EditText inputStopName;
    private Spinner spinnerRuta;
    private ProgressBar progressStops;
    private TextView tvEmptyStops;
    private ArrayAdapter<String> adapter;
    private ArrayAdapter<String> routeAdapter;

    private final List<String> stops = new ArrayList<>();
    private final List<String> stopIds = new ArrayList<>();
    private final List<String> stopRouteIds = new ArrayList<>();
    private final List<String> routeIds = new ArrayList<>();
    private final List<String> routeLabels = new ArrayList<>();

    private static final String COL_STOPS = "stops";
    private static final String COL_ROUTES = "routes";
    private static final String NO_ROUTE = "";
    private static final int REQUEST_LOCATION_FOR_STOP = 210;

    private CheckBox checkUbicacion;
    private boolean pendingStopWithLocation;
    private String driverUid;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gestionar_paradas);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        if (!RoleUtils.isDriver(this)) {
            Toast.makeText(this, R.string.only_driver_section, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        driverUid = SessionManager.getUid(this);
        db = FirebaseFirestore.getInstance();

        inputStopName = findViewById(R.id.inputNombreParada);
        spinnerRuta = findViewById(R.id.spinnerRuta);
        checkUbicacion = findViewById(R.id.checkUbicacionParada);
        progressStops = findViewById(R.id.progressStops);
        tvEmptyStops = findViewById(R.id.tvEmptyStops);
        Button btnAddStop = findViewById(R.id.btnAgregarParada);
        ListView listStops = findViewById(R.id.listParadas);

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, stops);
        listStops.setAdapter(adapter);
        listStops.setOnItemLongClickListener((parent, view, position, id) -> {
            confirmDeleteStop(position);
            return true;
        });

        routeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, routeLabels);
        routeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerRuta.setAdapter(routeAdapter);

        btnAddStop.setOnClickListener(v -> addStop());

        loadRoutes();
        loadStops();
    }

    private void loadRoutes() {
        routeIds.clear();
        routeLabels.clear();
        routeIds.add(NO_ROUTE);
        routeLabels.add(getString(R.string.stop_no_route));

        db.collection(COL_ROUTES)
                .whereEqualTo("ownerUid", driverUid)
                .get()
                .addOnSuccessListener(query -> {
                    for (QueryDocumentSnapshot doc : query) {
                        String name = doc.getString("name");
                        routeIds.add(doc.getId());
                        routeLabels.add(name == null ? doc.getId() : name);
                    }
                    routeAdapter.notifyDataSetChanged();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, R.string.routes_load_error, Toast.LENGTH_SHORT).show());
    }

    private void addStop() {
        String stopName = inputStopName.getText().toString().trim();
        if (TextUtils.isEmpty(stopName)) {
            inputStopName.setError(getString(R.string.stop_name_required));
            return;
        }

        if (!checkUbicacion.isChecked()) {
            saveStop(stopName, null, null);
            return;
        }

        if (!PermisosUtils.tienePermisosUbicacion(this)) {
            pendingStopWithLocation = true;
            PermisosUtils.solicitarPermisosUbicacion(this, REQUEST_LOCATION_FOR_STOP);
            return;
        }

        fetchLocationAndSave(stopName);
    }

    /**
     * Obtiene la posición actual para asociarla a la parada. Sin coordenadas la parada
     * sigue siendo útil, pero no se puede calcular la llegada del autobús.
     */
    private void fetchLocationAndSave(String stopName) {
        progressStops.setVisibility(View.VISIBLE);
        FusedLocationProviderClient client =
                LocationServices.getFusedLocationProviderClient(this);

        try {
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                    .addOnSuccessListener(location -> {
                        progressStops.setVisibility(View.GONE);
                        if (location == null) {
                            Toast.makeText(this, R.string.stop_location_failed, Toast.LENGTH_LONG).show();
                            saveStop(stopName, null, null);
                        } else {
                            saveStop(stopName, location.getLatitude(), location.getLongitude());
                        }
                    })
                    .addOnFailureListener(e -> {
                        progressStops.setVisibility(View.GONE);
                        Toast.makeText(this, R.string.stop_location_failed, Toast.LENGTH_LONG).show();
                        saveStop(stopName, null, null);
                    });
        } catch (SecurityException e) {
            progressStops.setVisibility(View.GONE);
            Toast.makeText(this, R.string.stop_location_permission, Toast.LENGTH_LONG).show();
            saveStop(stopName, null, null);
        }
    }

    private void saveStop(String stopName, Double latitude, Double longitude) {
        int selected = spinnerRuta.getSelectedItemPosition();
        String routeId = selected >= 0 ? routeIds.get(selected) : NO_ROUTE;

        Map<String, Object> data = new HashMap<>();
        data.put("ownerUid", driverUid);
        data.put("routeId", routeId);
        data.put("name", stopName);
        data.put("createdAt", System.currentTimeMillis());
        if (latitude != null && longitude != null) {
            data.put("latitude", latitude);
            data.put("longitude", longitude);
            data.put("radius", 50.0);
        }

        progressStops.setVisibility(View.VISIBLE);
        db.collection(COL_STOPS).add(data)
                .addOnSuccessListener(ref -> {
                    if (!routeId.isEmpty()) {
                        db.collection(COL_ROUTES).document(routeId)
                                .update("stopCount", FieldValue.increment(1));
                    }
                    inputStopName.setText("");
                    progressStops.setVisibility(View.GONE);
                    loadStops();
                    Toast.makeText(this, R.string.stop_saved, Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    progressStops.setVisibility(View.GONE);
                    Toast.makeText(this, R.string.stop_save_error, Toast.LENGTH_SHORT).show();
                });
    }

    private void loadStops() {
        progressStops.setVisibility(View.VISIBLE);
        db.collection(COL_STOPS)
                .whereEqualTo("ownerUid", driverUid)
                .get()
                .addOnSuccessListener(query -> {
                    stops.clear();
                    stopIds.clear();
                    stopRouteIds.clear();

                    for (QueryDocumentSnapshot doc : query) {
                        String name = doc.getString("name");
                        String routeId = doc.getString("routeId");
                        stopIds.add(doc.getId());
                        stopRouteIds.add(routeId == null ? NO_ROUTE : routeId);
                        stops.add(name == null ? doc.getId() : name
                                + (routeId == null || routeId.isEmpty() ? "" : " · " + routeName(routeId)));
                    }

                    adapter.notifyDataSetChanged();
                    progressStops.setVisibility(View.GONE);
                    tvEmptyStops.setVisibility(stops.isEmpty() ? View.VISIBLE : View.GONE);
                })
                .addOnFailureListener(e -> {
                    progressStops.setVisibility(View.GONE);
                    Toast.makeText(this, R.string.stops_load_error, Toast.LENGTH_SHORT).show();
                });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_LOCATION_FOR_STOP) return;

        String stopName = inputStopName.getText().toString().trim();
        if (pendingStopWithLocation && !TextUtils.isEmpty(stopName)) {
            pendingStopWithLocation = false;
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                fetchLocationAndSave(stopName);
                return;
            }
            Toast.makeText(this, R.string.stop_location_permission, Toast.LENGTH_LONG).show();
            saveStop(stopName, null, null);
        }
        pendingStopWithLocation = false;
    }

    private String routeName(String routeId) {
        for (int i = 0; i < routeIds.size(); i++) {
            if (routeId.equals(routeIds.get(i))) {
                return routeLabels.get(i);
            }
        }
        return "";
    }

    private void confirmDeleteStop(int position) {
        if (position < 0 || position >= stopIds.size()) return;

        String stopName = stops.get(position);
        String stopId = stopIds.get(position);
        String routeId = stopRouteIds.get(position);

        new AlertDialog.Builder(this)
                .setTitle(R.string.stop_delete_title)
                .setMessage(getString(R.string.stop_delete_message, stopName))
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        db.collection(COL_STOPS).document(stopId).delete()
                                .addOnSuccessListener(unused -> {
                                    if (!routeId.isEmpty()) {
                                        db.collection(COL_ROUTES).document(routeId)
                                                .update("stopCount", FieldValue.increment(-1));
                                    }
                                    loadStops();
                                    Toast.makeText(this, R.string.stop_deleted, Toast.LENGTH_SHORT).show();
                                })
                                .addOnFailureListener(e -> Toast.makeText(this,
                                        R.string.stop_delete_error, Toast.LENGTH_SHORT).show()))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
