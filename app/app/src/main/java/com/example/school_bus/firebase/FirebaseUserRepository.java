package com.example.school_bus.firebase;

import android.content.Context;

import androidx.annotation.NonNull;

import com.example.school_bus.models.User;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FirebaseUserRepository {

    public interface UserCallback {
        void onSuccess(User user);
        void onError(String message);
    }

    public interface SimpleCallback {
        void onSuccess();
        void onError(String message);
    }

    /** Versión del consentimiento aceptado al registrarse. */
    public static final String PRIVACY_VERSION = "2026-10";

    private static final String COL_USERS = "users";
    private static final String COL_BUSES = BusRepository.COL_BUSES;
    private static final String COL_ROUTES = "routes";
    private static final String COL_STOPS = "stops";
    private static final String COL_TOKENS = "device_tokens";

    private final FirebaseAuth auth;
    private final FirebaseFirestore db;

    public FirebaseUserRepository(@NonNull Context context) {
        Context applicationContext = context.getApplicationContext();
        if (!FirebaseConfig.ensureInitialized(applicationContext)) {
            throw new IllegalStateException("Firebase no está configurado");
        }

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
    }

    public static boolean isAvailable(@NonNull Context context) {
        return FirebaseConfig.ensureInitialized(context.getApplicationContext());
    }

    public boolean hasActiveSession() {
        return auth.getCurrentUser() != null;
    }

    public void signOut() {
        auth.signOut();
    }

    public void registerUser(String name, String surname, String email, String password,
                             String role, boolean acceptedPrivacy, UserCallback callback) {
        if (!acceptedPrivacy) {
            callback.onError("Debes aceptar la política de privacidad para crear una cuenta");
            return;
        }

        auth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        callback.onError(mapAuthError(task.getException()));
                        return;
                    }

                    FirebaseUser currentUser = auth.getCurrentUser();
                    if (currentUser == null) {
                        callback.onError("No se pudo recuperar el usuario creado en Firebase");
                        return;
                    }

                    User user = buildUser(currentUser.getUid(), name, surname, email, role);
                    db.collection(COL_USERS).document(currentUser.getUid())
                            .set(user)
                            .addOnSuccessListener(unused -> callback.onSuccess(user))
                            .addOnFailureListener(error -> {
                                currentUser.delete();
                                callback.onError("Se creó la cuenta, pero falló el guardado del perfil");
                            });
                });
    }

    public void loginUser(String email, String password, UserCallback callback) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {
                    if (!task.isSuccessful()) {
                        callback.onError(mapAuthError(task.getException()));
                        return;
                    }

                    fetchCurrentUserProfile(callback);
                });
    }

    public void fetchCurrentUserProfile(UserCallback callback) {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("No hay una sesión activa en Firebase");
            return;
        }

        db.collection(COL_USERS).document(currentUser.getUid())
                .get()
                .addOnSuccessListener(snapshot -> {
                    User user = snapshot.toObject(User.class);
                    if (user == null) {
                        User fallbackUser = new User();
                        fallbackUser.setId(currentUser.getUid());
                        fallbackUser.setEmail(currentUser.getEmail());
                        fallbackUser.setRole("student");
                        fallbackUser.setActive(true);
                        callback.onSuccess(fallbackUser);
                        return;
                    }

                    if (user.getId() == null || user.getId().trim().isEmpty()) {
                        user.setId(currentUser.getUid());
                    }
                    if (user.getEmail() == null || user.getEmail().trim().isEmpty()) {
                        user.setEmail(currentUser.getEmail());
                    }
                    if (user.getLinkedDriverUid() == null || user.getLinkedDriverUid().trim().isEmpty()) {
                        user.setLinkedDriverUid(snapshot.getString("linked_driver_uid"));
                    }
                    callback.onSuccess(user);
                })
                .addOnFailureListener(error -> callback.onError("No se pudo cargar el perfil desde Firebase"));
    }

    public void updateUserProfile(String name, String surname, String phone, UserCallback callback) {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("No hay una sesión activa en Firebase");
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("name", name);
        data.put("surname", surname);
        data.put("phone", phone);

        db.collection(COL_USERS).document(currentUser.getUid())
                .set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    User updatedUser = new User();
                    updatedUser.setId(currentUser.getUid());
                    updatedUser.setName(name);
                    updatedUser.setSurname(surname);
                    updatedUser.setPhone(phone);
                    callback.onSuccess(updatedUser);
                })
                .addOnFailureListener(error -> callback.onError("No se pudo actualizar el perfil"));
    }

    /** Guarda el token de notificaciones del dispositivo en el perfil del usuario. */
    public void saveDeviceToken(@NonNull String token, @NonNull SimpleCallback callback) {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("No hay sesión activa");
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("uid", currentUser.getUid());
        data.put("token", token);
        data.put("actualizado", System.currentTimeMillis());

        db.collection(COL_TOKENS).document(currentUser.getUid())
                .set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> callback.onSuccess())
                .addOnFailureListener(e -> callback.onError("No se pudo registrar el dispositivo"));
    }

    public void deleteDeviceToken(@NonNull String uid) {
        db.collection(COL_TOKENS).document(uid).delete();
    }

    /**
     * Elimina la cuenta y los datos personales del usuario (derecho de supresión, RGPD art. 17).
     * Borra perfil, token de notificaciones, posición del autobús (si es conductor) y rutas/paradas
     * propias. Las familias vinculadas dejan de recibir datos al desaparecer el documento del bus.
     */
    public void deleteAccount(@NonNull SimpleCallback callback) {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) {
            callback.onError("No hay una sesión activa en Firebase");
            return;
        }

        final String uid = currentUser.getUid();
        List<Task<?>> cleanupTasks = new ArrayList<>();

        cleanupTasks.add(db.collection(COL_BUSES).document(uid).delete());
        cleanupTasks.add(db.collection(COL_TOKENS).document(uid).delete());

        // Rutas y paradas del conductor
        cleanupTasks.add(deleteOwnedCollection(COL_ROUTES, uid));
        cleanupTasks.add(deleteOwnedCollection(COL_STOPS, uid));

        Tasks.whenAllComplete(cleanupTasks)
                .addOnCompleteListener(unused -> db.collection(COL_USERS).document(uid).delete()
                        .addOnCompleteListener(profileTask -> {
                            if (!profileTask.isSuccessful()) {
                                callback.onError("No se pudo eliminar el perfil. Inténtalo de nuevo.");
                                return;
                            }
                            currentUser.delete()
                                    .addOnSuccessListener(ok -> callback.onSuccess())
                                    .addOnFailureListener(error -> {
                                        android.util.Log.w("FirebaseUserRepository",
                                                "No se pudo borrar el usuario de Auth", error);
                                        if (error instanceof FirebaseAuthRecentLoginRequiredException) {
                                            callback.onError("Por seguridad, vuelve a iniciar sesión y repite la eliminación de la cuenta");
                                        } else {
                                            callback.onError("No se pudo eliminar la cuenta. Inténtalo de nuevo");
                                        }
                                    });
                        })
                        .addOnFailureListener(e ->
                                callback.onError("No se pudo eliminar el perfil. Inténtalo de nuevo.")));
    }

    private Task<Void> deleteOwnedCollection(String collection, String uid) {
        return db.collection(collection).whereEqualTo("ownerUid", uid).get()
                .continueWithTask(task -> {
                    List<Task<Void>> deletes = new ArrayList<>();
                    if (task.isSuccessful() && task.getResult() != null) {
                        for (QueryDocumentSnapshot doc : task.getResult()) {
                            deletes.add(doc.getReference().delete());
                        }
                    }
                    return deletes.isEmpty() ? Tasks.forResult(null) : Tasks.whenAll(deletes);
                });
    }

    private User buildUser(String id, String name, String surname, String email, String role) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setSurname(surname);
        user.setEmail(email);
        user.setRole(role);
        user.setActive(true);
        user.setAcceptedPrivacy(true);
        user.setPrivacyVersion(PRIVACY_VERSION);
        user.setAcceptedPrivacyAt(System.currentTimeMillis());
        return user;
    }

    private String mapAuthError(Exception exception) {
        if (exception instanceof FirebaseAuthWeakPasswordException) {
            return "La contraseña debe tener al menos 6 caracteres";
        }
        if (exception instanceof FirebaseAuthUserCollisionException) {
            return "Ya existe una cuenta con ese email";
        }
        if (exception instanceof FirebaseAuthInvalidUserException) {
            return "No existe una cuenta con ese email";
        }
        if (exception instanceof FirebaseAuthInvalidCredentialsException) {
            return "Email o contraseña no válidos";
        }
        if (exception instanceof FirebaseNetworkException) {
            return "No hay conexión para acceder a Firebase";
        }
        if (exception instanceof FirebaseTooManyRequestsException) {
            return "Demasiados intentos. Inténtalo más tarde";
        }
        if (exception instanceof FirebaseAuthRecentLoginRequiredException) {
            return "Por seguridad, vuelve a iniciar sesión y repite la operación";
        }
        if (exception != null && exception.getLocalizedMessage() != null) {
            return exception.getLocalizedMessage();
        }
        return "No se pudo completar la operación con Firebase";
    }
}
