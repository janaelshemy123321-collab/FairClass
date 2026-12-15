
package com.mycompany.fairclass.web;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mycompany.fairclass.app.QuizTimer;
import com.mycompany.fairclass.exception.QuizClosedException;
import com.mycompany.fairclass.model.BoardPage;
import com.mycompany.fairclass.model.ClassSession;
import com.mycompany.fairclass.model.Course;
import com.mycompany.fairclass.model.CourseStatistics;
import com.mycompany.fairclass.model.Instructor;
import com.mycompany.fairclass.model.Question;
import com.mycompany.fairclass.model.QuestionFactory;
import com.mycompany.fairclass.model.QuestionResponse;
import com.mycompany.fairclass.model.Quiz;
import com.mycompany.fairclass.model.QuizStatus;
import com.mycompany.fairclass.model.Stroke;
import com.mycompany.fairclass.model.Student;
import com.mycompany.fairclass.model.User;
import com.mycompany.fairclass.persistence.CsvExporter;
import com.mycompany.fairclass.persistence.DataStore;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;


class FairClassApi {

    private final DataStore store;
    private final QuizTimer quizTimer;
    private final ApiHandler api;

    FairClassApi(DataStore store, QuizTimer quizTimer) {
        this.store = store;
        this.quizTimer = quizTimer;
        this.api = new ApiHandler(store);
        registerAccountRoutes();
        registerSessionRoutes();
        registerQuizRoutes();
        registerStudentManagementRoutes();
        registerStudentRoutes();
        registerLectureRoomRoutes();
    }

    ApiHandler handler() {
        return api;
    }

    // =====================================================================
    // Login and courses
    // =====================================================================
    private void registerAccountRoutes() {
        api.publicPost("/api/login", req -> {
            User user = store.login(req.text("email"), req.text("password"));
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("token", api.createToken(user));
            result.put("user", JsonViews.user(user));
            return result;
        });

        api.post("/api/logout", req -> {
            api.removeToken(req.token());
            return null;
        });

        api.get("/api/me", req -> JsonViews.user(req.user()));

        api.post("/api/me/password", req -> {
            req.user().changePassword(req.text("oldPassword"), req.text("newPassword"));
            return null;
        });

        api.get("/api/courses", req -> {
            List<Course> courses = (req.user() instanceof Instructor)
                    ? store.getCoursesOf((Instructor) req.user())
                    : store.getCoursesOf((Student) req.user());
            List<Map<String, Object>> list = new ArrayList<>();
            for (Course c : courses) {
                list.add(JsonViews.course(c));
            }
            return list;
        });

        api.get("/api/courses/{id}/stats", req -> JsonViews.stats(instructorCourse(req)));

        api.get("/api/courses/{id}/participation.csv", req -> {
            Course course = instructorCourse(req);
            return new CsvFile(safeName(course.getCourseName()) + "_participation.csv",
                    CsvExporter.participationAsText(course));
        });
    }

    // =====================================================================
    // Instructor: lectures and live questions
    // =====================================================================
    private void registerSessionRoutes() {
        api.get("/api/courses/{id}/sessions", req -> {
            List<Map<String, Object>> list = new ArrayList<>();
            for (ClassSession s : instructorCourse(req).getSessions()) {
                list.add(JsonViews.session(s));
            }
            return list;
        });

        api.post("/api/courses/{id}/sessions", req -> {
            Course course = instructorCourse(req);
            ClassSession session = new ClassSession(store.nextId(), course, LocalDateTime.now());
            course.addSession(session);
            return JsonViews.session(session);
        });

        api.post("/api/sessions/{id}/start", req -> {
            ClassSession session = instructorSession(req);
            session.startSession();
            return JsonViews.session(session);
        });

        api.post("/api/sessions/{id}/end", req -> {
            ClassSession session = instructorSession(req);
            session.endSession();
            return JsonViews.session(session);
        });

        api.post("/api/sessions/{id}/questions", req -> {
            ClassSession session = instructorSession(req);
            Question question = createQuestion(req);
            session.addQuestion(question);
            return JsonViews.session(session);
        });

        api.post("/api/questions/{id}/activate", req -> {
            Question question = instructorQuestion(req);
            ClassSession session = sessionOf(question);
            if (session != null && !session.isActive()) {
                throw new IllegalStateException("Start the lecture first");
            }
            ask(question, req);
            return null;
        });

        api.post("/api/questions/{id}/close", req -> {
            instructorQuestion(req).closeQuestion();
            return null;
        });

        api.get("/api/questions/{id}/responses", req -> {
            Question question = instructorQuestion(req);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("question", JsonViews.question(question, courseOf(question).getStudentsCount()));
            List<Map<String, Object>> responses = new ArrayList<>();
            for (QuestionResponse r : question.getResponses()) {
                responses.add(JsonViews.response(r));
            }
            result.put("responses", responses);
            return result;
        });

        api.post("/api/responses/{id}/grade", req -> {
            QuestionResponse response = findResponse(req.id());
            requireInstructorOf(req, courseOf(response.getQuestion()));
            response.gradeAnswer(req.number("grade"), req.text("feedback"));
            return JsonViews.response(response);
        });
    }

