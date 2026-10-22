package com.example.school_bus.activities;

import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.school_bus.R;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.RoleUtils;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Vincula la cuenta de una familia o estudiante con el autobús de un conductor
 * mediante un código de un solo uso.
 */
public class UsarCodigoActivity extends AppCompatActivity {

    private EditText inputCodigo;
    private Button btnUsar;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_usar_codigo);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        db = FirebaseFirestore.getInstance();
        inputCodigo = findViewById(R.id.inputCodigo);
        btnUsar = findViewById(R.id.btnUsarCodigo);

        btnUsar.setOnClickListener(v -> usarCodigo());
    }

    private void usarCodigo() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(this, R.string.session_expired, Toast.LENGTH_SHORT).show();
            return;
        }

        if (RoleUtils.isDriver(this)) {
            Toast.makeText(this, R.string.driver_cannot_link, Toast.LENGTH_LONG).show();
            return;
        }

        String codigo = inputCodigo.getText().toString().trim().toUpperCase(Locale.ROOT);
        if (TextUtils.isEmpty(codigo)) {
            inputCodigo.setError(getString(R.string.use_code_required));
            return;
        }
        if (codigo.length() != 6) {
            inputCodigo.setError(getString(R.string.use_code_length));
            return;
        }

        setLoading(true);
        db.collection("codigos_vinculacion").document(codigo).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        setLoading(false);
                        Toast.makeText(this, R.string.code_invalid, Toast.LENGTH_LONG).show();
                        return;
                    }
                    Boolean usado = doc.getBoolean("usado");
                    if (Boolean.TRUE.equals(usado)) {
                        setLoading(false);
                        Toast.makeText(this, R.string.code_already_used, Toast.LENGTH_LONG).show();
                        return;
                    }
                    String driverUid = doc.getString("driverUid");
                    if (TextUtils.isEmpty(driverUid)) {
                        setLoading(false);
                        Toast.makeText(this, R.string.code_invalid, Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (driverUid.equals(user.getUid())) {
                        setLoading(false);
                        Toast.makeText(this, R.string.driver_cannot_link, Toast.LENGTH_LONG).show();
                        return;
                    }
                    marcarUsado(codigo, driverUid, user.getUid());
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this, R.string.code_validate_error, Toast.LENGTH_SHORT).show();
                });
    }

    private void marcarUsado(String codigo, String driverUid, String userUid) {
        DocumentReference codeRef = db.collection("codigos_vinculacion").document(codigo);
        DocumentReference userRef = db.collection("users").document(userUid);

        Map<String, Object> update = new HashMap<>();
        update.put("usado", true);
        update.put("usado_en", System.currentTimeMillis());
        update.put("usadoPor", userUid);

        Map<String, Object> userUpdate = new HashMap<>();
        userUpdate.put("linkedDriverUid", driverUid);
        userUpdate.put("linkedAt", System.currentTimeMillis());

        WriteBatch batch = db.batch();
        batch.update(codeRef, update);
        batch.set(userRef, userUpdate, SetOptions.merge());

        batch.commit()
                .addOnSuccessListener(r -> {
                    setLoading(false);
                    SessionManager.saveLinkedDriverUid(this, driverUid);
                    Toast.makeText(this, R.string.code_link_success, Toast.LENGTH_LONG).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this, R.string.code_link_error, Toast.LENGTH_LONG).show();
                });
    }

    private void setLoading(boolean loading) {
        btnUsar.setEnabled(!loading);
        btnUsar.setText(loading ? getString(R.string.code_linking) : getString(R.string.use_code_action));
    }
}
