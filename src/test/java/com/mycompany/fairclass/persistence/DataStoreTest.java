package com.mycompany.fairclass.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mycompany.fairclass.exception.AuthenticationException;
import com.mycompany.fairclass.model.Course;
import com.mycompany.fairclass.model.Question;
import com.mycompany.fairclass.model.Quiz;
import com.mycompany.fairclass.model.User;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void dataSurvivesSaveAndLoad() throws Exception {
        Path file = tempDir.resolve("data.dat");
        DataStore first = DataStore.createForFile(file);
        assertFalse(first.load()); // no file yet
        SampleData.load(first);
        first.save();

        DataStore second = DataStore.createForFile(file);
        assertTrue(second.load());
        User doctor = second.login("shady@fairclass.edu", SampleData.DEMO_PASSWORD);
        assertEquals("Instructor", doctor.getRole());
        Course oop = second.getAllCourses().get(0);
        assertEquals(4, oop.getStudentsCount());
        Question firstQuestion = oop.getSessions().get(0).getQuestions().get(0);
        assertEquals(2, firstQuestion.getResponseCount());
        // new ids continue after the loaded ones
        assertTrue(second.nextId() > doctor.getId());
    }

    @Test
    void wrongPasswordIsRejected() {
        DataStore store = DataStore.createForFile(tempDir.resolve("x.dat"));
        SampleData.load(store);
        assertThrows(AuthenticationException.class, () -> store.login("shady@fairclass.edu", "nope"));
        assertThrows(AuthenticationException.class, () -> store.login("nobody@x.com", "123456"));
    }

    @Test
    void csvExportWritesOneRowPerStudent() throws Exception {
        DataStore store = DataStore.createForFile(tempDir.resolve("y.dat"));
        SampleData.load(store);
        Course oop = store.getAllCourses().get(0);
        Quiz quiz = oop.getQuizzes().get(0);
        Path csv = tempDir.resolve("grades.csv");
        CsvExporter.exportQuizGrades(quiz, csv);
        List<String> lines = Files.readAllLines(csv);
        assertEquals(1 + oop.getStudentsCount(), lines.size());

        Path participation = tempDir.resolve("participation.csv");
        CsvExporter.exportParticipation(oop, participation);
        assertTrue(Files.readAllLines(participation).get(1).contains("100.0")); // Mona answered both
    }

    @Test
    void csvValuesWithCommasAreQuoted() {
        assertEquals("\"Ali, Omar\"", CsvExporter.escape("Ali, Omar"));
        assertEquals("plain", CsvExporter.escape("plain"));
    }
}
