package com.mycompany.fairclass.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mycompany.fairclass.exception.InvalidGradeException;
import java.util.List;
import org.junit.jupiter.api.Test;

class GradingTest {

    private final Student mona = TestData.student(2, "Mona");

    @Test
    void multipleChoiceIsGradedAutomatically() {
        Question q = new MultipleChoiceQuestion(1, "Inheritance keyword?", 2,
                List.of("implements", "extends"), "extends");
        QuestionResponse right = new QuestionResponse(1, mona, q, " EXTENDS ");
        QuestionResponse wrong = new QuestionResponse(2, mona, q, "implements");

        assertTrue(right.autoGrade());
        assertEquals(2, right.getGrade());
        assertTrue(wrong.autoGrade());
        assertEquals(0, wrong.getGrade());
    }

    @Test
    void trueFalseIsGradedAutomatically() {
        Question q = new TrueFalseQuestion(1, "Java is OOP", 1, true);
        QuestionResponse r = new QuestionResponse(1, mona, q, "True");
        r.autoGrade();
        assertEquals(1, r.getGrade());
        assertTrue(r.isGraded());
    }

    @Test
    void essayIsNotAutoGraded() {
        Question q = new EssayQuestion(1, "Explain", 5);
        QuestionResponse r = new QuestionResponse(1, mona, q, "Because...");
        assertFalse(r.autoGrade());
        assertFalse(r.isGraded());
    }

    @Test
    void manualGradeMustBeBetweenZeroAndMarks() throws InvalidGradeException {
        Question q = new EssayQuestion(1, "Explain", 5);
        QuestionResponse r = new QuestionResponse(1, mona, q, "Because...");
        assertThrows(InvalidGradeException.class, () -> r.gradeAnswer(6, "too much"));
        assertThrows(InvalidGradeException.class, () -> r.gradeAnswer(-1, "negative"));
        r.gradeAnswer(4.5, "Good");
        assertEquals(4.5, r.getGrade());
        assertEquals("Good", r.getFeedback());
    }

    @Test
    void multipleChoiceNeedsValidOptions() {
        assertThrows(IllegalArgumentException.class, () -> new MultipleChoiceQuestion(1, "Q", 1,
                List.of("only one"), "only one"));
        assertThrows(IllegalArgumentException.class, () -> new MultipleChoiceQuestion(1, "Q", 1,
                List.of("a", "b"), "c"));
    }

    @Test
    void emptyAnswerIsRejected() {
        Question q = new EssayQuestion(1, "Explain", 5);
        assertThrows(IllegalArgumentException.class, () -> new QuestionResponse(1, mona, q, "   "));
    }
}
