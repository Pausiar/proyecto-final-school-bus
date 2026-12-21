package com.example.school_bus.activities;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.ContextCompat;

import com.example.school_bus.R;
import com.example.school_bus.firebase.BusRepository;
import com.example.school_bus.firebase.FirebaseUserRepository;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.PermisosUtils;
import com.example.school_bus.utils.RoleUtils;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

public class DashboardActivity extends AppCompatActivity {

    private static final int REQUEST_NOTIFICATIONS = 210;
    private static final String PREFS_UI = "ui";
    private static final String KEY_NOTIFICATIONS_ASKED = "notifications_rationale_shown";

    private TextView tvHello, tvRole, tvRouteStatus;
    private Button btnMap, btnStudents;
    private ListenerRegistration busListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        tvHello         = findViewById(R.id.tvHello);
        tvRole          = findViewById(R.id.tvRole);
        tvRouteStatus   = findViewById(R.id.tvRouteStatus);
        btnMap          = findViewById(R.id.btnMap);
        btnStudents     = findViewById(R.id.btnStudents);

        enforcePrivacyConsent();
        loadUserData();
        maybeAskForNotifications();

        btnMap.setOnClickListener(v ->
                startActivity(new Intent(this, RoleUtils.mapActivity(this))));

        btnStudents.setOnClickListener(v -> {
            if (RoleUtils.isDriver(this)) {
                startActivity(new Intent(this, StudentList.class));
            } else {
                startActivity(new Intent(this, UsarCodigoActivity.class));
            }
        });

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.getMenu().findItem(R.id.nav_routes).setVisible(RoleUtils.isDriver(this));
        bottomNav.setSelectedItemId(R.id.nav_home);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                return true;
            } else if (id == R.id.nav_map) {
                startActivity(new Intent(this, RoleUtils.mapActivity(this)));
                return true;
            } else if (id == R.id.nav_routes) {
                startActivity(new Intent(this, GestionRutasActivity.class));
                return true;
            } else if (id == R.id.nav_profile) {
                startActivity(new Intent(this, ProfileActivity.class));
                return true;
            }
            return false;
        });
    }

    /**
     * Las cuentas creadas antes de la versión con consentimiento deben aceptarlo
     * para poder seguir usando la app (el registro ya lo exige a las nuevas).
     */
    private void enforcePrivacyConsent() {
        String uid = SessionManager.getUid(this);
        if (uid.isEmpty()) return;

        FirebaseFirestore.getInstance().collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (Boolean.TRUE.equals(doc.getBoolean("acceptedPrivacy"))) {
                        return;
                    }

                    new AlertDialog.Builder(this)
                            .setTitle(R.string.privacy_consent_title)
                            .setMessage(R.string.privacy_consent_message)
                            .setCancelable(false)
                            .setPositiveButton(R.string.privacy_accept, (dialog, which) -> {
                                Map<String, Object> update = new HashMap<>();
                                update.put("acceptedPrivacy", true);
                                update.put("privacyVersion", FirebaseUserRepository.PRIVACY_VERSION);
                                update.put("acceptedPrivacyAt", System.currentTimeMillis());
                                FirebaseFirestore.getInstance().collection("users").document(uid)
                                        .set(update, SetOptions.merge());
                            })
                            .setNegativeButton(R.string.privacy_exit, (dialog, which) -> {
                                FirebaseAuth.getInstance().signOut();
                                SessionManager.clear(this);
                                Intent intent = new Intent(this, Login.class);
                                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(intent);
                            })
                            .show();
                })
                .addOnFailureListener(error ->
                        android.util.Log.w("Dashboard", "No se pudo comprobar el consentimiento", error));
    }

    private void loadUserData() {
        String name = SessionManager.getDisplayName(this);
        String role = SessionManager.getRole(this);
        boolean isDriver = RoleUtils.isDriver(this);

        String displayName = name.isEmpty() ? getString(R.string.default_user_name) : name;
        tvHello.setText(getString(R.string.dashboard_hello, displayName));
        tvRole.setText(role.isEmpty()
                ? getString(R.string.default_user_role)
                : RoleUtils.displayName(role).toUpperCase(java.util.Locale.ROOT));

        btnMap.setText(isDriver ? R.string.dashboard_start_route : R.string.dashboard_view_bus);
        btnStudents.setText(isDriver ? R.string.dashboard_linked_families : R.string.dashboard_link_code);
        btnStudents.setVisibility(View.VISIBLE);

        if (isDriver) {
            tvRouteStatus.setText(getString(R.string.dashboard_driver_hint));
            observeBus();
        } else {
            String driverUid = SessionManager.getLinkedDriverUid(this);
            if (driverUid == null || driverUid.trim().isEmpty()) {
                tvRouteStatus.setText(R.string.dashboard_not_linked);
            } else {
                tvRouteStatus.setText(R.string.dashboard_linked_waiting);
                observeBus();
            }
        }
    }

    private void observeBus() {
        String uid = RoleUtils.isDriver(this)
                ? SessionManager.getUid(this)
                : SessionManager.getLinkedDriverUid(this);
        if (busListener != null) {
            busListener.remove();
            busListener = null;
        }
        busListener = BusRepository.observe(uid, state -> {
            if (state.isLive()) {
                String route = state.routeName == null ? "" : state.routeName.trim();
                tvRouteStatus.setText(route.isEmpty()
                        ? getString(R.string.dashboard_bus_on_route)
                        : getString(R.string.dashboard_bus_on_route_named, route));
            } else if (state.exists && !state.active) {
                tvRouteStatus.setText(R.string.dashboard_bus_stopped);
            } else {
                tvRouteStatus.setText(RoleUtils.isDriver(this)
                        ? getString(R.string.dashboard_driver_hint)
                        : getString(R.string.dashboard_linked_waiting));
            }
        });
    }

    private void maybeAskForNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;

        boolean asked = getSharedPreferences(PREFS_UI, MODE_PRIVATE)
                .getBoolean(KEY_NOTIFICATIONS_ASKED, false);
        if (asked) return;

        getSharedPreferences(PREFS_UI, MODE_PRIVATE)
                .edit().putBoolean(KEY_NOTIFICATIONS_ASKED, true).apply();

        new AlertDialog.Builder(this)
                .setTitle(R.string.notifications_rationale_title)
                .setMessage(R.string.notifications_rationale_message)
                .setPositiveButton(R.string.continue_text, (dialog, which) ->
                        PermisosUtils.solicitarPermisosFMC(this, REQUEST_NOTIFICATIONS))
                .setNegativeButton(R.string.not_now, null)
                .show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_dashboard, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        boolean isDriver = RoleUtils.isDriver(this);
        menu.findItem(R.id.action_stops).setVisible(isDriver);
        menu.findItem(R.id.action_generate_code).setVisible(isDriver);
        menu.findItem(R.id.action_use_code).setVisible(!isDriver);
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_notifications) {
            startActivity(new Intent(this, NotificationActivity.class));
            return true;
        } else if (id == R.id.action_stops) {
            startActivity(new Intent(this, GestionarParadasActivity.class));
            return true;
        } else if (id == R.id.action_generate_code) {
            startActivity(new Intent(this, GenerarCodigoActivity.class));
            return true;
        } else if (id == R.id.action_use_code) {
            startActivity(new Intent(this, UsarCodigoActivity.class));
            return true;
        } else if (id == R.id.action_about) {
            startActivity(new Intent(this, About.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadUserData();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (busListener != null) {
            busListener.remove();
        }
    }
}
