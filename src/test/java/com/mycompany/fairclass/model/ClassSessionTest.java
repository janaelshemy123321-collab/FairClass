package com.mycompany.fairclass.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mycompany.fairclass.exception.DuplicateResponseException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClassSessionTest {

    private Course course;
    private ClassSession session;
    private Student mona;
    private Question question;

    @BeforeEach
    void setUp() {
        course = new Course(100, "OOP", TestData.instructor());
        mona = TestData.student(2, "Mona");
        course.addStudent(mona);
        session = new ClassSession(200, course, LocalDateTime.now());
        course.addSession(session);
        question = new TrueFalseQuestion(300, "A Set allows duplicates", 1, false);
        session.addQuestion(question);
    }

    @Test
    void newSessionStartsScheduled() {
        assertEquals(SessionStatus.SCHEDULED, session.getStatus());
    }

    @Test
    void enrolledStudentAnswersDuringActiveSession() throws DuplicateResponseException {
        session.startSession();
        question.activateQuestion();
        QuestionResponse r = session.submitAnswer(1, mona, question, "false");
        assertEquals(1, r.getGrade());
        assertEquals(1, question.getResponseCount());
    }

    @Test
    void cannotAnswerBeforeSessionStarts() {
        question.activateQuestion();
        assertThrows(IllegalStateException.class, () -> session.submitAnswer(1, mona, question, "false"));
    }

    @Test
    void studentNotEnrolledCannotAnswer() {
        session.startSession();
        question.activateQuestion();
        Student stranger = TestData.student(9, "Stranger");
        assertThrows(IllegalArgumentException.class,
                () -> session.submitAnswer(1, stranger, question, "false"));
    }

    @Test
    void endingSessionClosesOpenQuestions() {
        session.startSession();
        question.activateQuestion();
        session.endSession();
        assertEquals(QuestionStatus.CLOSED, question.getStatus());
        assertThrows(IllegalStateException.class,
                () -> session.addQuestion(new EssayQuestion(301, "Late", 1)));
    }

    @Test
    void cannotEndSessionThatDidNotStart() {
        assertThrows(IllegalStateException.class, session::endSession);
    }

    @Test
    void sessionOfAnotherCourseIsRejected() {
        Course physics = new Course(101, "Physics", TestData.instructor());
        ClassSession physicsSession = new ClassSession(201, physics, LocalDateTime.now());
        assertThrows(IllegalArgumentException.class, () -> course.addSession(physicsSession));
    }

    @Test
    void studentCannotEnrolTwice() {
        course.addStudent(mona);
        assertEquals(1, course.getStudentsCount());
    }
}
