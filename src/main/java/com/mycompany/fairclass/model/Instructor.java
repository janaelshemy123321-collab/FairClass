
package com.mycompany.fairclass.model;


public class Instructor extends User {
     private static final long serialVersionUID = 1L ;
     private String instructorCode;

    public Instructor(int id, String name, String email, String password,String instructorCode) {
        super(id, name, email, password);
        setInstructorCode(instructorCode);
    }

    public String getInstructorCode() {
        return instructorCode;
    }
    
    public void setInstructorCode(String instructorCode){
       if(instructorCode == null || instructorCode.isBlank()){
           throw new IllegalArgumentException("Instructor code cannot be empty");
       }
    this.instructorCode=instructorCode.trim();
    }
     
    @Override
    public String getRole(){
        return "Instructor";
    }
  
    @Override
    public void displayInfo(){
        super.displayInfo();
        System.out.println("Instructor Code: " + instructorCode);
                
    }
     
}