    // =====================================================================
    // Quizzes (instructor and student)
    // =====================================================================
    private void registerQuizRoutes() {
        api.get("/api/courses/{id}/quizzes", req -> {
            Course course = findCourse(req.id());
            List<Map<String, Object>> list = new ArrayList<>();
            if (req.user() instanceof Instructor) {
                requireInstructorOf(req, course);
                for (Quiz q : course.getQuizzes()) {
                    q.closeIfExpired(LocalDateTime.now());
                    list.add(JsonViews.quiz(q, null));
                }
            } else {
                Student student = requireStudentIn(req, course);
                for (Quiz q : course.getQuizzes()) {
                    q.closeIfExpired(LocalDateTime.now());
                    if (q.getStatus() != QuizStatus.DRAFT) {
                        list.add(JsonViews.quiz(q, student));
                    }
                }
            }
            return list;
        });

        api.post("/api/courses/{id}/quizzes", req -> {
            Course course = instructorCourse(req);
            Quiz quiz = new Quiz(store.nextId(), course, req.text("title"), req.text("description"),
                    (int) req.number("durationMinutes"));
            course.addQuiz(quiz);
            return JsonViews.quiz(quiz, null);
        });

        api.post("/api/quizzes/{id}/questions", req -> {
            Quiz quiz = instructorQuiz(req);
            quiz.addQuestion(createQuestion(req));
            return JsonViews.quiz(quiz, null);
        });

        api.post("/api/quizzes/{id}/publish", req -> {
            Quiz quiz = instructorQuiz(req);
            quiz.publishQuiz(LocalDateTime.now());
            quizTimer.schedule(quiz);
            return JsonViews.quiz(quiz, null);
        });

        api.post("/api/quizzes/{id}/close", req -> {
            Quiz quiz = instructorQuiz(req);
            quiz.closeQuiz();
            return JsonViews.quiz(quiz, null);
        });

        api.get("/api/quizzes/{id}/grades.csv", req -> {
            Quiz quiz = instructorQuiz(req);
            return new CsvFile(safeName(quiz.getTitle()) + "_grades.csv", CsvExporter.quizGradesAsText(quiz));
        });

        // ----- student side -----
        api.get("/api/quizzes/{id}/take", req -> {
            Quiz quiz = findQuiz(req.id());
            Student student = requireStudentIn(req, quiz.getCourse());
            quiz.closeIfExpired(LocalDateTime.now());
            if (quiz.getStatus() != QuizStatus.PUBLISHED) {
                throw new QuizClosedException("This quiz is not open");
            }
            if (quiz.hasStarted(student)) {
                throw new ApiException(409, "You already submitted this quiz");
            }
            Map<String, Object> result = JsonViews.quiz(quiz, student);
            result.put("questions", JsonViews.questions(quiz.getQuestions(), 0));
            return result;
        });

        api.post("/api/quizzes/{id}/submit", req -> {
            Quiz quiz = findQuiz(req.id());
            Student student = requireStudentIn(req, quiz.getCourse());
            JsonObject answers = req.body().getAsJsonObject("answers");
            int submitted = 0;
            if (answers != null) {
                for (Question question : quiz.getQuestions()) {
                    JsonElement answer = answers.get(String.valueOf(question.getQuestionId()));
                    if (answer == null || answer.isJsonNull() || answer.getAsString().isBlank()) {
                        continue;
                    }
                    quiz.submitAnswer(store.nextId(), student, question, answer.getAsString(), LocalDateTime.now());
                    submitted++;
                }
            }
            Map<String, Object> result = JsonViews.quiz(quiz, student);
            result.put("submittedAnswers", submitted);
            return result;
        });
    }


    
    private void registerStudentManagementRoutes() {
        api.post("/api/courses/{id}/students", req -> {
            Course course = instructorCourse(req);
            Student student = new Student(store.nextId(), req.text("name"), req.text("email"),
                    req.text("password"), req.text("regNumber"));
            store.addUser(student);
            course.addStudent(student);
            return JsonViews.user(student);
        });

        api.get("/api/courses/{id}/available-students", req -> {
            Course course = instructorCourse(req);
            List<Map<String, Object>> list = new ArrayList<>();
            for (Student s : store.getAllStudents()) {
                if (!course.isEnrolled(s)) {
                    list.add(JsonViews.user(s));
                }
            }
            return list;
        });

        api.post("/api/courses/{id}/enroll", req -> {
            instructorCourse(req).addStudent(findStudent((int) req.number("studentId")));
            return null;
        });

        api.post("/api/courses/{id}/unenroll", req -> {
            instructorCourse(req).removeStudent(findStudent((int) req.number("studentId")));
            return null;
        });
    }

