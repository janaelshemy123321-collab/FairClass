package com.mycompany.fairclass.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mycompany.fairclass.exception.DuplicateResponseException;
import org.junit.jupiter.api.Test;

class QuestionTest {

    @Test
    void studentCanAnswerOnlyOnce() throws DuplicateResponseException {
        Student mona = TestData.student(2, "Mona");
        Question q = new EssayQuestion(10, "Explain encapsulation", 3);
        q.activateQuestion();

        q.addResponse(new QuestionResponse(1, mona, q, "first answer"));

        assertThrows(DuplicateResponseException.class,
                () -> q.addResponse(new QuestionResponse(2, mona, q, "second answer")));
        assertEquals(1, q.getResponseCount());
        assertTrue(q.hasAnswered(mona));
    }

    @Test
    void cannotAnswerQuestionThatIsNotActive() {
        Student mona = TestData.student(2, "Mona");
        Question q = new EssayQuestion(10, "Explain encapsulation", 3);
        assertThrows(IllegalStateException.class,
                () -> q.addResponse(new QuestionResponse(1, mona, q, "answer")));
    }

    @Test
    void responseMustBelongToTheSameQuestion() {
        Student mona = TestData.student(2, "Mona");
        Question q1 = new EssayQuestion(10, "Q1", 1);
        Question q2 = new EssayQuestion(11, "Q2", 1);
        q1.activateQuestion();
        assertThrows(IllegalArgumentException.class,
                () -> q1.addResponse(new QuestionResponse(1, mona, q2, "answer")));
    }

    @Test
    void lifecycleMustGoInOrder() {
        Question q = new EssayQuestion(10, "Q", 1);
        assertThrows(IllegalStateException.class, q::closeQuestion);
        q.activateQuestion();
        q.closeQuestion();
        assertEquals(QuestionStatus.CLOSED, q.getStatus());
        assertThrows(IllegalStateException.class, q::activateQuestion);
    }

    @Test
    void invalidQuestionsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new EssayQuestion(1, "  ", 1));
        assertThrows(IllegalArgumentException.class, () -> new EssayQuestion(1, "Q", 0));
    }
}
