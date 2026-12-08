package tests.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import controller.ControllerServer;
import controller.PendingRequestRegistry;
import controller.VehicularCloudController;
import model.Job;
import model.RequestStatus;
import model.ServerResponse;
import model.SubmissionRequest;
import model.User;
import model.Vehicle;
import storage.DatabaseConfig;
import storage.DatabaseManager;
import storage.UserStorage;

/**
 * Milestone 6: accepted jobs and vehicles are stored in MySQL; rejected ones are not.
 * The waiting client is told ACCEPTED or REJECTED. Skips when the tunnel is down.
 */
@Tag("integration")
class DatabaseMilestoneTest {

    private static DatabaseConfig config;
    private static DatabaseManager database;

    private ControllerServer server;
    private VehicularCloudController controller;
    private String jobId;
    private String vehicleId;
    private String userEmail;

    @BeforeAll
    static void requireCloudMysql() {
        config = DatabaseConfig.load();
        assumeTrue(config != null, "database.properties is missing or disabled");
        database = new DatabaseManager(config);
        assumeTrue(database.testConnection(), "Start the SSH tunnel on 127.0.0.1:3307");
    }

    @BeforeEach
    void startServer() throws IOException {
        jobId = "junit-job-" + System.nanoTime();
        vehicleId = "junit-car-" + System.nanoTime();
        userEmail = "junit.user." + System.nanoTime() + "@example.com";
        controller = new VehicularCloudController("DB-T", "Database Test", config);
        server = new ControllerServer(0, new PendingRequestRegistry(), controller);
        server.start();
    }

    @AfterEach
    void cleanup() {
        if (server != null) {
            try {
                server.stop();
            } catch (IOException ignored) {
            }
        }
        try {
            deleteJob(jobId);
        } catch (SQLException ignored) {
        }
        try {
            deleteVehicle(vehicleId);
        } catch (SQLException ignored) {
        }
        try {
            deleteUser(userEmail);
        } catch (SQLException ignored) {
        }
    }

    @Tag("integration")
    @Test
    void acceptedJobIsStoredInMysql() {
        SubmissionRequest request = jobRequest(jobId);
        assertTrue(database.insertJob(request));
        assertTrue(jobExists(jobId));
        assertEquals(jobId, findLoadedJob(jobId).getJobId());
    }

    @Tag("integration")
    @Test
    void acceptedVehicleIsStoredInMysql() {
        SubmissionRequest request = vehicleRequest(vehicleId);
        assertTrue(database.insertVehicle(request));
        assertTrue(vehicleExists(vehicleId));
        assertEquals("Toyota", findLoadedVehicle(vehicleId).getMake());
    }

    @Tag("integration")
    @Test
    void controllerAcceptStoresJobAndTellsTheClient() throws Exception {
        SubmissionRequest request = jobRequest(jobId);
        try (TestClient client = connect()) {
            ServerResponse ack = client.send(request);
            assertEquals(RequestStatus.PENDING, ack.getStatus());

            ServerResponse decision = server.decide(request.getRequestId(), true);
            ServerResponse notified = client.readDecision();

            assertEquals(RequestStatus.ACCEPTED, decision.getStatus());
            assertEquals(RequestStatus.ACCEPTED, notified.getStatus());
            assertTrue(notified.getMessage().toLowerCase().contains("accepted"));
            assertTrue(jobExists(jobId));
            assertFalse(jobExists(jobId + "-missing"));
        }
    }

    @Tag("integration")
    @Test
    void controllerRejectDoesNotStoreJobAndTellsTheClient() throws Exception {
        SubmissionRequest request = jobRequest(jobId);
        try (TestClient client = connect()) {
            client.send(request);
            ServerResponse decision = server.decide(request.getRequestId(), false);
            ServerResponse notified = client.readDecision();

            assertEquals(RequestStatus.REJECTED, decision.getStatus());
            assertEquals(RequestStatus.REJECTED, notified.getStatus());
            assertTrue(notified.getMessage().toLowerCase().contains("rejected"));
            assertFalse(jobExists(jobId));
        }
    }

    // A database constraint failure must be reported as an error, not an acceptance.
    @Test
    void failedJobInsertReportsErrorToClient() throws Exception {
        // The controller was created before this insert, so only MySQL knows the ID exists.
        assertTrue(database.insertJob(jobRequest(jobId)));
        SubmissionRequest duplicate = jobRequest(jobId);
        try (TestClient client = connect()) {
            assertEquals(RequestStatus.PENDING, client.send(duplicate).getStatus());

            ServerResponse decision = server.decide(duplicate.getRequestId(), true);
            ServerResponse notified = client.readDecision();

            assertEquals(RequestStatus.ERROR, decision.getStatus());
            assertEquals(RequestStatus.ERROR, notified.getStatus());
            assertFalse(notified.getMessage().toLowerCase().contains("accepted"));
        }
    }

    @Tag("integration")
    @Test
    void controllerAcceptStoresVehicleAndTellsTheOwner() throws Exception {
        SubmissionRequest request = vehicleRequest(vehicleId);
        try (TestClient client = connect()) {
            ServerResponse ack = client.send(request);
            assertEquals(RequestStatus.PENDING, ack.getStatus());

            ServerResponse decision = server.decide(request.getRequestId(), true);
            ServerResponse notified = client.readDecision();

            assertEquals(RequestStatus.ACCEPTED, decision.getStatus());
            assertEquals(RequestStatus.ACCEPTED, notified.getStatus());
            assertTrue(notified.getMessage().toLowerCase().contains("accepted"));
            assertTrue(vehicleExists(vehicleId));
        }
    }

