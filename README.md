# Course Registration System

A console (terminal) course registration system in Java, backed by MySQL. Admins manage students, courses, enrollment queues and grades; students register for courses, follow their waitlist position and see their grades and GPA.

Originally an OOP group project that saved its data in `.dat` files. Rebuilt by Shanaldo Carty.

## Menus

**Main menu:** Admin Menu, Student Menu, Forgot Password, Exit

**Admin Menu**
- *Student options:* add, remove, modify, display all, view details (with GPA and credits)
- *Course options:* add, remove, modify, enroll a student, undo the last registration, display all, view details, remove a student from a course / waitlist / priority queue, view the waitlist / priority list, view archived (removed) courses
- *Grade options:* view grades for a course, enter grades (score per grading component, weighted automatically), modify a grade, view a student's grades and GPA
- *Admin options:* add, remove, modify, display all, view details. Admin levels: 1 Admin, 2 Senior Admin (can view admins), 3 Master Admin (can manage admins)

**Student Menu:** enroll, view enrolled courses, display all courses, undo last registration, remove a course, view completed / failed courses, personal details, grades and GPA, waitlist positions, priority queue positions, notifications

**Cancelling:** type `cancel` at any prompt to stop what you're doing and go back to the menu. Nothing is saved, because every action saves only after all its questions are answered.

## Setup

1. **MySQL.** Keep the `USBWebserver v8.6` folder inside the project folder. When the program starts, it launches USBWebserver automatically if MySQL isn't already running (from VS Code, `start.bat` or `run.bat`). Any other MySQL server works too, if you start it yourself. The program creates the `course_registration` database and all its tables when it starts, so there's no SQL to run by hand. Optionally, run `sql/sample_data.sql` afterwards for demo courses. `sql/reset_database.sql` wipes everything if you ever want to start fresh.
2. **JDBC driver.** Put the MySQL Connector/J jar (e.g. `mysql-connector-j-8.0.33.jar`) in the `lib` folder, next to the two `javax.mail` jars.
3. **Config.** `config.properties` holds the database login, and the email login used for password-reset codes. It's git-ignored, so passwords never reach GitHub. `config.properties.example` is a template. With `mail.enabled=false`, reset codes are printed in the terminal instead of emailed.
4. **Run.**
   - Tests: `test.bat` compiles everything and runs `test/ModelTests.java` (47 checks on the model classes; no database needed).
   - Easiest (Windows): double-click `start.bat`. It starts USBWebserver if MySQL isn't already running, waits until MySQL is ready, then compiles and runs the program. It expects the `USBWebserver v8.6` folder next to it.
   - VS Code: open this folder, then run `app.Main`. It runs in the integrated terminal, so passwords can be typed hidden.
   - Command line (Windows): `build.bat`, then `run.bat`.
5. **First launch.** If there are no admins yet, the program asks you to create the Master Admin. Students added by an admin log in with their student ID as both username and password, and must choose a new password straight away.

## How the code is organised

```
src/
  app/       Menus (console): Menu (abstract) -> MainMenu, AdminMenu, StudentMenu,
             AdminSection (abstract) -> Student/Course/Grade/AdminManagementMenu;
             Main (start-up), ConsoleIO (input/output), Reports (shared tables)
  model/     The OOP core: User (abstract) -> Admin, StudentUser; Student; Course (with its
             LinkedList, Queue and PriorityQueue); QueueEntry; RegistrationHistory (Stack);
             GradingComponent; Enrollment; EnrollmentStatus; ValidationException
  service/   Rules that need the database: Auth, PasswordReset, Student, Course,
             Registration, Grade, Admin services
  db/        Repository<T, K> interface; DAOs (one per table group) hold all the SQL;
             DatabaseSetup creates the database/tables; Database handles transactions
  util/      Config, SecurityUtil (hashing), Validators, GradeScale, EmailUtil
test/        ModelTests - 47 checks on the model classes (run test.bat; no database needed)
sql/         schema.sql (reference), sample_data.sql, reset_database.sql
```

Each layer only talks to the one below it: **menus -> services -> DAOs -> MySQL**, and every layer uses the **model** objects.

## OOP design

### Class structure

```
            User  (abstract, sealed)                       Menu  (abstract)
          /      \                                     /    |    \       \
      Admin    StudentUser                       MainMenu AdminMenu StudentMenu  AdminSection (abstract)
   (level +                                                                    /     |      |      \
    permissions)                                                   StudentMgmt CourseMgmt GradeMgmt AdminMgmt

  Course ----- LinkedList<Student>         enrolled         Repository<T, K>  (interface)
         \---- PriorityQueue<QueueEntry>   priority queue        /       |       \
          \--- Queue<QueueEntry>           waitlist        StudentDAO  CourseDAO  UserDAO
  QueueEntry implements Comparable<QueueEntry>
  Student implements Comparable<Student>
  RegistrationHistory ----- Stack<Enrollment>
```

