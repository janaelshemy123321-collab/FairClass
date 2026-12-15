package com.mycompany.fairclass.model;

import java.util.ArrayList;
import java.util.List;

public final class QuestionFactory {

    public static final String MULTIPLE_CHOICE = "Multiple Choice";
    public static final String TRUE_FALSE = "True or False";
    public static final String ESSAY = "Essay";

    private QuestionFactory() {
    }

    public static String[] getTypes() {
        return new String[]{MULTIPLE_CHOICE, TRUE_FALSE, ESSAY};
    }

    public static Question createQuestion(String type, int id, String text, double marks,
                                          List<String> options, String correctAnswer) {
      if (type == null) {
          throw new IllegalArgumentException("Question type cannot be null");
        }
      switch (type) {
         case MULTIPLE_CHOICE:
             return new MultipleChoiceQuestion(id, text, marks, cleanOptions(options),
                   correctAnswer == null ? null : correctAnswer.trim());
            case TRUE_FALSE:
                if (correctAnswer == null || !(correctAnswer.trim().equalsIgnoreCase("true")|| correctAnswer.trim().equalsIgnoreCase("false"))) {
                    throw new IllegalArgumentException("Correct answer must be true or false");
                }
                return new TrueFalseQuestion(id, text, marks, Boolean.parseBoolean(correctAnswer.trim()));
            case ESSAY:
                return new EssayQuestion(id, text, marks);
            default:
                throw new IllegalArgumentException("Unknown question type: " + type);
        }
    }

    private static List<String> cleanOptions(List<String> options) {
        List<String> cleaned = new ArrayList<>();
        if (options != null) {
            for (String option : options) {
                if (option != null && !option.isBlank()) {
                    cleaned.add(option.trim());
                }
        }
    }
        return cleaned;
  }
}
