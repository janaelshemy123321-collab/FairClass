
package com.mycompany.fairclass.model;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class Course implements Serializable {
    private static final long serialVersionUID = 1L;
    private final int courseId;
    private String courseName;
    private Instructor instructor;
    private final Set<Student> students;
    private final List<ClassSession> sessions;
    private final List<Quiz> quizzes;

    public Course(int courseId, String courseName, Instructor instructor) {
        this.courseId = courseId;
        setCourseName(courseName);
        setInstructor(instructor);
        this.students = new LinkedHashSet<>();
        this.sessions = new ArrayList<>();
        this.quizzes = new ArrayList<>();
    }

    public int getCourseId() {
        return courseId;
    }

    public String getCourseName() {
        return courseName;
    }

    public Instructor getInstructor() {
        return instructor;
    }
    
     public Set<Student> getStudents() {
        return new LinkedHashSet<>(students);
    }

    public List<ClassSession> getSessions() {
        return new ArrayList<>(sessions);
    }

    public List<Quiz> getQuizzes() {
        return new ArrayList<>(quizzes);
    }
    
    public void setCourseName(String courseName){
        if(courseName == null || courseName.isBlank()){
           throw new IllegalArgumentException("Course name cannot be empty"); 
        }
        this.courseName=courseName.trim();
    }
    
    public void setInstructor(Instructor instructor){
        if(instructor == null ){
         throw new IllegalArgumentException("Course must have an instructor"); 
        }
        this.instructor=instructor;}
    
    public void addStudent(Student student){
        if(student == null){
          throw new IllegalArgumentException("Student cannot be null");
        }
        students.add(student);
    }
    
    public void removeStudent(Student student){
      students.remove(student);
    }
    
    public boolean isEnrolled(Student student){
      return students.contains(student);
 
    }
     public int getStudentsCount(){
    
       return students.size();
   
   }
      public void addSession(ClassSession session){
        if(session == null){
          throw new IllegalArgumentException("Session cannot be null");
        }
        if(session.getCourse() != this){
          throw new IllegalArgumentException("This session belongs to a different course");
        
        }
        if(!sessions.contains(session)){
         sessions.add(session);
        }
      }
 
      public void removeSession(ClassSession session) {
         sessions.remove(session);
      }
      
      public void addQuiz(Quiz quiz) {
        if (quiz == null) {
          throw new IllegalArgumentException("Quiz cannot be null");
      }
        if (quiz.getCourse() != this) {
           throw new IllegalArgumentException("This quiz belongs to a different course");
      }
        if (!quizzes.contains(quiz)) {
           quizzes.add(quiz);
      }
      }
        
        public void displayCourseInfo(){
         System.out.println("Course ID: " + courseId);
         System.out.println("Course Name: " + courseName);
         System.out.println("Instructor: " + instructor.getName());
         System.out.println("Number of Students: " + students.size());
         System.out.println("Number of Sessions: " + sessions.size());
        }
    @Override
    public String toString(){
      return courseName;
    }
}
