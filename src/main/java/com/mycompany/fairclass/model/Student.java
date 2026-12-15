
package com.mycompany.fairclass.model;

public class Student extends User {
     
    private static final long serialVersionUID=1L;
    private String regNumber;

    public Student( int id, String name, String email, String password,String regNumber) {
        super(id, name, email, password);
        setRegNumber(regNumber);
    }

    public String getRegNumber() {
        return regNumber;
    }
    
    public void setRegNumber(String regNumber){
      if(regNumber == null || regNumber.isBlank()){
      
      throw new IllegalArgumentException("Registration number cannot be empty");
      
      }
    this.regNumber=regNumber.trim();
    }
    
    @Override
    public String getRole(){
    
        return "Student";
    
    }
    
    @Override
    public void displayInfo(){
      super.displayInfo();
        System.out.println("REG Number: " + regNumber);
    
    }

    
  
}