    // =====================================================================
    // Student: live questions and results
    // =====================================================================
    private void registerStudentRoutes() {
        api.get("/api/courses/{id}/live", req -> {
            Course course = findCourse(req.id());
            Student student = requireStudentIn(req, course);
            boolean lectureRunning = false;
            List<Map<String, Object>> open = new ArrayList<>();
            for (ClassSession session : course.getSessions()) {
                if (!session.isActive()) {
                    continue;
                }
                lectureRunning = true;
                for (Question q : session.getQuestions()) {
                    if (q.isActive() && !q.hasAnswered(student)) {
                        Map<String, Object> m = JsonViews.question(q, course.getStudentsCount());
                        m.put("sessionId", session.getSessionId());
                        m.put("session", session.toString());
                        open.add(m);
                    }
                }
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("lectureRunning", lectureRunning);
            result.put("questions", open);
            return result;
        });

        api.post("/api/questions/{id}/answer", req -> {
            Question question = findQuestion(req.id());
            ClassSession session = sessionOf(question);
            if (session == null) {
                throw new ApiException(400, "Quiz questions are answered from the quiz page");
            }
            Student student = requireStudentIn(req, session.getCourse());
            QuestionResponse response = session.submitAnswer(store.nextId(), student, question, req.text("answer"));
            return JsonViews.response(response);
        });

        api.get("/api/courses/{id}/my-results", req -> {
            Course course = findCourse(req.id());
            Student student = requireStudentIn(req, course);
            CourseStatistics stats = new CourseStatistics(course);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("participation", stats.getParticipationRate(student));
            result.put("classParticipation", stats.getClassParticipationRate());
            result.put("answered", stats.getAnsweredCount(student));
            result.put("asked", stats.getAskedQuestionsCount());
            result.put("quizTotal", stats.getTotalQuizScore(student));
            List<Map<String, Object>> answers = new ArrayList<>();
            for (ClassSession s : course.getSessions()) {
                addAnswers(answers, s.toString(), s.getQuestions(), student);
            }
            for (Quiz q : course.getQuizzes()) {
                addAnswers(answers, q.getTitle(), q.getQuestions(), student);
            }
            result.put("answers", answers);
            return result;
        });
    }

    // =====================================================================
    // Lecture room: quick timed questions, results, whiteboard, lecture record
    // =====================================================================
    private void registerLectureRoomRoutes() {
        // instructor writes a question and sends it at once (with a timer and to everyone or some students)
        api.post("/api/sessions/{id}/ask", req -> {
            ClassSession session = instructorSession(req);
            if (!session.isActive()) {
                throw new IllegalStateException("Start the lecture first");
            }
            Question question = createQuestion(req);
            session.addQuestion(question);
            ask(question, req);
            return JsonViews.questionResults(question, session.getCourse());
        });

        // instructor: everything about the running lecture
        api.get("/api/sessions/{id}/room", req -> {
            ClassSession session = instructorSession(req);
            session.closeExpiredQuestions(LocalDateTime.now());
            Map<String, Object> result = JsonViews.session(session);
            List<Map<String, Object>> asked = new ArrayList<>();
            for (Question q : session.getAskedQuestions()) {
                asked.add(JsonViews.questionResults(q, session.getCourse()));
            }
            result.put("asked", asked);
            result.put("boardPages", session.getBoardPages().size());
            result.put("students", studentsOf(session.getCourse()));
            return result;
        });

        // student: the running lecture, the question waiting for me and my results so far
        api.get("/api/courses/{id}/room", req -> {
            Course course = findCourse(req.id());
            Student student = requireStudentIn(req, course);
            ClassSession running = null;
            for (ClassSession s : course.getSessions()) {
                if (s.isActive()) {
                    running = s;
                }
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("lectureRunning", running != null);
            if (running == null) {
                return result;
            }
            running.closeExpiredQuestions(LocalDateTime.now());
            result.put("sessionId", running.getSessionId());
            result.put("session", running.toString());
            result.put("boardPages", running.getBoardPages().size());
            List<Map<String, Object>> open = new ArrayList<>();
            List<Map<String, Object>> mine = new ArrayList<>();
            for (Question q : running.getAskedQuestions()) {
                if (!q.isFor(student)) {
                    continue;
                }
                if (q.isActive() && !q.hasAnswered(student)) {
                    open.add(JsonViews.liveQuestion(q, course));
                } else {
                    mine.add(JsonViews.myResult(q, student));
                }
            }
            result.put("open", open);
            result.put("myResults", mine);
            return result;
        });

        // ----- whiteboard -----
        api.get("/api/sessions/{id}/board/{id}/from/{id}", req -> {
            ClassSession session = boardSession(req, false);
            BoardPage page = session.getBoardPage(req.id(2));
            List<Stroke> strokes = page.getStrokes();
            int from = Math.min(req.id(3), strokes.size());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("pages", session.getBoardPages().size());
            result.put("page", page.getPageNumber());
            result.put("total", strokes.size());
            result.put("strokes", JsonViews.strokes(strokes.subList(from, strokes.size())));
            return result;
        });

        api.post("/api/sessions/{id}/board/stroke", req -> {
            ClassSession session = boardSession(req, true);
            JsonArray array = req.body().getAsJsonArray("points");
            if (array == null || array.size() > 4000) {
                throw new IllegalArgumentException("A stroke needs between 1 and 2000 points");
            }
            float[] points = new float[array.size()];
            for (int i = 0; i < points.length; i++) {
                points[i] = array.get(i).getAsFloat();
            }
            session.draw(new Stroke(req.text("color"), req.number("width"), points));
            return Map.of("total", session.getCurrentPage().getStrokeCount());
        });

        api.post("/api/sessions/{id}/board/undo", req -> {
            boardSession(req, true).getCurrentPage().undo();
            return null;
        });

        api.post("/api/sessions/{id}/board/clear", req -> {
            ClassSession session = boardSession(req, true);
            if (!session.isActive()) {
                throw new IllegalStateException("Start the lecture to use the board");
            }
            session.getCurrentPage().clear();
            return null;
        });

        api.post("/api/sessions/{id}/board/page", req -> {
            BoardPage page = boardSession(req, true).newBoardPage(LocalDateTime.now());
            return Map.of("page", page.getPageNumber());
        });

        // ----- lecture record (for grades and for the PDF) -----
        api.get("/api/sessions/{id}/record", req -> {
            ClassSession session = instructorSession(req);
            session.closeExpiredQuestions(LocalDateTime.now());
            return JsonViews.lectureRecord(session);
        });

        api.get("/api/sessions/{id}/record.csv", req -> {
            ClassSession session = instructorSession(req);
            return new CsvFile(safeName(session.getCourse().getCourseName()) + "_" + session + "_record.csv"
                    .replace(' ', '_'), CsvExporter.lectureRecordAsText(session));
        });
    }

    /** Sends a question: optional timer in seconds, optional list of student ids. */
    private void ask(Question question, Request req) {
        JsonArray ids = req.body().getAsJsonArray("studentIds");
        if (ids != null && !ids.isEmpty()) {
            Set<Student> targets = new LinkedHashSet<>();
            for (JsonElement e : ids) {
                targets.add(findStudent(e.getAsInt()));
            }
            question.setTargetStudents(targets);
        }
        int seconds = req.text("seconds") == null ? 0 : (int) req.number("seconds");
        question.activateQuestion(LocalDateTime.now(), seconds);
        if (question.hasTimer()) {
            quizTimer.schedule(question);
        }
    }

    /** The lecture of a board request; drawing is for the instructor, watching for enrolled students too. */
    private ClassSession boardSession(Request req, boolean draw) {
        ClassSession session = findSession(req.id());
        if (draw || req.user() instanceof Instructor) {
            requireInstructorOf(req, session.getCourse());
        } else {
            requireStudentIn(req, session.getCourse());
        }
        return session;
    }

    private static List<Map<String, Object>> studentsOf(Course course) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Student s : course.getStudents()) {
            list.add(JsonViews.user(s));
        }
        return list;
    }

