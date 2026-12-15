
package com.mycompany.fairclass.model;

public class TrueFalseQuestion extends Question implements AutoGradable {
    private static final long serialVersionUID = 1L;
    private final boolean correctAnswer;

    public TrueFalseQuestion(int questionId, String questionText, double marks,boolean correctAnswer) {
        super(questionId, questionText, marks);
        this.correctAnswer = correctAnswer;
    }
    @Override
    public boolean checkAnswer(String answer) {
        if (answer == null) {
            return false;
        }
        return String.valueOf(correctAnswer).equalsIgnoreCase(answer.trim());
    }
    @Override
    public String getCorrectAnswer() {
        return correctAnswer ? "True" : "False";
    }
    @Override
    public String getQuestionType() {
        return "True or False";
    }
    
    
}
