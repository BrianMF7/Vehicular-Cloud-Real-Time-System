# Vehicular Cloud Real-Time System

Created by Brian, Joshua, Jakub, Sajid, and Pitor which allows vehicle owners to rent out cars and clients submit jobs. The VC Controller reviews each request.

## How it works

1. Sign in as a user or as the controller.
2. A vehicle owner or client fills out a form and submits it.
3. The request goes over a server.
4. The server sends an notifications.
5. The controller Accepts or Rejects the request.
6. Accept saves the job or car in MySQL while reject doesn't save it.
7. The client is told whether the request was accepted or rejected.

Accounts, accepted jobs, and accepted vehicles are stored in the `SWE Database` schema.

## Run

1. Start the SSH tunnel to MySQL (`3307`).
2. Put your local login in `database.properties`. That file is not committed.
3. Run `Main` in IntelliJ.
4. If you open two windows, start the controller window first, then the client window.

Database connection is separate by uses MYSQL and Workbench.
