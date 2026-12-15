
package com.mycompany.fairclass.model;
import java.util.ArrayList;
import java.util.List;

public class MultipleChoiceQuestion extends Question implements AutoGradable{
    private static final long serialVersionUID = 1L;

    private final List<String> options;
    private final String correctAnswer;

    public MultipleChoiceQuestion(int questionId, String questionText, double marks,
                                  List<String> options, String correctAnswer) {
        super(questionId, questionText, marks);
        if (options == null || options.size() < 2) {
            throw new IllegalArgumentException("A multiple choice question needs at least 2 options");
        }
        if (correctAnswer == null || !options.contains(correctAnswer)) {
            throw new IllegalArgumentException("The correct answer must be one of the options");
        }
        this.options = new ArrayList<>(options);
        this.correctAnswer = correctAnswer;
    }

    public List<String> getOptions() {
        return new ArrayList<>(options);
    }

    @Override
    public boolean checkAnswer(String answer) {
        return answer != null && correctAnswer.equalsIgnoreCase(answer.trim());
    }

    @Override
    public String getCorrectAnswer() {
        return correctAnswer;
    }
    @Override
    public String getQuestionType(){
      return "Multiple Choice";
    }
}
