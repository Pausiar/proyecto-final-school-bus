package com.example.school_bus.database;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Consultas de solo lectura usadas por las pantallas de avisos y de familias vinculadas.
 */
public class FirebaseHelper {

    public static final String COL_USERS = "users";
    public static final String COL_NOTIFICATIONS = "notifications";

    private final FirebaseFirestore db;

    public FirebaseHelper() {
        db = FirebaseFirestore.getInstance();
    }

    /** Familias y estudiantes vinculados al conductor indicado. */
    public void getLinkedFamilies(String driverUid, OnListListener listener) {
        db.collection(COL_USERS)
                .whereEqualTo("linkedDriverUid", driverUid)
                .limit(100)
                .get()
                .addOnSuccessListener(query -> {
                    List<Map<String, Object>> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        Map<String, Object> data = doc.getData();
                        data.put("id", doc.getId());
                        list.add(data);
                    }
                    listener.onSuccess(list);
                })
                .addOnFailureListener(e -> listener.onFailure(e.getMessage()));
    }

    /** Avisos publicados por el centro o el equipo del proyecto. */
    public void getAllNotifications(OnListListener listener) {
        db.collection(COL_NOTIFICATIONS)
                .orderBy("date", Query.Direction.DESCENDING)
                .get()
                .addOnSuccessListener(query -> {
                    List<Map<String, Object>> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        Map<String, Object> data = doc.getData();
                        data.put("id", doc.getId());
                        list.add(data);
                    }
                    listener.onSuccess(list);
                })
                .addOnFailureListener(e -> listener.onFailure(e.getMessage()));
    }

    public interface OnListListener {
        void onSuccess(List<Map<String, Object>> list);
        void onFailure(String error);
    }
}
