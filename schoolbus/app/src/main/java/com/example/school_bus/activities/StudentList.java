package com.example.school_bus.activities;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.school_bus.R;
import com.example.school_bus.adapters.StudentAdapter;
import com.example.school_bus.database.FirebaseHelper;
import com.example.school_bus.models.Student;
import com.example.school_bus.session.SessionManager;
import com.example.school_bus.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Familias vinculadas al conductor mediante código de invitación.
 */
public class StudentList extends AppCompatActivity {

    RecyclerView recyclerView;
    TextView tvEmptyStudents;
    StudentAdapter adapter;
    List<Student> families;
    FirebaseHelper firebaseHelper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_student_list);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        setTitle(R.string.linked_families_title);

        if (!RoleUtils.isDriver(this)) {
            Toast.makeText(this, R.string.only_driver_section, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        recyclerView = findViewById(R.id.recyclerStudents);
        tvEmptyStudents = findViewById(R.id.tvEmptyStudents);
        tvEmptyStudents.setText(R.string.linked_families_empty);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        firebaseHelper = new FirebaseHelper();
        families = new ArrayList<>();

        adapter = new StudentAdapter(families);
        recyclerView.setAdapter(adapter);

        loadFamilies();
    }

    private void loadFamilies() {
        String driverUid = SessionManager.getUid(this);
        if (driverUid.isEmpty()) {
            Toast.makeText(this, R.string.session_expired, Toast.LENGTH_SHORT).show();
            return;
        }

        firebaseHelper.getLinkedFamilies(driverUid, new FirebaseHelper.OnListListener() {
            @Override
            public void onSuccess(List<Map<String, Object>> list) {
                List<Student> loaded = new ArrayList<>();
                for (Map<String, Object> data : list) {
                    String name = safeText((String) data.get("name"), "")
                            + " " + safeText((String) data.get("surname"), "");
                    String email = safeText((String) data.get("email"), "—");
                    String role = safeText((String) data.get("role"), "");
                    String detail = email + (role.isEmpty() ? "" : " · " + RoleUtils.displayName(role));

                    Student family = new Student(null, name.trim().isEmpty()
                            ? getString(R.string.default_user_name) : name.trim(),
                            null, null, detail, null);
                    family.setId((String) data.get("id"));
                    loaded.add(family);
                }
                adapter.replaceItems(loaded);
                updateEmptyState(loaded.size());
            }

            @Override
            public void onFailure(String error) {
                Toast.makeText(StudentList.this, R.string.families_load_error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateEmptyState(int count) {
        tvEmptyStudents.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        recyclerView.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
    }

    private String safeText(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }
}
