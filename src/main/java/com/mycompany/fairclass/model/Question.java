
package com.mycompany.fairclass.model;
import com.mycompany.fairclass.exception.DuplicateResponseException;
import java.io.Serializable;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public abstract class Question implements Serializable {

    private static final long serialVersionUID = 1L;
    private final int questionId;
    private final String questionText;
    private final double marks;
    private QuestionStatus status;
    private final Map<Student, QuestionResponse> responses; // key = student: one answer each
    private final Set<Student> targetStudents; // empty = the question is for everyone
    private LocalDateTime activatedAt;
    private LocalDateTime closesAt;            // null = no timer

    public Question(int questionId, String questionText, double marks) {
        if (questionText == null || questionText.isBlank()) {
            throw new IllegalArgumentException("Question text cannot be empty");
        }
        if (marks <= 0) {
            throw new IllegalArgumentException("Marks must be greater than 0");
        }
        this.questionId = questionId;
        this.questionText = questionText;
        this.marks = marks;
        this.status = QuestionStatus.DRAFT;
        this.responses = new LinkedHashMap<>();
        this.targetStudents = new LinkedHashSet<>();
    }

    public int getQuestionId() {
        return questionId;
    }

    public String getQuestionText() {
        return questionText;
    }

    public double getMarks() {
        return marks;
    }

    public QuestionStatus getStatus() {
        return status;
    }

    public boolean isActive() {
        return status == QuestionStatus.ACTIVE;
    }

    public LocalDateTime getActivatedAt() {
        return activatedAt;
    }

    public LocalDateTime getClosesAt() {
        return closesAt;
    }

    public boolean hasTimer() {
        return closesAt != null;
    }

    // ===== Who the question is for =====

    /**
     * Sends the question only to some students instead of the whole class.
     * Can only be changed before the question is asked.
     */
    public void setTargetStudents(Set<Student> students) {
        if (status != QuestionStatus.DRAFT) {
            throw new IllegalStateException("Choose the students before asking the question");
        }
        targetStudents.clear();
        if (students != null) {
            targetStudents.addAll(students);
        }
    }

    public Set<Student> getTargetStudents() {
        return new LinkedHashSet<>(targetStudents);
    }

    public boolean isForEveryone() {
        return targetStudents.isEmpty();
    }

    /** Was this question sent to this student? */
    public boolean isFor(Student student) {
        return targetStudents.isEmpty() || targetStudents.contains(student);
    }

          // ===== Lifecycle =====
    public void activateQuestion() {
        activateQuestion(LocalDateTime.now(), 0);
    }

    /**
     * Asks the question now. With a time limit (seconds > 0) it closes
     * by itself when the time is over; 0 means no timer.
     */
    public synchronized void activateQuestion(LocalDateTime now, int timeLimitSeconds) {
        if (status != QuestionStatus.DRAFT) {
            throw new IllegalStateException("Only a DRAFT question can be activated");
        }
        if (now == null || timeLimitSeconds < 0) {
            throw new IllegalArgumentException("Invalid time limit");
        }
        status = QuestionStatus.ACTIVE;
        activatedAt = now;
        closesAt = (timeLimitSeconds > 0) ? now.plusSeconds(timeLimitSeconds) : null;
    }

    public synchronized void closeQuestion() {
        if (status != QuestionStatus.ACTIVE) {
            throw new IllegalStateException("Only an ACTIVE question can be closed");
        }
        status = QuestionStatus.CLOSED;
    }

    public synchronized boolean isExpired(LocalDateTime now) {
        return status == QuestionStatus.ACTIVE && closesAt != null && !now.isBefore(closesAt);
    }

    /** Closes the question if its timer is over. Returns true if it was closed now. */
    public synchronized boolean closeIfExpired(LocalDateTime now) {
        if (isExpired(now)) {
            status = QuestionStatus.CLOSED;
            return true;
        }
        return false;
    }

    /** Seconds left on the timer (0 when there is no timer or it is over). */
    public synchronized long getRemainingSeconds(LocalDateTime now) {
        if (status != QuestionStatus.ACTIVE || closesAt == null) {
            return 0;
        }
        return Math.max(0, Duration.between(now, closesAt).toSeconds());
    }

    // ===== Responses =====
    public void addResponse(QuestionResponse response) throws DuplicateResponseException {
        if (response == null) {
            throw new IllegalArgumentException("Response cannot be null");
        }
        if (response.getQuestion() != this) {
            throw new IllegalArgumentException("This response belongs to a different question");
        }
        if (status != QuestionStatus.ACTIVE) {
            throw new IllegalStateException("This question is not open for answers");
        }
        if (closesAt != null && !response.getSubmittedAt().isBefore(closesAt)) {
            throw new IllegalStateException("Time is up for this question");
        }
        Student student = response.getStudent();
        if (!isFor(student)) {
            throw new IllegalArgumentException("This question was not sent to " + student.getName());
        }
        if (responses.containsKey(student)) {
            throw new DuplicateResponseException(student.getName() + " has already answered this question");
        }
        responses.put(student, response);
    }

    public boolean hasAnswered(Student student) {
        return responses.containsKey(student);
    }

    public QuestionResponse getResponse(Student student) {
        return responses.get(student);
    }

    public List<QuestionResponse> getResponses() {
        return new ArrayList<>(responses.values());
    }

    public int getResponseCount() {
        return responses.size();
    }

    /** Right, wrong, waiting for grading, or not answered: used for the lecture record. */
    public AnswerResult getResultFor(Student student) {
        QuestionResponse response = responses.get(student);
        if (response == null) {
            return isActive() ? AnswerResult.WAITING : AnswerResult.NOT_ANSWERED;
        }
        if (!response.isGraded()) {
            return AnswerResult.PENDING;
        }
        return response.getGrade() >= marks ? AnswerResult.CORRECT
                : response.getGrade() > 0 ? AnswerResult.PARTIAL : AnswerResult.WRONG;
    }

    public abstract String getQuestionType();

    @Override
    public String toString() {
        return questionText;
    }
}
    

