package com.example.school_bus.activities;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.school_bus.BuildConfig;
import com.example.school_bus.R;
import com.example.school_bus.firebase.BusRepository;
import com.example.school_bus.firebase.FirebaseUserRepository;
import com.example.school_bus.services.UbicacionService;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.RoleUtils;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.messaging.FirebaseMessaging;

public class ProfileActivity extends AppCompatActivity {

    TextView tvProfileName, tvProfileEmail, tvProfileRole;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        tvProfileName = findViewById(R.id.tvProfileName);
        tvProfileEmail = findViewById(R.id.tvProfileEmail);
        tvProfileRole = findViewById(R.id.tvProfileRole);

        TextView tvVersion = findViewById(R.id.tvProfileVersion);
        tvVersion.setText(getString(R.string.version_label, BuildConfig.VERSION_NAME));

        loadProfileData();

        LinearLayout rowEditProfile = findViewById(R.id.rowEditProfile);
        rowEditProfile.setOnClickListener(v -> startActivity(new Intent(this, EditProfileActivity.class)));

        LinearLayout rowSettings = findViewById(R.id.rowSettings);
        rowSettings.setOnClickListener(v -> startActivity(new Intent(this, Settings.class)));

        LinearLayout rowLogout = findViewById(R.id.rowLogout);
        rowLogout.setOnClickListener(v -> confirmLogout());

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        bottomNav.getMenu().findItem(R.id.nav_routes).setVisible(RoleUtils.isDriver(this));
        bottomNav.setSelectedItemId(R.id.nav_profile);
        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_profile) {
                return true;
            } else if (id == R.id.nav_home) {
                startActivity(new Intent(this, DashboardActivity.class));
                return true;
            } else if (id == R.id.nav_map) {
                startActivity(new Intent(this, RoleUtils.mapActivity(this)));
                return true;
            } else if (id == R.id.nav_routes) {
                startActivity(new Intent(this, GestionRutasActivity.class));
                return true;
            }
            return false;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadProfileData();
    }

    private void loadProfileData() {
        String name = SessionManager.getDisplayName(this);
        String email = SessionManager.getEmail(this);
        String role = SessionManager.getRole(this);

        tvProfileName.setText(name.isEmpty() ? getString(R.string.default_user_name) : name);
        tvProfileEmail.setText(email.isEmpty() ? "—" : email);
        tvProfileRole.setText(role.isEmpty() ? "—" : RoleUtils.displayName(role));
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.logout_title)
                .setMessage(R.string.logout_message)
                .setPositiveButton(R.string.logout_title, (dialog, which) -> logout())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void logout() {
        // 1. Dejar de compartir ubicación (si era conductor)
        stopService(new Intent(this, UbicacionService.class));
        String uid = SessionManager.getUid(this);
        if (RoleUtils.isDriver(this) && !uid.isEmpty()) {
            BusRepository.stopPublishing(uid);
        }

        // 2. Desvincular el token de notificaciones del dispositivo
        FirebaseUserRepository repository = new FirebaseUserRepository(this);
        if (!uid.isEmpty()) {
            repository.deleteDeviceToken(uid);
        }
        FirebaseMessaging.getInstance().deleteToken();

        // 3. Cerrar sesión local y de Firebase
        FirebaseAuth.getInstance().signOut();
        SessionManager.clear(this);

        Intent intent = new Intent(this, Login.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
    }
}
