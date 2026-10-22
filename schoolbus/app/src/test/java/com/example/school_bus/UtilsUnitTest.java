package com.example.school_bus;

import org.junit.Test;
import static org.junit.Assert.*;

import com.example.school_bus.utils.ValidationUtils;
import com.example.school_bus.utils.DateUtils;
import com.example.school_bus.utils.NetworkUtils;

import java.util.Locale;

public class UtilsUnitTest {

    // --- ValidationUtils Tests ---

    @Test
    public void testIsFieldEmpty() {
        assertTrue(ValidationUtils.isFieldEmpty(null));
        assertTrue(ValidationUtils.isFieldEmpty(""));
        assertTrue(ValidationUtils.isFieldEmpty("   "));
        assertFalse(ValidationUtils.isFieldEmpty("text"));
        assertFalse(ValidationUtils.isFieldEmpty(" text "));
    }

    @Test
    public void testIsValidEmail() {
        assertTrue(ValidationUtils.isValidEmail("test@schoolbus.com"));
        assertTrue(ValidationUtils.isValidEmail("driver.one@gmail.com"));
        assertTrue(ValidationUtils.isValidEmail("parent+tag@example.org"));
        assertFalse(ValidationUtils.isValidEmail("testschoolbus.com"));
        assertFalse(ValidationUtils.isValidEmail("test@"));
        assertFalse(ValidationUtils.isValidEmail("@domain.com"));
        assertFalse(ValidationUtils.isValidEmail(""));
        assertFalse(ValidationUtils.isValidEmail(null));
    }

    @Test
    public void testIsValidPassword() {
        assertTrue(ValidationUtils.isValidPassword("123456"));
        assertTrue(ValidationUtils.isValidPassword("abcdefghijklmnopqrstuvwxyz1234"));
        assertFalse(ValidationUtils.isValidPassword("12345"));
        assertFalse(ValidationUtils.isValidPassword(""));
        assertFalse(ValidationUtils.isValidPassword(null));
    }

    @Test
    public void testIsStrongPassword() {
        assertTrue(ValidationUtils.isStrongPassword("Abcdef1!"));
        assertTrue(ValidationUtils.isStrongPassword("Password123!"));
        assertFalse(ValidationUtils.isStrongPassword("password")); // no upper, no number, no special
        assertFalse(ValidationUtils.isStrongPassword("PASSWORD1!")); // no lower
        assertFalse(ValidationUtils.isStrongPassword("Password!")); // no number
        assertFalse(ValidationUtils.isStrongPassword("Password123")); // no special
        assertFalse(ValidationUtils.isStrongPassword("")); // too short
        assertFalse(ValidationUtils.isStrongPassword(null));
    }

    @Test
    public void testIsValidName() {
        assertTrue(ValidationUtils.isValidName("Juan"));
        assertTrue(ValidationUtils.isValidName("María José"));
        assertFalse(ValidationUtils.isValidName("J")); // too short
        assertFalse(ValidationUtils.isValidName("")); // empty
        assertFalse(ValidationUtils.isValidName(null));
    }

    @Test
    public void testIsValidNameFormat() {
        assertTrue(ValidationUtils.isValidNameFormat("Juan"));
        assertTrue(ValidationUtils.isValidNameFormat("María José"));
        assertTrue(ValidationUtils.isValidNameFormat("Óscar"));
        assertFalse(ValidationUtils.isValidNameFormat("Juan123"));
        assertFalse(ValidationUtils.isValidNameFormat("Juan@"));
        assertFalse(ValidationUtils.isValidNameFormat(""));
        assertFalse(ValidationUtils.isValidNameFormat(null));
    }

    @Test
    public void testIsValidPhone() {
        assertTrue(ValidationUtils.isValidPhone("612345678"));
        assertTrue(ValidationUtils.isValidPhone("912345678"));
        assertFalse(ValidationUtils.isValidPhone("61234567")); // 8 digits
        assertFalse(ValidationUtils.isValidPhone("6123456789")); // 10 digits
        assertFalse(ValidationUtils.isValidPhone("abc123456"));
        assertFalse(ValidationUtils.isValidPhone(""));
        assertFalse(ValidationUtils.isValidPhone(null));
    }

    @Test
    public void testIsValidTime() {
        assertTrue(ValidationUtils.isValidTime("08:00"));
        assertTrue(ValidationUtils.isValidTime("14:30"));
        assertTrue(ValidationUtils.isValidTime("23:59"));
        assertTrue(ValidationUtils.isValidTime("00:00"));
        assertFalse(ValidationUtils.isValidTime("24:00"));
        assertFalse(ValidationUtils.isValidTime("12:60"));
        assertFalse(ValidationUtils.isValidTime("8:00")); // needs leading zero for single digit hour? actually regex allows 1-2 digits
        assertTrue(ValidationUtils.isValidTime("8:00")); // regex allows 1-2 digits
        assertFalse(ValidationUtils.isValidTime(""));
        assertFalse(ValidationUtils.isValidTime(null));
    }

