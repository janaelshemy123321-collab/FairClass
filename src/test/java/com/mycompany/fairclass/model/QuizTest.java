package com.mycompany.fairclass.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mycompany.fairclass.exception.DuplicateResponseException;
import com.mycompany.fairclass.exception.QuizClosedException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class QuizTest {

    private final LocalDateTime start = LocalDateTime.of(2026, 12, 14, 10, 0);
    private Course course;
    private Quiz quiz;
    private Student mona;
    private Question mcq;
    private Question essay;

    @BeforeEach
    void setUp() {
        course = new Course(100, "OOP", TestData.instructor());
        mona = TestData.student(2, "Mona");
        course.addStudent(mona);
        quiz = new Quiz(400, course, "Quiz 1", "", 10);
        mcq = new MultipleChoiceQuestion(1, "Pick b", 2, List.of("a", "b"), "b");
        essay = new EssayQuestion(2, "Explain", 3);
        quiz.addQuestion(mcq);
        quiz.addQuestion(essay);
    }

    @Test
    void totalMarksIsTheSumOfQuestionMarks() {
        assertEquals(5, quiz.calculateTotalMarks());
    }

    @Test
    void emptyQuizCannotBePublished() {
        Quiz empty = new Quiz(401, course, "Empty", "", 5);
        assertThrows(IllegalStateException.class, () -> empty.publishQuiz(start));
    }

    @Test
    void publishingOpensQuestionsAndStartsTheClock() {
        quiz.publishQuiz(start);
        assertEquals(QuizStatus.PUBLISHED, quiz.getStatus());
        assertTrue(mcq.isActive());
        assertEquals(10 * 60, quiz.getRemainingSeconds(start));
    }

    @Test
    void quizClosesWhenTimeIsOver() {
        quiz.publishQuiz(start);
        assertFalse(quiz.closeIfExpired(start.plusMinutes(9)));
        assertTrue(quiz.closeIfExpired(start.plusMinutes(10)));
        assertEquals(QuizStatus.CLOSED, quiz.getStatus());
        assertFalse(mcq.isActive());
    }

    @Test
    void lateAnswerIsRejected() {
        quiz.publishQuiz(start);
        assertThrows(QuizClosedException.class,
                () -> quiz.submitAnswer(1, mona, mcq, "b", start.plusMinutes(11)));
        assertEquals(QuizStatus.CLOSED, quiz.getStatus());
    }

    @Test
    void scoreAddsGradedAnswers() throws Exception {
        quiz.publishQuiz(start);
        quiz.submitAnswer(1, mona, mcq, "b", start.plusMinutes(1));
        QuestionResponse essayAnswer = quiz.submitAnswer(2, mona, essay, "Because", start.plusMinutes(2));
        assertEquals(2, quiz.getScore(mona));
        assertFalse(quiz.isFullyGraded(mona));
        essayAnswer.gradeAnswer(2.5, "ok");
        assertEquals(4.5, quiz.getScore(mona));
        assertTrue(quiz.isFullyGraded(mona));
    }

    @Test
    void cannotAddQuestionsAfterPublishing() {
        quiz.publishQuiz(start);
        assertThrows(IllegalStateException.class, () -> quiz.addQuestion(new EssayQuestion(3, "Late", 1)));
    }

    @Test
    void sameQuizQuestionCannotBeAnsweredTwice() throws Exception {
        quiz.publishQuiz(start);
        quiz.submitAnswer(1, mona, mcq, "a", start.plusMinutes(1));
        assertThrows(DuplicateResponseException.class,
                () -> quiz.submitAnswer(2, mona, mcq, "b", start.plusMinutes(2)));
    }
}
