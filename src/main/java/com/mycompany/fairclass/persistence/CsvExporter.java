
package com.mycompany.fairclass.persistence;
import com.mycompany.fairclass.model.AnswerResult;
import com.mycompany.fairclass.model.ClassSession;
import com.mycompany.fairclass.model.Course;
import com.mycompany.fairclass.model.CourseStatistics;
import com.mycompany.fairclass.model.Question;
import com.mycompany.fairclass.model.QuestionResponse;
import com.mycompany.fairclass.model.Quiz;
import com.mycompany.fairclass.model.Student;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;


public final class CsvExporter {

    private CsvExporter() {
    }

    
    public static void exportQuizGrades(Quiz quiz, Path file) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            exportQuizGrades(quiz, writer);
        }
    }

   
    public static String quizGradesAsText(Quiz quiz) throws IOException {
        StringWriter out = new StringWriter();
        try (BufferedWriter writer = new BufferedWriter(out)) {
            exportQuizGrades(quiz, writer);
        }
        return out.toString();
    }

    private static void exportQuizGrades(Quiz quiz, BufferedWriter writer) throws IOException {
        {
            StringBuilder header = new StringBuilder("Reg Number,Student");
            for (Question question : quiz.getQuestions()) {
                header.append(',').append(escape("Q" + question.getQuestionId()
                        + " (" + question.getMarks() + ")"));
            }
            header.append(",Total (").append(quiz.calculateTotalMarks()).append(')');
            writer.write(header.toString());
            writer.newLine();

            for (Student student : quiz.getCourse().getStudents()) {
                StringBuilder row = new StringBuilder();
                row.append(escape(student.getRegNumber())).append(',').append(escape(student.getName()));
                for (Question question : quiz.getQuestions()) {
                    QuestionResponse response = question.getResponse(student);
                    row.append(',');
                    if (response == null) {
                        row.append("no answer");
                    } else if (!response.isGraded()) {
                        row.append("not graded");
                    } else {
                        row.append(response.getGrade());
                    }
                }
                row.append(',').append(quiz.getScore(student));
                writer.write(row.toString());
                writer.newLine();
            }
        }
    }

    /** One row per student: participation in live questions + quiz total. */
    public static void exportParticipation(Course course, Path file) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            exportParticipation(course, writer);
        }
    }

    public static String participationAsText(Course course) throws IOException {
        StringWriter out = new StringWriter();
        try (BufferedWriter writer = new BufferedWriter(out)) {
            exportParticipation(course, writer);
        }
        return out.toString();
    }

    private static void exportParticipation(Course course, BufferedWriter writer) throws IOException {
        CourseStatistics stats = new CourseStatistics(course);
        {
            writer.write("Reg Number,Student,Asked,Answered,Correct,Wrong,Not Answered,"
                    + "Participation %,Live Marks,Live Full Marks,Quiz Total");
            writer.newLine();
            for (Student student : course.getStudents()) {
                writer.write(escape(student.getRegNumber()) + ","
                        + escape(student.getName()) + ","
                        + stats.getAskedCount(student) + ","
                        + stats.getAnsweredCount(student) + ","
                        + stats.countResults(student, AnswerResult.CORRECT) + ","
                        + stats.countResults(student, AnswerResult.WRONG) + ","
                        + stats.countResults(student, AnswerResult.NOT_ANSWERED) + ","
                        + String.format(Locale.US, "%.1f", stats.getParticipationRate(student)) + ","
                        + stats.getLiveMarks(student) + ","
                        + stats.getLiveMarksPossible(student) + ","
                        + stats.getTotalQuizScore(student));
                writer.newLine();
            }
        }
    }

    public static String lectureRecordAsText(ClassSession session) throws IOException {
        List<Question> asked = session.getAskedQuestions();
        StringWriter out = new StringWriter();
        try (BufferedWriter writer = new BufferedWriter(out)) {
            StringBuilder header = new StringBuilder("Reg Number,Student");
            for (int i = 0; i < asked.size(); i++) {
                header.append(",Q").append(i + 1).append(' ')
                        .append(escape(asked.get(i).getQuestionText()).replace(",", " "));
            }
            header.append(",Correct,Wrong,Not Answered,Marks");
            writer.write(header.toString());
            writer.newLine();
            for (Student student : session.getCourse().getStudents()) {
                StringBuilder row = new StringBuilder(escape(student.getRegNumber()) + "," + escape(student.getName()));
                int correct = 0;
                int wrong = 0;
                int missed = 0;
                double marks = 0;
                for (Question q : asked) {
                    if (!q.isFor(student)) {
                        row.append(",not asked");
                        continue;
                    }
                    AnswerResult result = q.getResultFor(student);
                    QuestionResponse r = q.getResponse(student);
                    row.append(',').append(escape(r == null ? "-" : r.getAnswer() + " (" + result + ")"));
                    if (result == AnswerResult.CORRECT) {
                        correct++;
                    } else if (result == AnswerResult.WRONG) {
                        wrong++;
                    } else if (result == AnswerResult.NOT_ANSWERED) {
                        missed++;
                    }
                    if (r != null && r.isGraded()) {
                        marks += r.getGrade();
                    }
                }
                row.append(',').append(correct).append(',').append(wrong).append(',').append(missed)
                        .append(',').append(marks);
                writer.write(row.toString());
                writer.newLine();
            }
        }
        return out.toString();
    }

    
    static String escape(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}