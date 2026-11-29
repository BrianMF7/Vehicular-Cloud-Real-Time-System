package storage;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import model.Job;
import model.SubmissionRequest;
import model.Vehicle;

/**
 * Saves accepted jobs and vehicles to MySQL.
 * Also loads them back on startup.
 */
public class DatabaseManager {

    private final DatabaseConfig config;

    public DatabaseManager(DatabaseConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("Database config is required.");
        }
        this.config = config;
    }

    /**
     * Insert an accepted job into the jobs table.
     * Returns false if the insert fails.
     */
    public boolean insertJob(SubmissionRequest request) {
        if (request == null || request.getJob() == null) {
            return false;
        }

        Job job = request.getJob();
        String sql = "INSERT INTO jobs "
                + "(job_id, request_id, client_id, requester_name, requester_email, "
                + "duration_hours, priority, availability_date, availability_time, "
                + "deadline_date, deadline_time, submitted_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            long millis = request.getSubmittedAtMillis() > 0
                    ? request.getSubmittedAtMillis()
                    : System.currentTimeMillis();

            stmt.setString(1, job.getJobId());
            stmt.setString(2, request.getRequestId());
            stmt.setString(3, job.getClientId());
            stmt.setString(4, request.getRequesterName());
            stmt.setString(5, request.getRequesterEmail());
            stmt.setInt(6, job.getEstimatedDuration());
            stmt.setInt(7, job.getPriority());
            stmt.setString(8, job.getAvailability());
            stmt.setString(9, job.getStartTime());
            stmt.setString(10, job.getDeadline());
            stmt.setString(11, job.getEndTime());
            stmt.setTimestamp(12, new Timestamp(millis));

            stmt.executeUpdate();
            System.out.println("[DATABASE] Inserted job: " + job.getJobId());
            return true;

        } catch (SQLException ex) {
            System.err.println("Could not insert job: " + ex.getMessage());
            ex.printStackTrace();
            return false;
        }
    }

    /**
     * Insert an accepted vehicle into the vehicles table.
     * Returns false if the insert fails.
     */
    public boolean insertVehicle(SubmissionRequest request) {
        if (request == null || request.getVehicle() == null) {
            return false;
        }

        Vehicle vehicle = request.getVehicle();
        String sql = "INSERT INTO vehicles "
                + "(vehicle_id, request_id, owner_id, requester_name, requester_email, "
                + "make, model, model_year, arrival_time, departure_time, "
                + "compute_power, submitted_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            long millis = request.getSubmittedAtMillis() > 0
                    ? request.getSubmittedAtMillis()
                    : System.currentTimeMillis();

            stmt.setString(1, vehicle.getVehicleId());
            stmt.setString(2, request.getRequestId());
            stmt.setString(3, request.getOwnerId());
            stmt.setString(4, request.getRequesterName());
            stmt.setString(5, request.getRequesterEmail());
            stmt.setString(6, vehicle.getMake());
            stmt.setString(7, vehicle.getModel());
            stmt.setInt(8, vehicle.getYear());
            stmt.setString(9, vehicle.getArrivalTime());
            stmt.setString(10, vehicle.getDepartureTime());
            stmt.setDouble(11, request.getComputePower());
            stmt.setTimestamp(12, new Timestamp(millis));

            stmt.executeUpdate();
            System.out.println("[DATABASE] Inserted vehicle: " + vehicle.getVehicleId());
            return true;

        } catch (SQLException ex) {
            System.err.println("Could not insert vehicle: " + ex.getMessage());
            ex.printStackTrace();
            return false;
        }
    }

    /**
     * Container for job data loaded from the database.
     */
    public static class JobData {
        public final Job job;
        public final String requesterName;
        public final String requesterEmail;

        public JobData(Job job, String requesterName, String requesterEmail) {
            this.job = job;
            this.requesterName = requesterName;
            this.requesterEmail = requesterEmail;
        }
    }

    /**
     * Load all jobs from the database in acceptance order.
     */
    public List<JobData> loadJobs() {
        List<JobData> result = new ArrayList<>();
        String sql = "SELECT job_id, client_id, requester_name, requester_email, "
                + "duration_hours, priority, availability_date, availability_time, "
                + "deadline_date, deadline_time FROM jobs ORDER BY accepted_at";

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                String jobId = rs.getString("job_id");
                String clientId = rs.getString("client_id");
                String requesterName = rs.getString("requester_name");
                String requesterEmail = rs.getString("requester_email");
                int duration = rs.getInt("duration_hours");
                int priority = rs.getInt("priority");
                String availDate = rs.getString("availability_date");
                String availTime = rs.getString("availability_time");
                String deadlineDate = rs.getString("deadline_date");
                String deadlineTime = rs.getString("deadline_time");

                Job job = new Job(clientId, jobId, duration, deadlineDate, priority,
                        availDate, availTime, deadlineTime);
                result.add(new JobData(job, requesterName, requesterEmail));
            }

        } catch (SQLException ex) {
            System.err.println("Could not load jobs: " + ex.getMessage());
        }

        return result;
    }

    /**
     * Container for vehicle data loaded from the database.
     */
    public static class VehicleData {
        public final Vehicle vehicle;
        public final double computePower;
        public final String ownerId;
        public final String requesterEmail;

        public VehicleData(Vehicle vehicle, double computePower, String ownerId, String requesterEmail) {
            this.vehicle = vehicle;
            this.computePower = computePower;
            this.ownerId = ownerId;
            this.requesterEmail = requesterEmail;
        }
    }

    /**
     * Load all vehicles from the database with their associated data.
     */
    public List<VehicleData> loadVehicles() {
        List<VehicleData> result = new ArrayList<>();
        String sql = "SELECT vehicle_id, make, model, model_year, arrival_time, departure_time, "
                + "compute_power, owner_id, requester_email FROM vehicles ORDER BY accepted_at";

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                String vehicleId = rs.getString("vehicle_id");
                String make = rs.getString("make");
                String model = rs.getString("model");
                int year = rs.getInt("model_year");
                String arrival = rs.getString("arrival_time");
                String departure = rs.getString("departure_time");
                double compute = rs.getDouble("compute_power");
                String ownerId = rs.getString("owner_id");
                String email = rs.getString("requester_email");

                Vehicle vehicle = new Vehicle(vehicleId, make, model, year, arrival, departure);
                result.add(new VehicleData(vehicle, compute, ownerId, email));
            }

        } catch (SQLException ex) {
            System.err.println("Could not load vehicles: " + ex.getMessage());
        }

        return result;
    }

    /**
     * Open a connection to the cloud MySQL database.
     * The tunnel must be running if using 127.0.0.1:3307.
     */
    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(
                config.getJdbcUrl(),
                config.getUser(),
                config.getPassword()
        );
    }

    /**
     * Test the connection. Returns true if MySQL is reachable.
     */
    public boolean testConnection() {
        try (Connection conn = getConnection()) {
            return conn != null && !conn.isClosed();
        } catch (SQLException ex) {
            System.err.println("Database connection test failed: " + ex.getMessage());
            return false;
        }
    }
}