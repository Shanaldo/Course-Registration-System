package model;

import java.time.LocalDateTime;

// A message shown to a student when they log in
public record Notification(int id, String studentId, String message, LocalDateTime createdAt, boolean seen) { }
