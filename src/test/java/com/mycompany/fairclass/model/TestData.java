package com.mycompany.fairclass.model;

/** Small objects shared by the tests. */
final class TestData {

    private TestData() {
    }

    static Instructor instructor() {
        return new Instructor(1, "Dr. Test", "dr@test.edu", "secret1", "INS-1");
    }

    static Student student(int id, String name) {
        return new Student(id, name, name.toLowerCase() + "@test.edu", "secret1", "REG-" + id);
    }
}
