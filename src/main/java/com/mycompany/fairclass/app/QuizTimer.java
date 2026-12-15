package com.mycompany.fairclass.app;
import com.mycompany.fairclass.model.Course;
import com.mycompany.fairclass.model.Question;
import com.mycompany.fairclass.model.Quiz;
import com.mycompany.fairclass.model.QuizStatus;
import com.mycompany.fairclass.persistence.DataStore;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class QuizTimer {

    private final DataStore store;
    private final ScheduledExecutorService scheduler;

    public QuizTimer(DataStore store) {
        this.store = store;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "quiz-timer");
            thread.setDaemon(true); 
            return thread;
        });
    }


    public void scheduleAllPublished() {
        for (Course course : store.getAllCourses()) {
            for (Quiz quiz : course.getQuizzes()) {
                if (quiz.getStatus() == QuizStatus.PUBLISHED) {
                    schedule(quiz);
                }
            }
        }
    }

    public void schedule(Quiz quiz) {
        long delay = quiz.getRemainingSeconds(LocalDateTime.now()) + 1;
        scheduler.schedule(() -> closeNow(quiz), delay, TimeUnit.SECONDS);
    }

    private void closeNow(Quiz quiz) {
        boolean closed;
        synchronized (store) { 
            closed = quiz.closeIfExpired(LocalDateTime.now());
        }
        if (closed) {
            try {
                store.save();
            } catch (IOException e) {
                System.err.println("Could not save after closing quiz: " + e.getMessage());
      }
   }
}

    public void schedule(Question question) {
        long delay = question.getRemainingSeconds(LocalDateTime.now());
        scheduler.schedule(() -> {
            boolean closed;
            synchronized (store) {
                closed = question.closeIfExpired(LocalDateTime.now());
            }
            if (closed) {
                try {
                    store.save();
                } catch (IOException e) {
                    System.err.println("Could not save after closing question: " + e.getMessage());
                }
            }
        }, delay * 1000 + 300, TimeUnit.MILLISECONDS);
    }
}
