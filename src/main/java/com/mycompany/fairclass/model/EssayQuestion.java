
package com.mycompany.fairclass.model;

public class EssayQuestion extends Question {
    private static final long serialVersionUID = 1L;

    public EssayQuestion(int questionId, String questionText, double marks) {
        super(questionId, questionText, marks);
    }

    @Override
    public String getQuestionType() {
        return "Essay";
    }
}
