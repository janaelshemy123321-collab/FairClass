
package com.mycompany.fairclass.persistence;
import com.mycompany.fairclass.exception.DuplicateResponseException;
import com.mycompany.fairclass.model.ClassSession;
import com.mycompany.fairclass.model.Course;
import com.mycompany.fairclass.model.Instructor;
import com.mycompany.fairclass.model.Question;
import com.mycompany.fairclass.model.QuestionFactory;
import com.mycompany.fairclass.model.Quiz;
import com.mycompany.fairclass.model.Student;
import java.time.LocalDateTime;
import java.util.List;

public final class SampleData {

    public static final String DEMO_PASSWORD = "123456";

    private SampleData() {
    }

    public static void load(DataStore store) {
        Instructor doctor = new Instructor(store.nextId(), "Dr. Shady Zahran",
                "shady@fairclass.edu", DEMO_PASSWORD, "INS-001");
        store.addUser(doctor);

        Student rewaa = addStudent(store, "Rewaa Shehab", "rewaa@fairclass.edu", "252008542");
        Student jana = addStudent(store, "Jana Mahmoud", "jana@fairclass.edu", "251008870");
        Student moemen = addStudent(store, "Moemen Ali", "moemen@fairclass.edu", "252008401");
        Student youssef = addStudent(store, "Youssef Adel", "youssef@fairclass.edu", "251008674");
        addStudent(store, "Nour Samir", "nour@fairclass.edu", "2510085532");

        Course oop = new Course(store.nextId(), "Object-Oriented Programming", doctor);
        oop.addStudent(rewaa);
        oop.addStudent(jana);
        oop.addStudent(moemen);
        oop.addStudent(youssef);
        store.addCourse(oop);

        
        ClassSession lecture1 = new ClassSession(store.nextId(), oop, LocalDateTime.now().minusDays(7));
        oop.addSession(lecture1);
        Question q1 = QuestionFactory.createQuestion(QuestionFactory.MULTIPLE_CHOICE, store.nextId(),
                "Which keyword is used for inheritance in Java?", 1,
                List.of("implements", "extends", "inherits", "super"), "extends");
        Question q2 = QuestionFactory.createQuestion(QuestionFactory.TRUE_FALSE, store.nextId(),
                "An abstract class can be instantiated with new.", 1, null, "false");
        lecture1.addQuestion(q1);
        lecture1.addQuestion(q2);
        lecture1.startSession();
        q1.activateQuestion();
        q2.activateQuestion();
        try {
            lecture1.submitAnswer(store.nextId(), rewaa, q1, "extends");
            lecture1.submitAnswer(store.nextId(), jana, q1, "implements");
            lecture1.submitAnswer(store.nextId(), rewaa, q2, "false");
            lecture1.submitAnswer(store.nextId(), moemen, q2, "false");
        } catch (DuplicateResponseException e) {
            throw new IllegalStateException("Sample data is wrong", e);
        }
        lecture1.endSession();

        
        ClassSession lecture2 = new ClassSession(store.nextId(), oop, LocalDateTime.now());
        oop.addSession(lecture2);
        lecture2.addQuestion(QuestionFactory.createQuestion(QuestionFactory.ESSAY, store.nextId(),
                "Explain in your own words why we use encapsulation.", 3, null, null));
        lecture2.addQuestion(QuestionFactory.createQuestion(QuestionFactory.TRUE_FALSE, store.nextId(),
                "A Set can contain the same element twice.", 1, null, "false"));

        // A draft quiz the instructor can publish
        Quiz quiz = new Quiz(store.nextId(), oop, "Quiz 1: Inheritance",
                "Short quiz on inheritance and polymorphism", 10);
        quiz.addQuestion(QuestionFactory.createQuestion(QuestionFactory.MULTIPLE_CHOICE, store.nextId(),
                "Which one is an example of polymorphism?", 2,
                List.of("Method overriding", "A private field", "A constructor", "An import"),
                "Method overriding"));
        quiz.addQuestion(QuestionFactory.createQuestion(QuestionFactory.TRUE_FALSE, store.nextId(),
                "A class can extend more than one class in Java.", 1, null, "false"));
        quiz.addQuestion(QuestionFactory.createQuestion(QuestionFactory.ESSAY, store.nextId(),
                "When is composition better than inheritance?", 3, null, null));
        oop.addQuiz(quiz);
    }

    private static Student addStudent(DataStore store, String name, String email, String reg) {
        Student student = new Student(store.nextId(), name, email, DEMO_PASSWORD, reg);
        store.addUser(student);
        return student;
    }
}