    private void addAnswers(List<Map<String, Object>> list, String where, List<Question> questions, Student s) {
        for (Question q : questions) {
            QuestionResponse r = q.getResponse(s);
            if (r != null) {
                Map<String, Object> m = JsonViews.response(r);
                m.put("where", where);
                m.put("question", q.getQuestionText());
                m.put("type", q.getQuestionType());
                list.add(m);
            }
        }
    }

    // =====================================================================
    // Finding objects by id and checking who may use them
    // =====================================================================
    private Question createQuestion(Request req) {
        List<String> options = new ArrayList<>();
        JsonArray array = req.body().getAsJsonArray("options");
        if (array != null) {
            for (JsonElement e : array) {
                options.add(e.getAsString());
            }
        }
        return QuestionFactory.createQuestion(req.text("type"), store.nextId(), req.text("text"),
                req.number("marks"), options, req.text("correctAnswer"));
    }

    private Course findCourse(int id) {
        for (Course c : store.getAllCourses()) {
            if (c.getCourseId() == id) {
                return c;
            }
        }
        throw ApiException.notFound("Course");
    }

    private Student findStudent(int id) {
        User user = store.findUserById(id);
        if (!(user instanceof Student)) {
            throw ApiException.notFound("Student");
        }
        return (Student) user;
    }

