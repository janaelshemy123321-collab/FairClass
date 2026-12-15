
package com.mycompany.fairclass.model;
import com.mycompany.fairclass.exception.AuthenticationException;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
public abstract class User implements Serializable{
  private static final long serialVersionUID = 1L;
  private static final int MIN_PASSWORD_LENGTH = 6;

  private final int id;
  private String name;
  private String email;
  private String salt;
  private String passwordHash;

  public User(int id, String name, String email, String password) {
      setName(name);
      setEmail(email);
      validatePassword(password);
      this.id = id;
      this.salt = generateSalt();
       this.passwordHash = hash(password, salt);
    }

    // ===== Getters =====
  public int getId() {
        return id;
    }

  public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    // ===== Setters (with validation) =====
  public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name cannot be empty");
        }
        this.name = name.trim();
    }

  public void setEmail(String email) {
        if (email == null || !email.contains("@") || email.isBlank()) {
            throw new IllegalArgumentException("Email is not valid");
        }
        this.email = email.trim().toLowerCase();
    }

    // ===== Password =====
  public boolean checkPassword(String password) {
        if (password == null) {
            return false;
        }
        return passwordHash.equals(hash(password, salt));
    }

  public void changePassword(String oldPassword, String newPassword) throws AuthenticationException {
        if (!checkPassword(oldPassword)) {
            throw new AuthenticationException("Old password is wrong");
        }
        validatePassword(newPassword);
        this.salt = generateSalt();
        this.passwordHash = hash(newPassword, salt);
    }

  private static void validatePassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "Password must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
    }

  private static String generateSalt() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

  private static String hash(String password, String salt) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest((salt + password).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hashed);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 exists in every Java installation, so this should never happen
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    // ===== Polymorphism =====
  public abstract String getRole();

   public void displayInfo() {
        System.out.println("ID: " + id);
        System.out.println("Name: " + name);
        System.out.println("Email: " + email);
        System.out.println("Role: " + getRole());
    }

    // ===== Identity: two users are the same if they have the same id =====
    @Override
  public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof User)) {
            return false;
        }
        User other = (User) o;
        return this.id == other.id;
    }

    @Override
   public int hashCode() {
        return Integer.hashCode(id);
    }

    @Override
  public String toString() {
        return name;
    }
    
}
