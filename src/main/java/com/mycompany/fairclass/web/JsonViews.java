
package com.mycompany.fairclass.web;
import com.mycompany.fairclass.model.AnswerResult;
import com.mycompany.fairclass.model.AutoGradable;
import com.mycompany.fairclass.model.BoardPage;
import com.mycompany.fairclass.model.ClassSession;
import com.mycompany.fairclass.model.Course;
import com.mycompany.fairclass.model.CourseStatistics;
import com.mycompany.fairclass.model.Instructor;
import com.mycompany.fairclass.model.MultipleChoiceQuestion;
import com.mycompany.fairclass.model.Question;
import com.mycompany.fairclass.model.QuestionResponse;
import com.mycompany.fairclass.model.Quiz;
import com.mycompany.fairclass.model.Stroke;
import com.mycompany.fairclass.model.Student;
import com.mycompany.fairclass.model.TrueFalseQuestion;
import com.mycompany.fairclass.model.User;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


final class JsonViews {

    private JsonViews() {
    }

    static Map<String, Object> user(User user) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", user.getId());
        m.put("name", user.getName());
        m.put("email", user.getEmail());
        m.put("role", user.getRole());
        if (user instanceof Student) {
            m.put("regNumber", ((Student) user).getRegNumber());
        } else if (user instanceof Instructor) {
            m.put("instructorCode", ((Instructor) user).getInstructorCode());
        }
        return m;
    }

    static Map<String, Object> course(Course course) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", course.getCourseId());
        m.put("name", course.getCourseName());
        m.put("instructor", course.getInstructor().getName());
        m.put("students", course.getStudentsCount());
        m.put("sessions", course.getSessions().size());
        m.put("quizzes", course.getQuizzes().size());
        return m;
    }

    static Map<String, Object> question(Question q, int enrolled) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", q.getQuestionId());
        m.put("type", q.getQuestionType());
        m.put("text", q.getQuestionText());
        m.put("marks", q.getMarks());
        m.put("status", q.getStatus().name());
        m.put("answered", q.getResponseCount());
        m.put("enrolled", enrolled);
        if (q instanceof MultipleChoiceQuestion) {
            m.put("options", ((MultipleChoiceQuestion) q).getOptions());
        }
        return m;
    }

    static List<Map<String, Object>> questions(List<Question> questions, int enrolled) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Question q : questions) {
            list.add(question(q, enrolled));
        }
        return list;
    }

    static Map<String, Object> session(ClassSession s) {
        Map<String, Object> m = new LinkedHashMap<>();
        int enrolled = s.getCourse().getStudentsCount();
        m.put("id", s.getSessionId());
        m.put("name", s.toString());
        m.put("startTime", s.getStartTime().toString());
        m.put("status", s.getStatus().name());
        m.put("questions", questions(s.getQuestions(), enrolled));
        m.put("participation", new CourseStatistics(s.getCourse()).getSessionParticipationRate(s));
        return m;
    }

    static Map<String, Object> quiz(Quiz quiz, Student student) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", quiz.getQuizId());
        m.put("title", quiz.getTitle());
        m.put("description", quiz.getDescription());
        m.put("durationMinutes", quiz.getDurationMinutes());
        m.put("status", quiz.getStatus().name());
        m.put("remainingSeconds", quiz.getRemainingSeconds(LocalDateTime.now()));
        m.put("totalMarks", quiz.calculateTotalMarks());
        m.put("questionCount", quiz.getQuestions().size());
        if (student == null) {
            int enrolled = quiz.getCourse().getStudentsCount();
            m.put("questions", questions(quiz.getQuestions(), enrolled));
            m.put("average", new CourseStatistics(quiz.getCourse()).getQuizAverage(quiz));
        } else {
            m.put("submitted", quiz.hasStarted(student));
            m.put("score", quiz.getScore(student));
            m.put("fullyGraded", quiz.isFullyGraded(student));
        }
        return m;
    }

    static Map<String, Object> response(QuestionResponse r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getResponseId());
        m.put("student", r.getStudent().getName());
        m.put("regNumber", r.getStudent().getRegNumber());
        m.put("answer", r.getAnswer());
        m.put("submittedAt", r.getSubmittedAt().toString());
        m.put("graded", r.isGraded());
        m.put("grade", r.getGrade());
        m.put("feedback", r.getFeedback());
        m.put("marks", r.getQuestion().getMarks());
        return m;
    }

    static Map<String, Object> stats(Course course) {
        CourseStatistics stats = new CourseStatistics(course);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("classParticipation", stats.getClassParticipationRate());
        m.put("askedQuestions", stats.getAskedQuestionsCount());
        m.put("students", course.getStudentsCount());
        m.put("quizzes", course.getQuizzes().size());

        List<Map<String, Object>> students = new ArrayList<>();
        for (Student s : stats.getStudentsByParticipation()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", s.getId());
            row.put("name", s.getName());
            row.put("regNumber", s.getRegNumber());
            row.put("email", s.getEmail());
            row.put("answered", stats.getAnsweredCount(s));
            row.put("participation", stats.getParticipationRate(s));
            row.put("asked", stats.getAskedCount(s));
            row.put("correct", stats.countResults(s, AnswerResult.CORRECT));
            row.put("wrong", stats.countResults(s, AnswerResult.WRONG));
            row.put("missed", stats.countResults(s, AnswerResult.NOT_ANSWERED));
            row.put("liveMarks", stats.getLiveMarks(s));
            row.put("liveMarksPossible", stats.getLiveMarksPossible(s));
            row.put("quizTotal", stats.getTotalQuizScore(s));
            students.add(row);
        }
        m.put("studentsByParticipation", students);

        List<String> quiet = new ArrayList<>();
        for (Student s : stats.getNonParticipants()) {
            quiet.add(s.getName());
        }
        m.put("nonParticipants", quiet);

        List<Map<String, Object>> sessions = new ArrayList<>();
        for (ClassSession s : course.getSessions()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", s.toString());
            row.put("startTime", s.getStartTime().toString());
            row.put("status", s.getStatus().name());
            row.put("participation", stats.getSessionParticipationRate(s));
            sessions.add(row);
        }
        m.put("sessions", sessions);

        List<Map<String, Object>> quizzes = new ArrayList<>();
        for (Quiz q : course.getQuizzes()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("title", q.getTitle());
            row.put("status", q.getStatus().name());
            row.put("average", stats.getQuizAverage(q));
            row.put("totalMarks", q.calculateTotalMarks());
            quizzes.add(row);
        }
        m.put("quizAverages", quizzes);
        return m;
    }

    /** Timer fields shared by the instructor and student views. */
    private static void putTimer(Map<String, Object> m, Question q) {
        LocalDateTime now = LocalDateTime.now();
        m.put("hasTimer", q.hasTimer());
        m.put("remainingSeconds", q.getRemainingSeconds(now));
        m.put("totalSeconds", q.hasTimer() ? Duration.between(q.getActivatedAt(), q.getClosesAt()).toSeconds() : 0);
    }

    private static List<String> choicesOf(Question q) {
        List<String> choices = new ArrayList<>();
        if (q instanceof MultipleChoiceQuestion) {
            choices.addAll(((MultipleChoiceQuestion) q).getOptions());
        } else if (q instanceof TrueFalseQuestion) {
            choices.add("True");
            choices.add("False");
        }
        return choices;
    }

    
    static Map<String, Object> questionResults(Question q, Course course) {
        CourseStatistics stats = new CourseStatistics(course);
        int expected = 0;
        List<Map<String, Object>> people = new ArrayList<>();
        for (Student s : course.getStudents()) {
            if (!q.isFor(s)) {
                continue;
            }
            expected++;
            QuestionResponse r = q.getResponse(s);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", s.getId());
            row.put("name", s.getName());
            row.put("answer", r == null ? null : r.getAnswer());
            row.put("responseId", r == null ? null : r.getResponseId());
            row.put("result", q.getResultFor(s).name());
            row.put("grade", r == null ? 0 : r.getGrade());
            people.add(row);
        }
        Map<String, Object> m = question(q, expected);
        putTimer(m, q);
        m.put("forEveryone", q.isForEveryone());
        List<String> targets = new ArrayList<>();
        for (Student s : q.getTargetStudents()) {
            targets.add(s.getName());
        }
        m.put("targets", targets);
        if (q instanceof AutoGradable) {
            m.put("correctAnswer", ((AutoGradable) q).getCorrectAnswer());
        }
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String c : choicesOf(q)) {
            counts.put(c, 0);
        }
        for (QuestionResponse r : q.getResponses()) {
            for (String c : counts.keySet()) {
                if (c.equalsIgnoreCase(r.getAnswer().trim())) {
                    counts.merge(c, 1, Integer::sum);
                }
            }
        }
        List<Map<String, Object>> distribution = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("option", e.getKey());
            row.put("count", e.getValue());
            distribution.add(row);
        }
        m.put("distribution", distribution);
        Map<String, Object> totals = new LinkedHashMap<>();
        for (AnswerResult result : AnswerResult.values()) {
            totals.put(result.name(), stats.countResults(q, result));
        }
        m.put("totals", totals);
        m.put("people", people);
        return m;
    }

    /** Student view of a question waiting for an answer (never includes the right answer). */
    static Map<String, Object> liveQuestion(Question q, Course course) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", q.getQuestionId());
        m.put("type", q.getQuestionType());
        m.put("text", q.getQuestionText());
        m.put("marks", q.getMarks());
        m.put("options", choicesOf(q));
        m.put("onlyForSome", !q.isForEveryone());
        putTimer(m, q);
        return m;
    }

    /** Student view of a question they answered or missed. The right answer shows after it closes. */
    static Map<String, Object> myResult(Question q, Student student) {
        QuestionResponse r = q.getResponse(student);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", q.getQuestionId());
        m.put("type", q.getQuestionType());
        m.put("text", q.getQuestionText());
        m.put("marks", q.getMarks());
        m.put("status", q.getStatus().name());
        m.put("myAnswer", r == null ? null : r.getAnswer());
        m.put("grade", r == null ? 0 : r.getGrade());
        boolean closed = !q.isActive();
        m.put("result", closed ? q.getResultFor(student).name() : "WAITING");
        if (closed && q instanceof AutoGradable) {
            m.put("correctAnswer", ((AutoGradable) q).getCorrectAnswer());
        }
        return m;
    }

    static List<Map<String, Object>> strokes(List<Stroke> strokes) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Stroke st : strokes) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("color", st.getColor());
            m.put("width", st.getWidth());
            m.put("points", st.getPoints());
            list.add(m);
        }
        return list;
    }

    /** Everything that happened in one lecture: board pages, questions, results per student. */
    static Map<String, Object> lectureRecord(ClassSession session) {
        Course course = session.getCourse();
        CourseStatistics stats = new CourseStatistics(course);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", session.getSessionId());
        m.put("name", session.toString());
        m.put("course", course.getCourseName());
        m.put("instructor", course.getInstructor().getName());
        m.put("startTime", session.getStartTime().toString());
        m.put("status", session.getStatus().name());
        m.put("participation", stats.getSessionParticipationRate(session));
        List<Map<String, Object>> questions = new ArrayList<>();
        for (Question q : session.getAskedQuestions()) {
            Map<String, Object> qm = questionResults(q, course);
            qm.put("askedAt", q.getActivatedAt() == null ? null : q.getActivatedAt().toString());
            questions.add(qm);
        }
        m.put("questions", questions);
        List<Map<String, Object>> pages = new ArrayList<>();
        for (BoardPage page : session.getBoardPages()) {
            Map<String, Object> pm = new LinkedHashMap<>();
            pm.put("page", page.getPageNumber());
            pm.put("createdAt", page.getCreatedAt().toString());
            pm.put("strokes", strokes(page.getStrokes()));
            pages.add(pm);
        }
        m.put("board", pages);
        List<Map<String, Object>> students = new ArrayList<>();
        for (Student s : course.getStudents()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", s.getId());
            row.put("name", s.getName());
            row.put("regNumber", s.getRegNumber());
            row.put("correct", stats.countResults(s, AnswerResult.CORRECT, session));
            row.put("wrong", stats.countResults(s, AnswerResult.WRONG, session));
            row.put("partial", stats.countResults(s, AnswerResult.PARTIAL, session));
            row.put("pending", stats.countResults(s, AnswerResult.PENDING, session));
            row.put("missed", stats.countResults(s, AnswerResult.NOT_ANSWERED, session));
            double marks = 0;
            double possible = 0;
            for (Question q : session.getAskedQuestions()) {
                if (q.isFor(s)) {
                    possible += q.getMarks();
                    QuestionResponse r = q.getResponse(s);
                    if (r != null && r.isGraded()) {
                        marks += r.getGrade();
                    }
                }
            }
            row.put("marks", marks);
            row.put("possible", possible);
            students.add(row);
        }
        m.put("students", students);
        return m;
    }
}
