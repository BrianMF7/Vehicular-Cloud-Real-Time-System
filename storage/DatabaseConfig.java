package storage;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * This loads database data from database.properties.
 * This never commit database.properties to GitHub.
 */
public class DatabaseConfig {

    private final String host;
     private final int port;
    private final String databaseName;
     private final String user;
    private final String password;
    private final boolean enabled;

    private DatabaseConfig(String host, int port, String databaseName, String user, String password, boolean enabled) {
        this.host = host;
           this.port = port;
           this.databaseName = databaseName;
        this.user = user;
        this.password = password;
        this.enabled = enabled;
    }

    /**
     * This load from database.properties if it exists.
     * Returns null if the file is missing or db.enabled=false.
     */
    public static DatabaseConfig load() {
        if (!Files.exists(Paths.get("database.properties"))) {
            return null;
        }

        Properties props = new Properties();
                try (InputStream input = new FileInputStream("database.properties")) {
            props.load(input);

            boolean enabled = Boolean.parseBoolean(props.getProperty("db.enabled", "true"));
                 if (!enabled) {
                return null;
            }

            String host = props.getProperty("db.host", "127.0.0.1");
            int port = Integer.parseInt(props.getProperty("db.port", "3307"));
            String dbName = props.getProperty("db.name", "SWE Database");
                 String user = props.getProperty("db.user");
            String password = props.getProperty("db.password");

                  if (user == null || user.trim().isEmpty()) {
                System.err.println("Database user is missing in database.properties");
                return null;
            }

            return new DatabaseConfig(host, port, dbName, user, password, true);

        } catch (IOException | NumberFormatException ex) {
            System.err.println("Could not load database.properties: " + ex.getMessage());
            return null;
        }
    }

    public String getHost() {
             return host;
           }

             public int getPort() {
        return port;
    }

    public String getDatabaseName() {
        return databaseName;
           }

    public String getUser() {
        return user;
             }

    public String getPassword() {
        return password;
        }

    public boolean isEnabled() {
             return enabled;
         }

    /**
     * JDBC URL with the database name URL-encoded.
     * "SWE Database" becomes "SWE%20Database".
     */
    public String getJdbcUrl() {
        String encodedName = databaseName.replace(" ", "%20");
        return "jdbc:mysql://" + host + ":" + port + "/" + encodedName
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
    }
}
