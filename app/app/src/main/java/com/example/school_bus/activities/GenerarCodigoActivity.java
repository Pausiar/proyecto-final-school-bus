package com.example.school_bus.activities;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.example.school_bus.R;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.RoleUtils;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;

/**
 * El conductor genera un código de un solo uso para que una familia se vincule.
 * Al generar uno nuevo se invalidan los códigos anteriores.
 */
public class GenerarCodigoActivity extends AppCompatActivity {

    private TextView txtCodigo;
    private FirebaseFirestore db;
    private String lastCode = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_generar_codigo);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        db = FirebaseFirestore.getInstance();
        txtCodigo = findViewById(R.id.txtCodigoGenerado);
        Button btnGenerar = findViewById(R.id.btnGenerarCodigo);

        btnGenerar.setOnClickListener(v -> generarCodigo());
        txtCodigo.setOnClickListener(v -> copiarCodigo());
    }

    private void generarCodigo() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(this, R.string.session_expired, Toast.LENGTH_SHORT).show();
            return;
        }

        if (!RoleUtils.isDriver(this)) {
            Toast.makeText(this, R.string.only_driver_section, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        String codigo = nuevoCodigo();

        Map<String, Object> data = new HashMap<>();
        data.put("codigo", codigo);
        data.put("driverUid", user.getUid());
        data.put("usado", false);
        data.put("creado", System.currentTimeMillis());

        // Un solo código válido por conductor.
        db.collection("codigos_vinculacion")
                .whereEqualTo("driverUid", user.getUid())
                .get()
                .addOnSuccessListener(existing -> {
                    for (QueryDocumentSnapshot doc : existing) {
                        doc.getReference().delete();
                    }
                });

        db.collection("codigos_vinculacion")
                .document(codigo)
                .set(data)
                .addOnSuccessListener(r -> {
                    lastCode = codigo;
                    txtCodigo.setText(codigo);
                    Toast.makeText(this, R.string.code_generated_hint, Toast.LENGTH_LONG).show();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, R.string.code_generate_error, Toast.LENGTH_SHORT).show());
    }

    private void copiarCodigo() {
        if (lastCode.isEmpty()) return;

        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("School Bus", lastCode));
            Toast.makeText(this, R.string.code_copied, Toast.LENGTH_SHORT).show();
        }
    }

    private String nuevoCodigo() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder sb = new StringBuilder();
        SecureRandom r = new SecureRandom();
        for (int i = 0; i < 6; i++) {
            sb.append(chars.charAt(r.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