### The four pillars, and where to find them

| Pillar | Where | What to say |
|---|---|---|
| **Encapsulation** | `Student`, `Course`, `GradingComponent`, `Admin` | Fields are private. Constructors and setters reject bad data with a `ValidationException`, so an invalid object can't exist. `Course` hides its LinkedList and queues: outside code can only change them through `admit`, `remove` and `promoteNext`, and only ever reads copies. |
| **Inheritance** | `User` -> `Admin`, `StudentUser`; `Menu` -> every menu; `AdminSection` -> the four admin sections | Shared code is written once in the parent: login details in `User`, the menu loop in `Menu`, services and "is there anything yet?" checks in `AdminSection`. |
| **Polymorphism** | `User.describe()` / `getRole()`; `Menu.title()` / `exitLabel()`; the login `switch` in `MainMenu` | One variable of the parent type runs the subclass's own version. After login, `switch (user) { case Admin a -> ...; case StudentUser s -> ... }` opens the right menu. |
| **Abstraction** | `abstract class User`, `abstract class Menu`, `interface Repository<T, K>` | Callers use what something does, not how. Any DAO has `findById`, `findAll`, `insert`, `update` and `delete`. Every menu has `run()`. |

### Data structures (as in the original project, improved)

| Structure | Where | Why |
|---|---|---|
| `LinkedList<Student>` | `Course.enrolled` | Students holding a seat, in the order they got it. |
| `Queue<QueueEntry>` | `Course.waitlist` | First come, first served: `poll()` gives whoever waited longest. |
| `PriorityQueue<QueueEntry>` | `Course.priorityQueue` | `poll()` gives the highest priority, using `QueueEntry.compareTo`: **most credits earned first** (closest to graduating), then earliest request. The original sorted by student ID, which had nothing to do with priority. |
| `Stack<Enrollment>` | `RegistrationHistory` | Undo is Last In, First Out: `pop()` gives the latest registration. |

**How the structures and MySQL work together:** MySQL keeps the data safe between runs. For each change, `RegistrationService` (1) loads the course's roster into the `Course` object's structures, (2) lets the `Course` decide (`admit`, `remove`, `promoteNext`), then (3) saves the result. All three steps run in one transaction with the course row locked.

**A detail worth knowing:** looping over a `PriorityQueue` does **not** give sorted order; only `poll()` does. `Course.getPriorityQueueInOrder()` sorts a copy before showing positions. That's why the original project showed wrong priority-queue positions.

### Other design points

- **Removed courses are archived, not erased.** A course can't be removed while anyone is enrolled or waiting. When it is removed, a snapshot of it and its whole history are copied to `archived_courses` / `archived_enrollments` in the same transaction. Archived grades still show on transcripts and count towards GPA, and archived passes still count as prerequisites, but they can't be edited. Adding the same course ID again later creates a brand-new course.
- **Students are notified when they move up.** When a seat opens and a waiting student is enrolled, a message is saved for them. It appears as soon as they next log in, and under Student Menu > View Notifications. (`Menu.onOpen()` is a hook method that `StudentMenu` overrides to show it.)
- **Prerequisites can be created later.** A course's prerequisites don't have to exist yet, so a chain of courses can be added in any order. The program reminds you which are missing, and `Display All Courses` marks them with `*`. Only loops are refused (e.g. A requires B and B requires A).
- **One grade scale** (`GradeScale`) for entering grades, changing grades, pass/fail and GPA. C (55%) or better passes. GPA is weighted by course credits.
- **Security:** salted PBKDF2 password hashing, 5 failed logins lock the account for 30 minutes (stored in the database), hidden password input where the terminal supports it, and reset codes that are hashed, expire after 10 minutes and allow 5 tries.
- **Cancel anywhere:** typing `cancel` at a prompt throws a `CancelledException` that takes you back to the menu. Nothing is saved, because each action only saves at the end.

## Bugs fixed from the original version

| Old behaviour | Now |
|---|---|
| Password reset always failed: the password was hashed before the strength check | Hashed once, after validation |
| Two login accounts per student (one by name, one by ID) | One account; the username is the student ID |
| Two grade scales; changing a grade to "A+" marked the student as failed | One scale everywhere; letter and pass/fail always follow the percentage |
| Grading pulled waitlisted students into the course mid-grading, so they were graded in a session they had just joined | Graded students free their seats, and the waiting students move up only after all the grades are saved |
| Admin edits weren't saved | Saved to the database immediately |
| Waitlists were stored twice (`courses.dat` and per-course files), so the copies drifted apart | Stored once, in MySQL |
| Priority queue "positions" weren't the real order | Positions come from the actual queue order |
| Several `new Scanner(System.in)` calls swallowed input | One shared Scanner |
| Gmail app password and default admin password were hard-coded | Moved to `config.properties`; the first admin is created on first run |
