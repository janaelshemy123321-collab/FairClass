package com.mycompany.fairclass.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mycompany.fairclass.exception.AuthenticationException;
import org.junit.jupiter.api.Test;

class UserTest {

    @Test
    void passwordIsCheckedThroughTheHash() {
        Student mona = TestData.student(2, "Mona");
        assertTrue(mona.checkPassword("secret1"));
        assertFalse(mona.checkPassword("wrong"));
        assertFalse(mona.checkPassword(null));
    }

    @Test
    void changePasswordNeedsTheOldOne() throws AuthenticationException {
        Student mona = TestData.student(2, "Mona");
        assertThrows(AuthenticationException.class, () -> mona.changePassword("wrong", "newpass1"));
        mona.changePassword("secret1", "newpass1");
        assertTrue(mona.checkPassword("newpass1"));
        assertFalse(mona.checkPassword("secret1"));
    }

    @Test
    void shortPasswordAndBadEmailAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new Student(1, "A", "a@test.edu", "123", "R1"));
        assertThrows(IllegalArgumentException.class,
                () -> new Student(1, "A", "not-an-email", "123456", "R1"));
    }

    @Test
    void polymorphismGivesEachRoleItsName() {
        User user = TestData.student(2, "Mona");
        assertEquals("Student", user.getRole());
        user = TestData.instructor();
        assertEquals("Instructor", user.getRole());
    }

    @Test
    void usersWithTheSameIdAreEqual() {
        assertEquals(TestData.student(2, "Mona"), new Student(2, "Other", "o@test.edu", "secret1", "R"));
    }
}
