
package com.mycompany.fairclass.model;
import java.io.Serializable;
import java.util.Arrays;

public class Stroke implements Serializable {
   private static final long serialVersionUID = 1L;
   private final String color;
   private final double width;
   private final float[] points;
    
    public Stroke(String color, double width, float[] points) {
        if (color == null || !color.matches("#[0-9a-fA-F]{6}")) {
            throw new IllegalArgumentException("Color must look like #1a2b3c");
        }
        if (width <= 0 || width > 60) {
            throw new IllegalArgumentException("Pen width must be between 0 and 60");
        }
        if (points == null || points.length < 2 || points.length % 2 != 0) {
            throw new IllegalArgumentException("A stroke needs x,y pairs");
        }
        for (float p : points) {
            if (p < 0 || p > 1) {
                throw new IllegalArgumentException("Points must be between 0 and 1");
            }
        }
        this.color = color;
        this.width = width;
        this.points = Arrays.copyOf(points, points.length);
       }
    public String getColor() {
        return color;
  }

    public double getWidth() {
        return width;
   }

    public float[] getPoints() {
        return Arrays.copyOf(points, points.length);
  }

    public int getPointCount() {
        return points.length / 2;
   }
    
}