    @Tag("integration")
    @Test
    void controllerAccountIsStoredInMysql() {
        UserStorage storage = UserStorage.getInstance();
        assumeTrue(storage.useDatabaseForTesting(), "UserStorage did not stay on MySQL");
        assertTrue(storage.signUp("JUnit Controller", userEmail, "pass1234", true));
        assertTrue(userExists(userEmail));
        assertTrue(controllerFlagInDatabase(userEmail));
        assertTrue(storage.isController(userEmail));
        assertTrue(storage.emailExists(userEmail));
        User user = storage.signIn(userEmail, "pass1234");
        assertNotNull(user);
        assertEquals("JUnit Controller", user.getName());
        assertFalse(storage.signUp("Other", userEmail, "other"));
    }

    @Tag("integration")
    @Test
    void controllerRejectDoesNotStoreVehicleAndTellsTheOwner() throws Exception {
        SubmissionRequest request = vehicleRequest(vehicleId);
        try (TestClient client = connect()) {
            client.send(request);
            ServerResponse decision = server.decide(request.getRequestId(), false);
            ServerResponse notified = client.readDecision();

            assertEquals(RequestStatus.REJECTED, decision.getStatus());
            assertEquals(RequestStatus.REJECTED, notified.getStatus());
            assertTrue(notified.getMessage().toLowerCase().contains("rejected"));
            assertFalse(vehicleExists(vehicleId));
        }
    }

    private TestClient connect() throws IOException {
        return new TestClient(server.getPort());
    }

    private static SubmissionRequest jobRequest(String id) {
        return SubmissionRequest.forJob(
                new Job("client-junit", id, 5, "11-20-2026", 2, "11-10-2026",
                        "09:00 AM", "05:00 PM"),
                "JUnit Client", "junit.client@example.com");
    }

    private static SubmissionRequest vehicleRequest(String id) {
        return SubmissionRequest.forVehicle(
                new Vehicle(id, "Toyota", "Camry", 2020, "09:00", "17:00"),
                "owner-junit", 12.5, "JUnit Owner", "junit.owner@example.com");
    }

    private static Job findLoadedJob(String id) {
        for (DatabaseManager.JobData data : database.loadJobs()) {
            if (id.equals(data.job.getJobId())) {
                return data.job;
            }
        }
        throw new AssertionError("Job was not loaded from MySQL: " + id);
    }

    private static Vehicle findLoadedVehicle(String id) {
        for (DatabaseManager.VehicleData data : database.loadVehicles()) {
            if (id.equals(data.vehicle.getVehicleId())) {
                return data.vehicle;
            }
        }
        throw new AssertionError("Vehicle was not loaded from MySQL: " + id);
    }

    private static boolean jobExists(String id) {
        return exists("SELECT COUNT(*) FROM jobs WHERE job_id = ?", id);
    }

    private static boolean vehicleExists(String id) {
        return exists("SELECT COUNT(*) FROM vehicles WHERE vehicle_id = ?", id);
    }

    private static boolean userExists(String email) {
        return exists("SELECT COUNT(*) FROM users WHERE email = ?", email);
    }

    private static boolean controllerFlagInDatabase(String email) {
        return exists("SELECT COUNT(*) FROM users WHERE email = ? AND is_controller = 1", email);
    }

    private static boolean exists(String sql, String id) {
        try (Connection conn = connection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        } catch (SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void deleteJob(String id) throws SQLException {
        if (id == null) {
            return;
        }
        try (Connection conn = connection();
             PreparedStatement stmt = conn.prepareStatement("DELETE FROM jobs WHERE job_id = ?")) {
            stmt.setString(1, id);
            stmt.executeUpdate();
        }
    }

    private static void deleteVehicle(String id) throws SQLException {
        if (id == null) {
            return;
        }
        try (Connection conn = connection();
             PreparedStatement stmt = conn.prepareStatement("DELETE FROM vehicles WHERE vehicle_id = ?")) {
            stmt.setString(1, id);
            stmt.executeUpdate();
        }
    }

    private static void deleteUser(String email) throws SQLException {
        if (email == null) {
            return;
        }
        try (Connection conn = connection();
             PreparedStatement stmt = conn.prepareStatement("DELETE FROM users WHERE email = ?")) {
            stmt.setString(1, email);
            stmt.executeUpdate();
        }
    }

    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(config.getJdbcUrl(), config.getUser(), config.getPassword());
    }

    private static final class TestClient implements AutoCloseable {
        private final Socket socket;
        private final ObjectOutputStream out;
        private final ObjectInputStream in;

        private TestClient(int port) throws IOException {
            socket = new Socket("127.0.0.1", port);
            socket.setSoTimeout(8000);
            out = new ObjectOutputStream(socket.getOutputStream());
            out.flush();
            in = new ObjectInputStream(socket.getInputStream());
        }

        private ServerResponse send(SubmissionRequest request) throws Exception {
            out.writeObject(request);
            out.flush();
            return (ServerResponse) in.readObject();
        }

        private ServerResponse readDecision() throws Exception {
            return (ServerResponse) in.readObject();
        }

        @Override
        public void close() throws IOException {
            socket.close();
        }
    }
}
