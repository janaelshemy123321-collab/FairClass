package com.mycompany.fairclass.model;

import com.mycompany.fairclass.exception.InvalidGradeException;
import java.io.Serializable;
import java.time.LocalDateTime;

public class QuestionResponse implements Serializable {

    private static final long serialVersionUID = 1L;
    private final int responseId;
    private final Student student;
    private final Question question;
    private final String answer;
    private final LocalDateTime submittedAt;
    private double grade;
    private String feedback;
    private boolean graded;

    public QuestionResponse(int responseId, Student student, Question question, String answer) {
        this(responseId, student, question, answer, LocalDateTime.now());
    }

    public QuestionResponse(int responseId, Student student, Question question, String answer,
                            LocalDateTime submittedAt) {
       if (student == null) {
            throw new IllegalArgumentException("Student cannot be null");
        }
      if (question == null) {
            throw new IllegalArgumentException("Question cannot be null");
        }
       if (answer == null || answer.isBlank()) {
            throw new IllegalArgumentException("Answer cannot be empty");
        }
        this.responseId = responseId;
        this.student = student;
        this.question = question;
        this.answer = answer.trim();
        this.submittedAt = (submittedAt == null) ? LocalDateTime.now() : submittedAt;
        this.grade = 0.0;
        this.feedback = "";
        this.graded = false;
    }

    public int getResponseId() {
        return responseId;
    }

    public Student getStudent() {
        return student;
    }

    public Question getQuestion() {
        return question;
    }

    public String getAnswer() {
        return answer;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public double getGrade() {
        return grade;
    }

    public String getFeedback() {
        return feedback;
    }

    public boolean isGraded() {
        return graded;
    }

    public boolean checkAutomaticAnswer() {
        if (question instanceof AutoGradable) {
            AutoGradable autoQuestion = (AutoGradable) question;
            return autoQuestion.checkAnswer(answer);
        }
        return false;
    }

    public boolean autoGrade() {
        if (!(question instanceof AutoGradable)) {
            return false;
        }
        boolean correct = checkAutomaticAnswer();
        this.grade = correct ? question.getMarks() : 0.0;
        this.feedback = correct ? "Correct" : "Incorrect";
        this.graded = true;
        return true;
    }

    public void gradeAnswer(double grade, String feedback) throws InvalidGradeException {
        if (grade < 0 || grade > question.getMarks()) {
            throw new InvalidGradeException(
                    "Grade must be between 0 and " + question.getMarks());
        }
        this.grade = grade;
        this.feedback = (feedback == null) ? "" : feedback.trim();
        this.graded = true;
    }
}
