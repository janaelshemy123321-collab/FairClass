
package com.mycompany.fairclass.model;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
public class BoardPage implements Serializable {
    private static final long serialVersionUID = 1L;
    private final int pageNumber;
    private final LocalDateTime createdAt;
    private final List<Stroke> strokes;

    public BoardPage(int pageNumber, LocalDateTime createdAt) {
        if (pageNumber < 1) {
            throw new IllegalArgumentException("Page numbers start at 1");
        }
        this.pageNumber = pageNumber;
        this.createdAt =(createdAt == null) ? LocalDateTime.now() : createdAt;
        this.strokes = new ArrayList<>();
    }
    
    public int getPageNumber() {
        return pageNumber;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public synchronized void addStroke(Stroke stroke) {
        if (stroke == null) {
            throw new IllegalArgumentException("Stroke cannot be null");
        }
        strokes.add(stroke);
    }

    public synchronized boolean undo() {
        if (strokes.isEmpty()) {
            return false;
        }
        strokes.remove(strokes.size() - 1);
        return true;
    }

    public synchronized void clear() {
        strokes.clear();
    }

    public synchronized List<Stroke> getStrokes() {
        return new ArrayList<>(strokes);
    }

    public synchronized int getStrokeCount() {
        return strokes.size();
    }
}
    

