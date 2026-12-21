package com.example.school_bus;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.school_bus.models.User;
import com.example.school_bus.session.SessionManager;

import org.junit.Before;
import org.junit.Test;

public class SessionManagerTest {

    private Context context;
    private SharedPreferences prefs;
    private SharedPreferences.Editor editor;

    @Before
    public void setUp() {
        context = mock(Context.class);
        prefs = mock(SharedPreferences.class);
        editor = mock(SharedPreferences.Editor.class, RETURNS_SELF);
        when(context.getSharedPreferences("session", Context.MODE_PRIVATE)).thenReturn(prefs);
        when(prefs.edit()).thenReturn(editor);
    }

    @Test
    public void saveUserGuardaTodosLosCampos() {
        User user = new User("uid123", "Juan", "García", "juan@test.com", "driver");
        user.setPhone("612345678");
        user.setLinkedDriverUid("driver456");

        SessionManager.saveUser(context, user);

        verify(editor).putString("uid", "uid123");
        verify(editor).putString("name", "Juan");
        verify(editor).putString("surname", "García");
        verify(editor).putString("email", "juan@test.com");
        verify(editor).putString("role", "driver");
        verify(editor).putString("phone", "612345678");
        verify(editor).putString("linked_driver_uid", "driver456");
        verify(editor).apply();
    }

    @Test
    public void saveUserNoRompeConValoresNulos() {
        User user = new User();
        SessionManager.saveUser(context, user);
        verify(editor).putString(eq("name"), eq(""));
    }

    @Test
    public void getEmailDevuelveElValorGuardado() {
        when(prefs.getString("email", "")).thenReturn("familia@test.com");
        assertEquals("familia@test.com", SessionManager.getEmail(context));
    }
}
