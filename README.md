# Vehicular Cloud Real-Time System

VCRTS is a Java Swing application for submitting computing jobs and registering vehicles that provide computing resources. The VC Controller reviews each submission and accepts or rejects it. The project was developed by Joshua, Sajid, Brian, Jakub, and Piotr.

## How it works

1. A user signs in and submits a job or vehicle registration.
2. The client sends the request over a socket to the Controller server and receives an acknowledgement.
3. The Controller reviews the request and selects Accept or Reject.
4. An accepted request is saved before the Controller reports success. A rejected request is not saved. The requester receives the final decision.
5. Accepted jobs can be displayed in the schedule. Lower priority numbers are scheduled first; jobs with equal priority retain their submission order.

## Requirements

- Java 17 and Maven.
- Access to the team's MySQL server and a graphical desktop environment.

Maven downloads the project's dependencies, including MySQL Connector/J. The application entry point is `Main.java`.

## Database setup

Start the team's SSH tunnel on the computer running the app and keep it open. Create a `database.properties` file in the project root with your MySQL credentials:


```properties
db.enabled=true
db.host=127.0.0.1
db.port=3307
db.name=SWE Database
db.user=YOUR_MYSQL_USERNAME
db.password=YOUR_MYSQL_PASSWORD
```

The configuration file is ignored by Git; keep your credentials and SSH private key private.

The SQL setup script is `database/vcrts_schema.sql`. Coordinate with the team before applying it to an existing database. If database configuration is missing or disabled, the application uses local text files.

## Build and run

From the project root, compile with:

```bash
mvn compile
```

Open the project as a Maven project in VS Code or IntelliJ and run `Main.java` with the project root as the working directory. For separate windows, start the Controller window first, then open a user window on the same computer.

Use **Controller Access** to sign in or set up the Controller account, and use the user portal for a client or vehicle owner. Submit a request in the user window, then accept or reject it from the Controller screen.

## Tests

Run the JUnit tests from the project root:

```bash
mvn test
```

Tests tagged as unit or integration tests can also be selected with:

```bash
mvn test -Dgroups=unit
mvn test -Dgroups=integration
```

Database integration tests insert and delete test records. Use a dedicated test schema; these tests skip if MySQL is not configured or reachable.

## Project layout

- `model/` — jobs, vehicles, requests, responses, and related models.
- `gui/` — Swing screens for users and the Controller.
- `controller/` and `network/` — request review and socket communication.
- `storage/` and `database/` — MySQL and local file storage, plus the schema script.
- `scheduling/` — priority scheduling and result calculations.
- `tests/` — JUnit unit and integration tests.
