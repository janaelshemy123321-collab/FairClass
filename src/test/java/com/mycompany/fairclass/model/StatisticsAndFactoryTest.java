package com.mycompany.fairclass.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class StatisticsAndFactoryTest {

    @Test
    void participationIsCalculatedPerStudent() throws Exception {
        Course course = new Course(100, "OOP", TestData.instructor());
        Student mona = TestData.student(2, "Mona");
        Student omar = TestData.student(3, "Omar");
        course.addStudent(mona);
        course.addStudent(omar);
        ClassSession session = new ClassSession(200, course, LocalDateTime.now());
        course.addSession(session);
        Question q1 = new TrueFalseQuestion(1, "Q1", 1, true);
        Question q2 = new TrueFalseQuestion(2, "Q2", 1, true);
        Question notAsked = new TrueFalseQuestion(3, "Draft", 1, true);
        session.addQuestion(q1);
        session.addQuestion(q2);
        session.addQuestion(notAsked);
        session.startSession();
        q1.activateQuestion();
        q2.activateQuestion();
        session.submitAnswer(10, mona, q1, "true");
        session.submitAnswer(11, mona, q2, "false");

        CourseStatistics stats = new CourseStatistics(course);
        assertEquals(2, stats.getAskedQuestionsCount()); // the draft one is not counted
        assertEquals(100, stats.getParticipationRate(mona));
        assertEquals(0, stats.getParticipationRate(omar));
        assertEquals(50, stats.getClassParticipationRate());
        assertEquals(50, stats.getSessionParticipationRate(session));
        assertEquals(List.of(omar), stats.getNonParticipants());
        assertEquals(List.of(omar, mona), stats.getStudentsByParticipation());
    }

    @Test
    void factoryCreatesTheRightType() {
        assertInstanceOf(MultipleChoiceQuestion.class, QuestionFactory.createQuestion(
                QuestionFactory.MULTIPLE_CHOICE, 1, "Q", 1, List.of("a", " b ", ""), "b"));
        assertInstanceOf(TrueFalseQuestion.class, QuestionFactory.createQuestion(
                QuestionFactory.TRUE_FALSE, 2, "Q", 1, null, "TRUE"));
        assertInstanceOf(EssayQuestion.class, QuestionFactory.createQuestion(
                QuestionFactory.ESSAY, 3, "Q", 1, null, null));
        assertThrows(IllegalArgumentException.class, () -> QuestionFactory.createQuestion(
                QuestionFactory.TRUE_FALSE, 4, "Q", 1, null, "maybe"));
        assertThrows(IllegalArgumentException.class, () -> QuestionFactory.createQuestion(
                "Riddle", 5, "Q", 1, null, null));
    }
}
