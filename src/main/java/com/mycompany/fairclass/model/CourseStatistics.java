package com.mycompany.fairclass.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class CourseStatistics {

    private final Course course;

    public CourseStatistics(Course course) {
        if (course == null) {
            throw new IllegalArgumentException("Course cannot be null");
        }
        this.course = course;
    }

    private List<Question> askedSessionQuestions() {
        List<Question> asked = new ArrayList<>();
        for (ClassSession session : course.getSessions()) {
           for (Question question : session.getQuestions()) {
              if (question.getStatus() != QuestionStatus.DRAFT) {
                  asked.add(question);
            }
         }
      }
        return asked;
    }

    public int getAskedQuestionsCount() {
        return askedSessionQuestions().size();
    }

    public int getAskedCount(Student student) {
        int count = 0;
        for (Question question : askedSessionQuestions()) {
            if (question.isFor(student)) {
                count++;
            }
        }
        return count;
    }

    public int countResults(Student student, AnswerResult result) {
        int count = 0;
        for (Question question : askedSessionQuestions()) {
            if (question.isFor(student) && question.getResultFor(student) == result) {
                count++;
            }
        }
        return count;
    }

    public int countResults(Student student, AnswerResult result, ClassSession session) {
        int count = 0;
        for (Question question : session.getAskedQuestions()) {
            if (question.isFor(student) && question.getResultFor(student) == result) {
                count++;
            }
        }
        return count;
    }

    public int countResults(Question question, AnswerResult result) {
        int count = 0;
        for (Student student : course.getStudents()) {
            if (question.isFor(student) && question.getResultFor(student) == result) {
                count++;
            }
        }
        return count;
    }

    public double getLiveMarks(Student student) {
        double total = 0;
        for (Question question : askedSessionQuestions()) {
            QuestionResponse r = question.getResponse(student);
            if (r != null && r.isGraded()) {
                total += r.getGrade();
            }
        }
        return total;
    }

    public double getLiveMarksPossible(Student student) {
        double total = 0;
        for (Question question : askedSessionQuestions()) {
            if (question.isFor(student)) {
                total += question.getMarks();
            }
        }
        return total;
    }

    public int getAnsweredCount(Student student) {
        int count = 0;
        for (Question question : askedSessionQuestions()) {
            if (question.hasAnswered(student)) {
                count++;
            }
        }
        return count;
    }

    public double getParticipationRate(Student student) {
        int asked = getAskedCount(student);
        if (asked == 0) {
            return 0;
        }
        return 100.0 * getAnsweredCount(student) / asked;
    }

    public double getSessionParticipationRate(ClassSession session) {
        int answers = 0;
        int expected = 0;
        for (Question question : session.getAskedQuestions()) {
            for (Student s : course.getStudents()) {
                if (question.isFor(s)) {
                    expected++;
                    if (question.hasAnswered(s)) {
                        answers++;
                    }
                }
            }
        }
        if (expected == 0) {
            return 0;
        }
        return 100.0 * answers / expected;
    }

    public double getClassParticipationRate() {
        List<Student> students = new ArrayList<>(course.getStudents());
        if (students.isEmpty()) {
            return 0;
        }
        return students.stream()
                .mapToDouble(this::getParticipationRate)
                .average()
                .orElse(0);
    }

    public List<Student> getNonParticipants() {
        List<Student> result = new ArrayList<>();
        for (Student student : course.getStudents()) {
            if (getAskedCount(student) > 0 && getAnsweredCount(student) == 0) {
                result.add(student);
            }
        }
        return result;
    }

    public List<Student> getStudentsByParticipation() {
        List<Student> students = new ArrayList<>(course.getStudents());
        students.sort(Comparator.comparingDouble(this::getParticipationRate));
        return students;
    }

    public double getTotalQuizScore(Student student) {
        double total = 0;
        for (Quiz quiz : course.getQuizzes()) {
            total += quiz.getScore(student);
        }
        return total;
    }

    public double getQuizAverage(Quiz quiz) {
        return course.getStudents().stream()
          .filter(quiz::hasStarted)
          .mapToDouble(quiz::getScore)
          .average()
          .orElse(0);
    }
}
