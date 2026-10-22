package com.example.school_bus.activities;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.school_bus.BuildConfig;
import com.example.school_bus.R;
import com.example.school_bus.firebase.FirebaseUserRepository;
import com.example.school_bus.services.UbicacionService;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.RoleUtils;
import com.example.school_bus.utils.SettingsPrefs;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.firebase.messaging.FirebaseMessaging;

public class Settings extends AppCompatActivity {

    private MaterialSwitch switchNotifications;
    private SeekBar seekInterval;
    private TextView tvIntervalValue;
    private TextView tvVersion;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_setting);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        switchNotifications = findViewById(R.id.switchNotifications);
        seekInterval = findViewById(R.id.seekInterval);
        tvIntervalValue = findViewById(R.id.tvIntervalValue);
        tvVersion = findViewById(R.id.tvSettingsVersion);

        loadPreferences();

        switchNotifications.setOnCheckedChangeListener((buttonView, isChecked) ->
                SettingsPrefs.setNotificationsEnabled(this, isChecked));

        seekInterval.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int value = SettingsPrefs.clampInterval(progress);
                tvIntervalValue.setText(getResources()
                        .getQuantityString(R.plurals.settings_seconds, value, value));
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) { }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int value = SettingsPrefs.clampInterval(seekBar.getProgress());
                seekInterval.setProgress(value);
                SettingsPrefs.setLocationIntervalSeconds(Settings.this, value);
                // Reinicia el servicio para aplicar la nueva frecuencia.
                if (RoleUtils.isDriver(Settings.this)
                        && getSharedPreferences("route", MODE_PRIVATE).getBoolean("active", false)) {
                    Intent service = new Intent(Settings.this, UbicacionService.class);
                    stopService(service);
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        startForegroundService(service);
                    } else {
                        startService(service);
                    }
                }
            }
        });

        LinearLayout rowPrivacy = findViewById(R.id.rowPrivacy);
        rowPrivacy.setOnClickListener(v -> openLegal(LegalActivity.DOC_PRIVACY));

        LinearLayout rowTerms = findViewById(R.id.rowTerms);
        rowTerms.setOnClickListener(v -> openLegal(LegalActivity.DOC_TERMS));

        LinearLayout rowLicenses = findViewById(R.id.rowLicenses);
        rowLicenses.setOnClickListener(v -> openLegal(LegalActivity.DOC_LICENSES));

        LinearLayout rowDeleteAccount = findViewById(R.id.rowDeleteAccount);
        rowDeleteAccount.setOnClickListener(v -> confirmDeleteAccount());

        tvVersion.setText(getString(R.string.version_label, BuildConfig.VERSION_NAME));
    }

    private void loadPreferences() {
        switchNotifications.setChecked(SettingsPrefs.notificationsEnabled(this));

        int interval = SettingsPrefs.locationIntervalSeconds(this);
        seekInterval.setProgress(interval);
        tvIntervalValue.setText(getResources()
                .getQuantityString(R.plurals.settings_seconds, interval, interval));
    }

    private void openLegal(String document) {
        startActivity(new Intent(this, LegalActivity.class)
                .putExtra(LegalActivity.EXTRA_DOCUMENT, document));
    }

    private void confirmDeleteAccount() {
        boolean isDriver = RoleUtils.isDriver(this);
        String message = isDriver
                ? getString(R.string.delete_account_message_driver)
                : getString(R.string.delete_account_message);

        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_account_title)
                .setMessage(message)
                .setPositiveButton(R.string.delete_account_confirm, (dialog, which) -> deleteAccount())
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void deleteAccount() {
        // Detener cualquier compartición de ubicación antes de borrar los datos.
        stopService(new Intent(this, UbicacionService.class));

        FirebaseUserRepository repository = new FirebaseUserRepository(this);
        repository.deleteAccount(new FirebaseUserRepository.SimpleCallback() {
            @Override
            public void onSuccess() {
                FirebaseMessaging.getInstance().deleteToken();
                SessionManager.clear(Settings.this);
                Toast.makeText(Settings.this, R.string.delete_account_done, Toast.LENGTH_LONG).show();

                Intent intent = new Intent(Settings.this, Login.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                finish();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(Settings.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadPreferences();
    }
}
