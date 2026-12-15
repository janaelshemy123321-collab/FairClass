
package com.mycompany.fairclass.model;
import com.mycompany.fairclass.exception.DuplicateResponseException;
import com.mycompany.fairclass.exception.QuizClosedException;
import java.io.Serializable;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class Quiz implements Serializable {
    private static final long serialVersionUID = 1L;
    private final int quizId;
    private final Course course;
    private String title;
    private String description;
    private final int durationMinutes;
    private final List<Question> questions;
    private QuizStatus status;
    private LocalDateTime endTime;

    public Quiz(int quizId, Course course, String title, String description, int durationMinutes){
        if (course == null) {
           throw new IllegalArgumentException("Quiz must belong to a course");
        }
        if (durationMinutes <= 0) {
           throw new IllegalArgumentException("Duration must be greater than 0");
        }
        setTitle(title);
        this.quizId = quizId;
        this.course = course;
        this.description = (description == null) ? "" : description;
        this.durationMinutes = durationMinutes;
        this.questions = new ArrayList<>();
        this.status = QuizStatus.DRAFT;
    }
    public int getQuizId() {
        return quizId;
    }

    public Course getCourse() {
        return course;
    }

    public String getTitle() {
        return title;
    }
    public void setTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Title cannot be empty");
        }
       this.title = title.trim();
    }
    public String getDescription() {
        return description;
       }

    public int getDurationMinutes() {
        return durationMinutes;
       }

    public synchronized QuizStatus getStatus() {
        return status;
       }

    public synchronized LocalDateTime getEndTime() {
        return endTime;
       }

    public List<Question> getQuestions() {
        return new ArrayList<>(questions);
      }
    public void addQuestion(Question question) {
        if (question == null) {
            throw new IllegalArgumentException("Question cannot be null");
        }
        if (status != QuizStatus.DRAFT) {
            throw new IllegalStateException("Questions can only be added while the quiz is a draft");
        }
        if (!questions.contains(question)) {
            questions.add(question);
        }
    }
    public void removeQuestion(Question question) {
        if (status != QuizStatus.DRAFT) {
            throw new IllegalStateException("Questions can only be removed while the quiz is a draft");
        }
        questions.remove(question);
    }
    public double calculateTotalMarks() {
        double total = 0;
        for (Question question : questions) {
            total += question.getMarks();
        }
        return total;
    }
    public synchronized void publishQuiz(LocalDateTime now) {
        if (status != QuizStatus.DRAFT) {
            throw new IllegalStateException("Only a DRAFT quiz can be published");
        }
        if (questions.isEmpty()) {
            throw new IllegalStateException("Cannot publish a quiz with no questions");
        }
        for (Question question : questions) {
            question.activateQuestion();
        }
        endTime = now.plusMinutes(durationMinutes);
        status = QuizStatus.PUBLISHED;
    }
     public synchronized void closeQuiz() {
        if (status != QuizStatus.PUBLISHED) {
            throw new IllegalStateException("Only a PUBLISHED quiz can be closed");
        }
        for (Question question : questions) {
            if (question.isActive()) {
                question.closeQuestion();
            }
        }
        status = QuizStatus.CLOSED;
    }
     public synchronized boolean isExpired(LocalDateTime now) {
        return status == QuizStatus.PUBLISHED && !now.isBefore(endTime);
    }
     public synchronized boolean closeIfExpired(LocalDateTime now) {
        if (isExpired(now)) {
            closeQuiz();
            return true;}
        return false;}
     
     public synchronized long getRemainingSeconds(LocalDateTime now) {
        if (status != QuizStatus.PUBLISHED) {
            return 0;
        }
        return Math.max(0, Duration.between(now, endTime).getSeconds());
    }
     public synchronized QuestionResponse submitAnswer(int responseId, Student student, Question question,
                                                      String answer, LocalDateTime now)
            throws QuizClosedException, DuplicateResponseException {
        closeIfExpired(now);
        if (status != QuizStatus.PUBLISHED) {
            throw new QuizClosedException("The quiz \"" + title + "\" is closed");
        }
      if (!course.isEnrolled(student)) {
            throw new IllegalArgumentException("Student is not enrolled in this course");
        }
          if (!questions.contains(question)) {
            throw new IllegalArgumentException("This question is not part of this quiz");
     }
        QuestionResponse response = new QuestionResponse(responseId, student, question, answer);
        question.addResponse(response);
        response.autoGrade();
        return response;
    }
     public boolean hasStarted(Student student) {
        for (Question question : questions) {
            if (question.hasAnswered(student)) {
                return true;}
             }
        return false; }
      public double getScore(Student student) {
        double score = 0;
        for (Question question : questions) {
            QuestionResponse response = question.getResponse(student);
            if (response != null && response.isGraded()) {
                score += response.getGrade();}
          }
        return score;
        }
   public boolean isFullyGraded(Student student) {
        for (Question question : questions) {
            QuestionResponse response = question.getResponse(student);
            if (response != null && !response.isGraded()) {
                return false;}
          }
        return true;} 
   @Override
   public String toString(){
     return title;
   }

}
