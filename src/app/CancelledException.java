package app;

// Thrown when the user types "cancel" at a prompt
class CancelledException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    CancelledException() {
        super("Cancelled");
    }
}
