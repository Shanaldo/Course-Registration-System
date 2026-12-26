package model;

import java.time.LocalDateTime;

// A student waiting for a seat; sorted by credits earned, then request time
public record QueueEntry(int enrollmentId, Student student, LocalDateTime requestedAt, int creditsEarned)
        implements Comparable<QueueEntry> {

    @Override
    public int compareTo(QueueEntry other) {
        int byCredits = Integer.compare(other.creditsEarned, this.creditsEarned); // more credits first
        if (byCredits != 0) {
            return byCredits;
        }
        int byTime = this.requestedAt.compareTo(other.requestedAt);                // then earlier request
        return byTime != 0 ? byTime : Integer.compare(this.enrollmentId, other.enrollmentId);
    }
}
