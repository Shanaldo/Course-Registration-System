package model;

import util.Validators;

// Base class for login accounts (Admin and StudentUser extend it)
public abstract sealed class User permits Admin, StudentUser {
    private int id;
    private final String username;
    private String passwordHash;
    private String email;
    private boolean mustChangePassword;
    private int failedAttempts;
    private long lockSecondsRemaining; // > 0 while the account is locked

    protected User(int id, String username, String passwordHash, String email) {
        if (username == null || username.isBlank()) {
            throw new ValidationException("Username can't be empty.");
        }
        this.id = id;
        this.username = username;
        this.passwordHash = passwordHash;
        setEmail(email);
    }

    // each subclass returns its own role
    public abstract Role getRole();

    // short description for menus
    public abstract String describe();

    public boolean isLocked() {
        return lockSecondsRemaining > 0;
    }

    // getters and setters
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getUsername() { return username; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getEmail() { return email; }

    public final void setEmail(String email) {
        if (!Validators.isEmail(email)) {
            throw new ValidationException("Please enter a valid email address.");
        }
        this.email = email;
    }

    public boolean isMustChangePassword() { return mustChangePassword; }
    public void setMustChangePassword(boolean mustChange) { this.mustChangePassword = mustChange; }
    public int getFailedAttempts() { return failedAttempts; }
    public void setFailedAttempts(int failedAttempts) { this.failedAttempts = failedAttempts; }
    public long getLockSecondsRemaining() { return lockSecondsRemaining; }
    public void setLockSecondsRemaining(long seconds) { this.lockSecondsRemaining = seconds; }

    @Override
    public String toString() {
        return describe();
    }
}
