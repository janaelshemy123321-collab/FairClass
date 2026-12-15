package com.mycompany.fairclass.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The features the doctor asked for: timed questions, right/wrong record, targeted questions, board. */
class LiveLectureTest {

    private final LocalDateTime t0 = LocalDateTime.of(2026, 12, 14, 10, 0, 0);
    private Course course;
    private Student mona;
    private Student omar;
    private Student sara;
    private ClassSession lecture;

    @BeforeEach
    void setUp() {
        course = new Course(100, "OOP", TestData.instructor());
        mona = TestData.student(2, "Mona");
        omar = TestData.student(3, "Omar");
        sara = TestData.student(4, "Sara");
        course.addStudent(mona);
        course.addStudent(omar);
        course.addStudent(sara);
        lecture = new ClassSession(200, course, t0);
        course.addSession(lecture);
        lecture.startSession();
    }

    @Test
    void timedQuestionClosesWhenTimeIsUp() throws Exception {
        Question q = new TrueFalseQuestion(1, "Java is OOP", 1, true);
        lecture.addQuestion(q);
        q.activateQuestion(t0, 30);

        assertEquals(30, q.getRemainingSeconds(t0));
        assertEquals(10, q.getRemainingSeconds(t0.plusSeconds(20)));
        lecture.submitAnswer(10, mona, q, "true", t0.plusSeconds(5));

        // 31 seconds later: too late
        assertThrows(IllegalStateException.class,
                () -> lecture.submitAnswer(11, omar, q, "true", t0.plusSeconds(31)));
        assertEquals(QuestionStatus.CLOSED, q.getStatus());
        assertEquals(1, q.getResponseCount());
    }

    @Test
    void closeIfExpiredOnlyClosesAfterTheTimer() {
        Question q = new TrueFalseQuestion(1, "Q", 1, true);
        lecture.addQuestion(q);
        q.activateQuestion(t0, 10);
        assertFalse(q.closeIfExpired(t0.plusSeconds(9)));
        assertEquals(1, lecture.closeExpiredQuestions(t0.plusSeconds(10)));
        assertFalse(q.isActive());
    }

    @Test
    void questionWithoutTimerStaysOpen() {
        Question q = new TrueFalseQuestion(1, "Q", 1, true);
        lecture.addQuestion(q);
        q.activateQuestion(t0, 0);
        assertFalse(q.hasTimer());
        assertFalse(q.closeIfExpired(t0.plusHours(1)));
    }

    @Test
    void recordShowsWhoWasRightWrongOrSilent() throws Exception {
        Question q = new MultipleChoiceQuestion(1, "2+2?", 2, List.of("3", "4", "5"), "4");
        lecture.addQuestion(q);
        q.activateQuestion(t0, 60);
        lecture.submitAnswer(10, mona, q, "4", t0.plusSeconds(3));
        lecture.submitAnswer(11, omar, q, "5", t0.plusSeconds(4));

        assertEquals(AnswerResult.WAITING, q.getResultFor(sara)); // still open
        q.closeQuestion();
        assertEquals(AnswerResult.CORRECT, q.getResultFor(mona));
        assertEquals(AnswerResult.WRONG, q.getResultFor(omar));
        assertEquals(AnswerResult.NOT_ANSWERED, q.getResultFor(sara));

        CourseStatistics stats = new CourseStatistics(course);
        assertEquals(1, stats.countResults(q, AnswerResult.CORRECT));
        assertEquals(1, stats.countResults(omar, AnswerResult.WRONG, lecture));
        assertEquals(2, stats.getLiveMarks(mona));
        assertEquals(0, stats.getLiveMarks(omar));
        assertEquals("4", ((AutoGradable) q).getCorrectAnswer());
    }

    @Test
    void questionCanBeSentToSomeStudentsOnly() throws Exception {
        Question q = new TrueFalseQuestion(1, "Only for Sara", 1, false);
        lecture.addQuestion(q);
        q.setTargetStudents(Set.of(sara));
        q.activateQuestion(t0, 0);

        assertTrue(q.isFor(sara));
        assertFalse(q.isFor(mona));
        assertThrows(IllegalArgumentException.class, () -> lecture.submitAnswer(10, mona, q, "false", t0));
        lecture.submitAnswer(11, sara, q, "false", t0);

        CourseStatistics stats = new CourseStatistics(course);
        assertEquals(0, stats.getAskedCount(mona));      // Mona was not asked, so it does not count against her
        assertEquals(100, stats.getParticipationRate(sara));
        assertEquals(100, stats.getSessionParticipationRate(lecture));
        assertThrows(IllegalStateException.class, () -> q.setTargetStudents(Set.of(mona)));
    }

    @Test
    void boardKeepsEveryPageOfTheLecture() {
        lecture.draw(new Stroke("#111827", 3, new float[] {0.1f, 0.1f, 0.5f, 0.5f}));
        lecture.draw(new Stroke("#ef4444", 3, new float[] {0.2f, 0.2f}));
        assertTrue(lecture.getCurrentPage().undo());
        lecture.newBoardPage(t0.plusMinutes(10));
        lecture.draw(new Stroke("#111827", 3, new float[] {0.3f, 0.3f}));

        assertEquals(2, lecture.getBoardPages().size());
        assertEquals(1, lecture.getBoardPage(1).getStrokeCount());
        assertEquals(1, lecture.getBoardPage(2).getStrokeCount());
        assertThrows(IllegalArgumentException.class, () -> new Stroke("red", 3, new float[] {0f, 0f}));
        assertThrows(IllegalArgumentException.class, () -> new Stroke("#111827", 3, new float[] {2f, 0f}));

        lecture.endSession();
        assertThrows(IllegalStateException.class,
                () -> lecture.draw(new Stroke("#111827", 3, new float[] {0.1f, 0.1f})));
    }
}