    @Test
    public void testCompareTime() {
        assertTrue(ValidationUtils.compareTime("08:00", "14:30") < 0);
        assertTrue(ValidationUtils.compareTime("14:30", "08:00") > 0);
        assertEquals(0, ValidationUtils.compareTime("10:00", "10:00"));
    }

    @Test
    public void testValidateRegistration() {
        assertNull(ValidationUtils.validateRegistration("Juan", "García", "juan@test.com", "password123"));
        assertEquals("el nombre es obligatorio", ValidationUtils.validateRegistration("", "García", "juan@test.com", "password123"));
        assertEquals("el apellido es obligatorio", ValidationUtils.validateRegistration("Juan", "", "juan@test.com", "password123"));
        assertEquals("email no válido", ValidationUtils.validateRegistration("Juan", "García", "invalid", "password123"));
        assertEquals("la contraseña debe tener entre 6 y 50 caracteres", ValidationUtils.validateRegistration("Juan", "García", "juan@test.com", "12345"));
    }

    @Test
    public void testValidateLogin() {
        assertNull(ValidationUtils.validateLogin("juan@test.com", "password123"));
        assertEquals("email no válido", ValidationUtils.validateLogin("invalid", "password123"));
        assertEquals("la contraseña es obligatoria", ValidationUtils.validateLogin("juan@test.com", ""));
    }

    @Test
    public void testValidateProfile() {
        assertNull(ValidationUtils.validateProfile("Juan", "García", "612345678"));
        assertEquals("el nombre es obligatorio", ValidationUtils.validateProfile("", "García", "612345678"));
        assertEquals("el teléfono debe tener 9 dígitos", ValidationUtils.validateProfile("Juan", "García", "123"));
    }

    @Test
    public void testValidateRoute() {
        assertNull(ValidationUtils.validateRoute("Ruta A", "Descripción", "08:00", "14:00"));
        assertEquals("el nombre de la ruta es obligatorio", ValidationUtils.validateRoute("", "Descripción", "08:00", "14:00"));
        assertEquals("la hora de inicio debe ser anterior a la hora de fin", ValidationUtils.validateRoute("Ruta A", "Descripción", "14:00", "08:00"));
    }

    @Test
    public void testIsValidAccessCode() {
        assertTrue(ValidationUtils.isValidAccessCode("ABC123"));
        assertTrue(ValidationUtils.isValidAccessCode("abcdef"));
        assertTrue(ValidationUtils.isValidAccessCode("123456"));
        assertFalse(ValidationUtils.isValidAccessCode("ABC12")); // 5 chars
        assertFalse(ValidationUtils.isValidAccessCode("ABC1234")); // 7 chars
        assertFalse(ValidationUtils.isValidAccessCode("ABC-12")); // special char
    }

    // --- DateUtils Tests ---

    @Test
    public void testDateUtilsFormats() {
        String date = DateUtils.getCurrentDate();
        assertNotNull(date);
        assertTrue(date.matches("\\d{2}/\\d{2}/\\d{4}"));

        String time = DateUtils.getCurrentTime();
        assertNotNull(time);
        assertTrue(time.matches("\\d{2}:\\d{2}"));

        String dateTime = DateUtils.getCurrentDateTime();
        assertNotNull(dateTime);
        assertTrue(dateTime.matches("\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}"));
    }

    @Test
    public void testTimestampToDate() {
        long timestamp = 1716249600000L; // 21 may 2024 00:00:00 UTC
        String formatted = DateUtils.timestampToDate(timestamp);
        assertNotNull(formatted);
        assertFalse(formatted.trim().isEmpty());
    }

    @Test
    public void testFormatDate() {
        long timestamp = 1716249600000L;
        String formatted = DateUtils.formatDate(timestamp);
        assertNotNull(formatted);
        assertFalse(formatted.trim().isEmpty());
    }

    @Test
    public void testIsValidTimeDateUtils() {
        assertTrue(DateUtils.isValidTime("08:00"));
        assertTrue(DateUtils.isValidTime("23:59"));
        assertFalse(DateUtils.isValidTime("24:00"));
        assertFalse(DateUtils.isValidTime(""));
        assertFalse(DateUtils.isValidTime(null));
    }
}