    private ClassSession findSession(int id) {
        for (Course c : store.getAllCourses()) {
            for (ClassSession s : c.getSessions()) {
                if (s.getSessionId() == id) {
                    return s;
                }
            }
        }
        throw ApiException.notFound("Lecture");
    }

    private Quiz findQuiz(int id) {
        for (Course c : store.getAllCourses()) {
            for (Quiz q : c.getQuizzes()) {
                if (q.getQuizId() == id) {
                    return q;
                }
            }
        }
        throw ApiException.notFound("Quiz");
    }

    private Question findQuestion(int id) {
        for (Course c : store.getAllCourses()) {
            for (Question q : allQuestions(c)) {
                if (q.getQuestionId() == id) {
                    return q;
                }
            }
        }
        throw ApiException.notFound("Question");
    }

    private QuestionResponse findResponse(int id) {
        for (Course c : store.getAllCourses()) {
            for (Question q : allQuestions(c)) {
                for (QuestionResponse r : q.getResponses()) {
                    if (r.getResponseId() == id) {
                        return r;
                    }
                }
            }
        }
        throw ApiException.notFound("Answer");
    }

    private static List<Question> allQuestions(Course c) {
        List<Question> all = new ArrayList<>();
        for (ClassSession s : c.getSessions()) {
            all.addAll(s.getQuestions());
        }
        for (Quiz q : c.getQuizzes()) {
            all.addAll(q.getQuestions());
        }
        return all;
    }

    /** The lecture a question belongs to, or null if it is a quiz question. */
    private ClassSession sessionOf(Question question) {
        for (Course c : store.getAllCourses()) {
            for (ClassSession s : c.getSessions()) {
                if (s.getQuestions().contains(question)) {
                    return s;
                }
            }
        }
        return null;
    }

    private Course courseOf(Question question) {
        for (Course c : store.getAllCourses()) {
            if (allQuestions(c).contains(question)) {
                return c;
            }
        }
        throw ApiException.notFound("Course");
    }

    private void requireInstructorOf(Request req, Course course) {
        if (!(req.user() instanceof Instructor) || !course.getInstructor().equals(req.user())) {
            throw ApiException.forbidden();
        }
    }

    private Student requireStudentIn(Request req, Course course) {
        if (!(req.user() instanceof Student) || !course.isEnrolled((Student) req.user())) {
            throw ApiException.forbidden();
        }
        return (Student) req.user();
    }

    private Course instructorCourse(Request req) {
        Course course = findCourse(req.id());
        requireInstructorOf(req, course);
        return course;
    }

    private ClassSession instructorSession(Request req) {
        ClassSession session = findSession(req.id());
        requireInstructorOf(req, session.getCourse());
        return session;
    }

    private Quiz instructorQuiz(Request req) {
        Quiz quiz = findQuiz(req.id());
        requireInstructorOf(req, quiz.getCourse());
        return quiz;
    }

    private Question instructorQuestion(Request req) {
        Question question = findQuestion(req.id());
        requireInstructorOf(req, courseOf(question));
        return question;
    }

    private static String safeName(String name) {
        return name.replaceAll("[^A-Za-z0-9]+", "_");
    }
}