package model;

// Admin account with a level: 1 Admin, 2 Senior Admin, 3 Master Admin
public final class Admin extends User {
    public static final int LEVEL_ADMIN = 1;
    public static final int LEVEL_SENIOR = 2;
    public static final int LEVEL_MASTER = 3;

    private int level;

    public Admin(int id, String username, String passwordHash, String email, int level) {
        super(id, username, passwordHash, email);
        setLevel(level);
    }

    @Override
    public Role getRole() {
        return Role.ADMIN;
    }

    @Override
    public String describe() {
        return getUsername() + " (" + getLevelName() + ")";
    }

    public boolean canViewAdmins() {
        return level >= LEVEL_SENIOR;
    }

    public boolean canManageAdmins() {
        return level == LEVEL_MASTER;
    }

    // can only manage admins below your own level, and not yourself
    public boolean canManage(Admin other) {
        return canManageAdmins() && other.getId() != getId() && other.level < level;
    }

    public int getLevel() {
        return level;
    }

    public final void setLevel(int level) {
        if (level < LEVEL_ADMIN || level > LEVEL_MASTER) {
            throw new ValidationException("Admin level must be 1, 2 or 3.");
        }
        this.level = level;
    }

    public String getLevelName() {
        return levelName(level);
    }

    public static String levelName(int level) {
        return switch (level) {
            case LEVEL_MASTER -> "Master Admin";
            case LEVEL_SENIOR -> "Senior Admin";
            case LEVEL_ADMIN -> "Admin";
            default -> "Unknown";
        };
    }
}
