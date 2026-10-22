package com.example.school_bus.activities;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.school_bus.R;
import com.example.school_bus.adapters.RouteAdapter;
import com.example.school_bus.models.Route;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.RoleUtils;
import com.example.school_bus.utils.ValidationUtils;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Gestión de rutas del conductor autenticado. Cada ruta guarda su propietario
 * ({@code ownerUid}) para que ningún usuario vea ni modifique rutas ajenas.
 */
public class GestionRutasActivity extends AppCompatActivity implements RouteAdapter.OnRouteListener {

    private RecyclerView recyclerRoutes;
    private LinearLayout layoutEmpty;
    private RouteAdapter adapter;
    private List<Route> routes;
    private String driverUid;
    private FirebaseFirestore db;

    private static final String COL_ROUTES = "routes";
    private static final String COL_STOPS = "stops";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_gestion_rutas);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());
        setTitle(R.string.routes_title);

        if (!RoleUtils.isDriver(this)) {
            Toast.makeText(this, R.string.only_driver_section, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        driverUid = SessionManager.getUid(this);
        db = FirebaseFirestore.getInstance();

        recyclerRoutes = findViewById(R.id.recyclerRoutes);
        layoutEmpty    = findViewById(R.id.layoutEmpty);
        FloatingActionButton fabAdd = findViewById(R.id.fabAddRoute);

        routes = new ArrayList<>();
        adapter = new RouteAdapter(routes, this);
        recyclerRoutes.setLayoutManager(new LinearLayoutManager(this));
        recyclerRoutes.setAdapter(adapter);

        fabAdd.setOnClickListener(v -> showDialog(null));

        loadRoutes();
    }

    private void loadRoutes() {
        if (driverUid.isEmpty()) {
            Toast.makeText(this, R.string.session_expired, Toast.LENGTH_SHORT).show();
            return;
        }

        db.collection(COL_ROUTES)
                .whereEqualTo("ownerUid", driverUid)
                .get()
                .addOnSuccessListener(snapshot -> {
                    applyRoutes(snapshot);
                    showEmptyState();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, R.string.routes_load_error, Toast.LENGTH_SHORT).show());
    }

    private void applyRoutes(QuerySnapshot snapshot) {
        routes.clear();
        for (QueryDocumentSnapshot doc : snapshot) {
            Route r = new Route();
            r.setId(doc.getId());
            r.setName(doc.getString("name"));
            r.setDescription(doc.getString("description"));
            r.setStartTime(doc.getString("startTime"));
            r.setEndTime(doc.getString("endTime"));
            Long stops = doc.getLong("stopCount");
            r.setStopCount(stops != null ? stops.intValue() : 0);
            Boolean active = doc.getBoolean("active");
            r.setActive(active != null && active);
            routes.add(r);
        }

        Collections.sort(routes, (a, b) -> {
            String left = a.getName() == null ? "" : a.getName();
            String right = b.getName() == null ? "" : b.getName();
            return left.compareToIgnoreCase(right);
        });

        adapter.updateList(routes);
    }

    private void showDialog(Route routeToEdit) {
        View dialogView = LayoutInflater.from(this)
                .inflate(R.layout.dialog_ruta, null);

        EditText etName        = dialogView.findViewById(R.id.etRouteName);
        EditText etDescription = dialogView.findViewById(R.id.etRouteDescription);
        EditText etStartTime   = dialogView.findViewById(R.id.etRouteTimeStart);
        EditText etEndTime     = dialogView.findViewById(R.id.etRouteTimeEnd);

        boolean isEditing = routeToEdit != null;

        if (isEditing) {
            etName.setText(routeToEdit.getName());
            etDescription.setText(routeToEdit.getDescription());
            etStartTime.setText(routeToEdit.getStartTime());
            etEndTime.setText(routeToEdit.getEndTime());
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(isEditing ? R.string.route_edit_title : R.string.route_new_title)
                .setView(dialogView)
                .create();

        dialogView.findViewById(R.id.btnCancel).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btnSave).setOnClickListener(v -> {
            String name        = etName.getText().toString().trim();
            String description = etDescription.getText().toString().trim();
            String startTime   = etStartTime.getText().toString().trim();
            String endTime     = etEndTime.getText().toString().trim();

            String validationError = ValidationUtils.validateRoute(name, description, startTime, endTime);
            if (validationError != null) {
                Toast.makeText(this, validationError, Toast.LENGTH_SHORT).show();
                return;
            }

            if (isEditing) {
                updateRoute(routeToEdit.getId(), name, description, startTime, endTime);
            } else {
                createRoute(name, description, startTime, endTime);
            }
            dialog.dismiss();
        });

        dialog.show();
    }

    private void createRoute(String name, String description,
                             String startTime, String endTime) {
        Map<String, Object> data = new HashMap<>();
        data.put("ownerUid", driverUid);
        data.put("name", name);
        data.put("description", description);
        data.put("startTime", startTime);
        data.put("endTime", endTime);
        data.put("stopCount", 0);
        data.put("active", false);
        data.put("createdAt", System.currentTimeMillis());

        db.collection(COL_ROUTES).add(data)
                .addOnSuccessListener(ref -> {
                    Toast.makeText(this, R.string.route_created, Toast.LENGTH_SHORT).show();
                    loadRoutes();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, R.string.route_save_error, Toast.LENGTH_SHORT).show());
    }

    private void updateRoute(String id, String name, String description,
                             String startTime, String endTime) {
        Map<String, Object> data = new HashMap<>();
        data.put("name", name);
        data.put("description", description);
        data.put("startTime", startTime);
        data.put("endTime", endTime);

        db.collection(COL_ROUTES).document(id).update(data)
                .addOnSuccessListener(unused -> {
                    Toast.makeText(this, R.string.route_updated, Toast.LENGTH_SHORT).show();
                    loadRoutes();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, R.string.route_save_error, Toast.LENGTH_SHORT).show());
    }

    private void deleteRoute(Route route) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.route_delete_title)
                .setMessage(getString(R.string.route_delete_message, route.getName()))
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    // Primero las paradas de la ruta, después la ruta.
                    db.collection(COL_STOPS).whereEqualTo("routeId", route.getId()).get()
                            .addOnSuccessListener(stops -> {
                                for (QueryDocumentSnapshot stop : stops) {
                                    stop.getReference().delete();
                                }
                                db.collection(COL_ROUTES).document(route.getId()).delete()
                                        .addOnSuccessListener(unused -> {
                                            Toast.makeText(this, R.string.route_deleted, Toast.LENGTH_SHORT).show();
                                            loadRoutes();
                                        })
                                        .addOnFailureListener(e -> Toast.makeText(this,
                                                R.string.route_delete_error, Toast.LENGTH_SHORT).show());
                            })
                            .addOnFailureListener(e -> Toast.makeText(this,
                                    R.string.route_delete_error, Toast.LENGTH_SHORT).show());
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showEmptyState() {
        if (routes.isEmpty()) {
            layoutEmpty.setVisibility(View.VISIBLE);
            recyclerRoutes.setVisibility(View.GONE);
        } else {
            layoutEmpty.setVisibility(View.GONE);
            recyclerRoutes.setVisibility(View.VISIBLE);
        }
    }

    @Override
    public void onEdit(Route route) {
        showDialog(route);
    }

    @Override
    public void onDelete(Route route) {
        deleteRoute(route);
    }
}
