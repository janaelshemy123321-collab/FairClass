
package com.mycompany.fairclass.persistence;
import com.mycompany.fairclass.exception.AuthenticationException;
import com.mycompany.fairclass.model.Course;
import com.mycompany.fairclass.model.Instructor;
import com.mycompany.fairclass.model.Student;
import com.mycompany.fairclass.model.User;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class DataStore {

    private static final Path DEFAULT_FILE = Paths.get("fairclass-data-v2.dat"); 
    private static DataStore instance;

    private final Path dataFile;
    private Data data;

   
    private static class Data implements Serializable {
        private static final long serialVersionUID = 1L;
        private final Map<Integer, User> users = new LinkedHashMap<>();
        private final Map<Integer, Course> courses = new LinkedHashMap<>();
        private int nextId = 1;
    }

    private DataStore(Path dataFile) {
        this.dataFile = dataFile;
        this.data = new Data();
    }

    public static synchronized DataStore getInstance() {
        if (instance == null) {
            instance = new DataStore(DEFAULT_FILE);
        }
        return instance;
    }

    
    public static DataStore createForFile(Path file) {
        return new DataStore(file);
    }

    
    public synchronized void save() throws IOException {
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(dataFile.toFile()))) {
            out.writeObject(data);
        }
    }

   
    public synchronized boolean load() throws IOException {
        if (!Files.exists(dataFile)) {
            return false;
        }
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(dataFile.toFile()))) {
            data = (Data) in.readObject();
            return true;
        } catch (ClassNotFoundException | ClassCastException e) {
            throw new IOException("The data file is damaged or from an old version", e);
        }
    }

    public Path getDataFile() {
        return dataFile;
    }

 
    public synchronized int nextId() {
        return data.nextId++;
    }

   
    public synchronized void addUser(User user) {
        if (user == null) {
            throw new IllegalArgumentException("User cannot be null");
        }
        if (findUserByEmail(user.getEmail()) != null) {
            throw new IllegalArgumentException("Email already used: " + user.getEmail());
        }
        data.users.put(user.getId(), user);
    }

    public synchronized User findUserById(int id) {
        return data.users.get(id);
    }

    public synchronized User findUserByEmail(String email) {
        if (email == null) {
            return null;
        }
        for (User user : data.users.values()) {
            if (user.getEmail().equalsIgnoreCase(email.trim())) {
                return user;
            }
        }
        return null;
    }

    public synchronized List<Student> getAllStudents() {
        List<Student> students = new ArrayList<>();
        for (User user : data.users.values()) {
            if (user instanceof Student) {
                students.add((Student) user);
            }
        }
        return students;
    }

    public synchronized User login(String email, String password) throws AuthenticationException {
        User user = findUserByEmail(email);
        if (user == null || !user.checkPassword(password)) {
          
            throw new AuthenticationException("Wrong email or password");
        }
        return user;
    }

    public synchronized boolean isEmpty() {
        return data.users.isEmpty();
    }

    public synchronized void addCourse(Course course) {
        if (course == null) {
            throw new IllegalArgumentException("Course cannot be null");
        }
        data.courses.put(course.getCourseId(), course);
    }

    public synchronized List<Course> getAllCourses() {
        return new ArrayList<>(data.courses.values());
    }

   
    public synchronized List<Course> getCoursesOf(Instructor instructor) {
        List<Course> result = new ArrayList<>();
        for (Course course : data.courses.values()) {
            if (course.getInstructor().equals(instructor)) {
                result.add(course);
            }
        }
        return result;
    }

   
    public synchronized List<Course> getCoursesOf(Student student) {
        List<Course> result = new ArrayList<>();
        for (Course course : data.courses.values()) {
            if (course.isEnrolled(student)) {
                result.add(course);
            }
        }
        return result;
    }
}