package com.mycompany.fairclass.model;
import com.mycompany.fairclass.exception.DuplicateResponseException;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ClassSession implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int sessionId;
    private final Course course;
    private final LocalDateTime startTime;
    private SessionStatus status;
    private final List<Question> questions = new ArrayList<>();
    private final List<BoardPage> boardPages = new ArrayList<>();

    public ClassSession(int sessionId, Course course, LocalDateTime startTime) {
       if (course == null) {
            throw new IllegalArgumentException("Session must belong to a course");
        }
        if (startTime == null) {
            throw new IllegalArgumentException("Start time cannot be null");
        }

        this.sessionId = sessionId;
        this.course = course;
        this.startTime = startTime;
        status = SessionStatus.SCHEDULED;
        boardPages.add(new BoardPage(1, startTime));
    }

    public int getSessionId() {
        return sessionId;
    }

    public Course getCourse() {
        return course;
    }

    public LocalDateTime getStartTime() {
        return startTime;
    }                                                                                        

    public SessionStatus getStatus() {
        return status;
    }

    public boolean isActive() {
        return status == SessionStatus.ACTIVE;
    }

    public List<Question> getQuestions() {
        return new ArrayList<>(questions);
    }

    public List<BoardPage> getBoardPages() {
        return new ArrayList<>(boardPages);
    }

    public int getQuestionCount() {
        return questions.size();
    }

    public void startSession() {
      if (status != SessionStatus.SCHEDULED) {
            throw new IllegalStateException("Only a SCHEDULED session can be started");
        }
        status = SessionStatus.ACTIVE;
    }

    public void endSession() {
       if (status != SessionStatus.ACTIVE) {
            throw new IllegalStateException("Only an ACTIVE session can be ended");
        }

        for (Question q : questions) {
            if (q.isActive()) {
                q.closeQuestion();
            }
        }
        status = SessionStatus.COMPLETED;
    }

    public void addQuestion(Question question) {
      if (question == null) {
            throw new IllegalArgumentException("Question cannot be null");
        }
       if (status == SessionStatus.COMPLETED) {
            throw new IllegalStateException("Cannot add questions to a completed session");
        }
       if (!questions.contains(question)) {
            questions.add(question);
        }
    }

    public QuestionResponse submitAnswer(int responseId, Student student, Question question, String answer)
            throws DuplicateResponseException {
        return submitAnswer(responseId, student, question, answer, LocalDateTime.now());
    }

    public QuestionResponse submitAnswer(int responseId, Student student, Question question, String answer,
                                         LocalDateTime now) throws DuplicateResponseException {
       if (!isActive()) {
            throw new IllegalStateException("This session is not active");
        }
      if (!course.isEnrolled(student)) {
            throw new IllegalArgumentException("Student is not enrolled in this course");
        }
       if (!questions.contains(question)) {
            throw new IllegalArgumentException("This question is not part of this session");
        }
       if (question.closeIfExpired(now) || !question.isActive()) {
            throw new IllegalStateException("Time is up for this question");
        }

        QuestionResponse response = new QuestionResponse(responseId, student, question, answer, now);
        question.addResponse(response);
        response.autoGrade();
        return response;
    }

    public List<Question> getAskedQuestions() {
        List<Question> asked = new ArrayList<>();
        for (Question q : questions) {
            if (q.getStatus() != QuestionStatus.DRAFT) {
                asked.add(q);
            }
        }
        asked.sort(Comparator.comparing(Question::getActivatedAt,Comparator.nullsLast(Comparator.naturalOrder())));
        return asked;
    }

    public int closeExpiredQuestions(LocalDateTime now) {
        int count = 0;
        for (Question q : questions) {
            if (q.closeIfExpired(now)) {
                count++;
            }
        }
        return count;
    }

    public BoardPage getCurrentPage() {
        return boardPages.get(boardPages.size() - 1);
    }

    public BoardPage getBoardPage(int pageNumber) {
        if (pageNumber < 1 || pageNumber > boardPages.size()) {
            throw new IllegalArgumentException("No board page " + pageNumber);
        }
        return boardPages.get(pageNumber - 1);
    }

    public void draw(Stroke stroke) {
        checkBoardAvailable();
        getCurrentPage().addStroke(stroke);
    }

    public BoardPage newBoardPage(LocalDateTime now) {
        checkBoardAvailable();
        BoardPage page = new BoardPage(boardPages.size() + 1, now);
        boardPages.add(page);
        return page;
    }

    private void checkBoardAvailable() {
        if (!isActive()) {
            throw new IllegalStateException("Start the lecture to use the board");
        }
    }

    @Override
    public String toString() {
        return "Session " + sessionId;
    }
}


    

