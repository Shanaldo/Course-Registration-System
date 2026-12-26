package service;

import db.Database;
import db.UserDAO;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import model.Admin;
import model.User;
import util.SecurityUtil;
import util.Validators;

// Adding, changing and removing admin accounts
public class AdminService {
    private final UserDAO users = new UserDAO();

    public List<Admin> listAdmins(Admin current) {
        if (!current.canViewAdmins()) {
            throw new ServiceException("Only Senior and Master Admins can view the admin list.");
        }
        return Database.query(users::listAdmins);
    }

    public void addAdmin(Admin current, String username, String email, String password, String confirm, int level) {
        requireMaster(current);
        String name = username.trim();
        if (!Validators.isAdminUsername(name)) {
            throw new ServiceException("Username must be 3-30 characters, start with a letter and have no spaces.");
        }
        AuthService.checkNewPassword(password, confirm);
        Admin admin = new Admin(0, name, SecurityUtil.hashPassword(password), email.trim(), level);

        Database.execute(conn -> {
            if (users.findByUsername(conn, name) != null) {
                throw new ServiceException("The username " + name + " is already taken.");
            }
            users.insert(conn, admin);
        });
    }

    public void updateAdmin(Admin current, int targetId, String email, int newLevel) {
        requireMaster(current);
        if (newLevel >= Admin.LEVEL_MASTER) {
            throw new ServiceException("To create another Master Admin, add a new admin at level 3.");
        }
        Database.execute(conn -> {
            Admin target = requireManageable(conn, current, targetId);
            target.setEmail(email.trim());
            target.setLevel(newLevel);
            users.update(conn, target);
        });
    }

    public void removeAdmin(Admin current, int targetId) {
        requireMaster(current);
        Database.execute(conn -> users.delete(conn, requireManageable(conn, current, targetId).getId()));
    }

    private Admin requireManageable(Connection conn, Admin current, int targetId) throws SQLException {
        User found = users.findById(conn, targetId);
        if (!(found instanceof Admin target)) {
            throw new ServiceException("Admin account not found.");
        }
        if (target.getId() == current.getId()) {
            throw new ServiceException("You can't change or remove your own admin account here.");
        }
        if (!current.canManage(target)) {
            throw new ServiceException("You can only change admins with a lower level than yours.");
        }
        return target;
    }

    private void requireMaster(Admin current) {
        if (!current.canManageAdmins()) {
            throw new ServiceException("Only Master Admins can manage admin accounts.");
        }
    }
}
