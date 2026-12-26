# Course Registration System

A Java console app for registering students in courses, backed by MySQL.

## Features

- **Admins** manage students, courses, grades and other admins (3 admin levels)
- **Students** enroll in courses, check waitlist positions, and view grades and GPA
- Full courses fill up from a **waitlist** and a **priority queue** (most credits first)
- Students get a **notification** when they're moved into a course
- Removed courses are **archived**, so past grades are kept
- Type `cancel` at any prompt to go back

## Tech

Java 21 · MySQL · JDBC · javax.mail

## Getting started

1. **Start MySQL.** Use [USBWebserver](https://www.usbwebserver.net/), XAMPP or any MySQL server.
   If you put the `USBWebserver` folder inside the project folder, the app starts it for you.
2. **Create the config.** Copy `config.properties.example`, rename it `config.properties`, and fill in your MySQL login.
3. **Run it.** Double-click `start.bat`, or run `app.Main` in VS Code.

The app creates the database and tables on first run, then asks you to create the first admin.
For demo data, run `sql/sample_data.sql` in phpMyAdmin.

To run the tests (no database needed): `test.bat`

## Project structure

```
src/
  app/      menus and console input/output
  model/    core classes (User, Student, Course, Enrollment...)
  service/  business rules
  db/       database access (DAOs) and setup
  util/     config, hashing, validation, email
test/       model tests
sql/        sample data and reset script
lib/        MySQL and mail jars
```

Flow: **menus → services → DAOs → MySQL**

## OOP concepts

| Concept | Example |
|---|---|
| Encapsulation | `Course` keeps its lists private and only changes them through `admit()` and `remove()` |
| Inheritance | `Admin` and `StudentUser` extend `User`; every menu extends `Menu` |
| Polymorphism | The login `switch` opens the right menu for an `Admin` or a `StudentUser` |
| Abstraction | `abstract class User`, `abstract class Menu`, `interface Repository<T, K>` |

## Data structures

| Structure | Used for |
|---|---|
| `LinkedList` | Students enrolled in a course |
| `Queue` | Waitlist (first come, first served) |
| `PriorityQueue` | Priority list (most credits earned first) |
| `Stack` | Undo last registration |
