package storage;

import model.User;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.*;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

//User account storage with MySQL support
public class UserStorage {

    //Single instance
    private static UserStorage instance;

    //Store users by lowercase email
    private Map<String, User> users;

    //Fallback text file for tests
    private Path filePath;
    
    //Database config
        private DatabaseConfig dbConfig;
    private boolean useDatabase;

    private UserStorage() {
        users = new HashMap<String, User>();
        filePath = Paths.get("users.txt");
        
        //Try to load database
        dbConfig = DatabaseConfig.load();
           useDatabase = (dbConfig != null);
        
        if (useDatabase) {
            System.out.println("UserStorage using MySQL database");
                 } else {
                 System.out.println("UserStorage using text file (database.properties not found)");
    }
        
        loadUsers();
             }

    //Get the single instance
    public static UserStorage getInstance() {
        if (instance == null) {
            instance = new UserStorage();
        }
        return instance;
    }

    //Tests call this so not to use the real users.txt
    public void useFileForTesting(Path path) {
        filePath = path;
          useDatabase = false;
            users = new HashMap<String, User>();
        loadUsers();
    }

    //Tests call this to use MySQL when database.properties is present.
    public boolean useDatabaseForTesting() {
        filePath = Paths.get("users.txt");
        dbConfig = DatabaseConfig.load();
        useDatabase = (dbConfig != null);
        users = new HashMap<String, User>();
        if (!useDatabase) {
            return false;
        }
        loadUsers();
        return useDatabase;
    }
    
    //Get the controller email from MySQL, or null if none exists
    public String getControllerEmail() {
        if (useDatabase) {
            String sql = "SELECT email FROM users WHERE is_controller = 1 LIMIT 1";
            try (Connection conn = getConnection();
                        Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery(sql)) {
                if (rs.next()) {
                    return normalizeEmail(rs.getString("email"));
                }
            } catch (SQLException ex) {
                System.err.println("Could not get controller email: " + ex.getMessage());
            }
            return null;
        }
        return readControllerEmailFromFile();
    }

    //Sign up a new user
    public boolean signUp(String name, String email, String password) {
        return signUp(name, email, password, false);
                }
    
    //Sign up a new user with controller flag
                  public boolean signUp(String name, String email, String password, boolean isController) {
        String key = normalizeEmail(email);
                if (key.isEmpty() || users.containsKey(key)) {
            return false;
        }

        String passwordHash = User.hashPassword(password);
        User newUser = new User(name, key, passwordHash);

        if (useDatabase) {
            if (!saveUserToDatabase(key, name, passwordHash, isController)) {
                return false;
            }
            users.put(key, newUser);
            return true;
        }

        users.put(key, newUser);
        saveUsers();
        if (isController && !writeControllerEmail(key)) {
            users.remove(key);
            saveUsers();
            return false;
        }
        return true;
            }

    //Sign in existing user
    public User signIn(String email, String password) {
        User user = users.get(normalizeEmail(email));
        if (user == null) {
            return null;
        }
        if (user.checkPassword(password)) {
            return user;
        }
        return null;
    }

    //Check if email is registered
    public boolean emailExists(String email) {
        return users.containsKey(normalizeEmail(email));
    }

    //Get total users
    public int getTotalUsers() {
        return users.size();
    }

    //Clear all users (for testing)
    public void clearAllUsers() {
        users.clear();
        saveUsers();
    }

    private String normalizeEmail(String email) {
        if (email == null) {
            return "";
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    //Read saved accounts from database or file
    private void loadUsers() {
        if (useDatabase) {
            loadUsersFromDatabase();
        } else {
            loadUsersFromFile();
                  }
    }
    
    //Load users from MySQL
               private void loadUsersFromDatabase() {
        String sql = "SELECT email, name, password_hash FROM users";
        
                   try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            
            while (rs.next()) {
                String email = normalizeEmail(rs.getString("email"));
                         String name = rs.getString("name");
                String passwordHash = rs.getString("password_hash");
                
                if (!email.isEmpty() && !passwordHash.isEmpty()) {
                    users.put(email, new User(name, email, passwordHash));
                }
                       }
            
            migrateFileAccounts();
            System.out.println("[DATABASE] Loaded " + users.size() + " users");
            
        } catch (SQLException ex) {
            System.err.println("Could not load users from database: " + ex.getMessage());
            // Stay on the file for this run. Leaving database mode on would
            // sign people in from the file and then fail later MySQL writes.
            useDatabase = false;
            loadUsersFromFile();
        }
             }
    
    //Load users from text file (fallback)
    private void loadUsersFromFile() {
        if (filePath == null || !Files.exists(filePath)) {
            return;
        }
        try (BufferedReader reader = Files.newBufferedReader(filePath)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = parseAccountLine(line);
                if (parts != null) {
                    users.put(parts[0], new User(parts[1], parts[0], parts[2]));
                }
            }
        } catch (IOException ex) {
            System.err.println("Could not read saved accounts: " + ex.getMessage());
        }
    }

    //Save one user to database
    private boolean saveUserToDatabase(String email, String name, String passwordHash, boolean isController) {
        String sql = "INSERT INTO users (email, name, password_hash, is_controller) " +
                     "VALUES (?, ?, ?, ?)";
        
                  try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            stmt.setString(1, email);
            stmt.setString(2, name);
               stmt.setString(3, passwordHash);
            stmt.setInt(4, isController ? 1 : 0);
            stmt.executeUpdate();
            
            System.out.println("[DATABASE] Created user: " + email + (isController ? " (controller)" : ""));
            return true;
            
               } catch (SQLException ex) {
            System.err.println("Could not save user to database: " + ex.getMessage());
            return false;
        }
            }
    
    //Rewrite the whole account file after a sign up or a test reset (file fallback)
    private void saveUsers() {
        if (filePath == null) {
            return;
        }
        try {
            Path parent = filePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (BufferedWriter writer = Files.newBufferedWriter(filePath)) {
                for (User user : users.values()) {
                    writer.write(user.toFileLine());
                    writer.newLine();
                }
            }
        } catch (IOException ex) {
            System.err.println("Could not save accounts: " + ex.getMessage());
        }
    }

    // Copy accounts that only exist in users.txt into MySQL once the database is up.
    private void migrateFileAccounts() {
        if (filePath == null || !Files.exists(filePath)) {
            return;
        }
        String controllerEmail = readControllerEmailFromFile();
        try (BufferedReader reader = Files.newBufferedReader(filePath)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = parseAccountLine(line);
                if (parts == null || users.containsKey(parts[0])) {
                    continue;
                }
                if (saveUserToDatabase(parts[0], parts[1], parts[2], parts[0].equals(controllerEmail))) {
                    users.put(parts[0], new User(parts[1], parts[0], parts[2]));
                }
            }
        } catch (IOException ex) {
            System.err.println("Could not migrate saved accounts: " + ex.getMessage());
        }
    }

    // users.txt lines are email|name|passwordHash. Quote "|" so this is a literal pipe.
    private String[] parseAccountLine(String line) {
        if (line == null || line.isBlank()) {
            return null;
        }
        String[] parts = line.split(Pattern.quote("|"), 3);
        if (parts.length < 3) {
            return null;
        }
        String email = normalizeEmail(parts[0]);
        String name = parts[1] == null ? "" : parts[1].trim();
        String passwordHash = parts[2] == null ? "" : parts[2].trim();
        if (email.isEmpty() || name.isEmpty() || passwordHash.isEmpty()) {
            return null;
        }
        return new String[] { email, name, passwordHash };
    }

    private Path controllerPath() {
        if (filePath == null) {
            return Paths.get("controller.txt");
        }
        Path parent = filePath.toAbsolutePath().getParent();
        if (parent != null) {
            return parent.resolve("controller.txt");
        }
        return Paths.get("controller.txt");
    }

    private String readControllerEmailFromFile() {
        try {
            Path path = controllerPath();
            if (!Files.exists(path)) {
                return null;
            }
            String email = Files.readString(path).trim().toLowerCase(Locale.ROOT);
            return email.isEmpty() ? null : email;
        } catch (IOException ex) {
            return null;
        }
    }

    private boolean writeControllerEmail(String email) {
        try {
            Path path = controllerPath();
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(path, email);
            return true;
        } catch (IOException ex) {
            System.err.println("Could not save the controller account: " + ex.getMessage());
            return false;
        }
    }
    
    //Get database connection
             private Connection getConnection() throws SQLException {
        String encodedName = dbConfig.getDatabaseName().replace(" ", "%20");
           String url = "jdbc:mysql://" + dbConfig.getHost() + ":" + dbConfig.getPort() + "/" + encodedName
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";
        return DriverManager.getConnection(url, dbConfig.getUser(), dbConfig.getPassword());
          }
    
    //Check if an email is the controller
    public boolean isController(String email) {
        if (useDatabase) {
            String sql = "SELECT is_controller FROM users WHERE email = ?";
            try (Connection conn = getConnection();
                 PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, normalizeEmail(email));
                ResultSet rs = stmt.executeQuery();
                if (rs.next()) {
                    return rs.getInt("is_controller") == 1;
                }
            } catch (SQLException ex) {
                System.err.println("Could not check controller status: " + ex.getMessage());
            }
            return false;
        }
        String saved = readControllerEmailFromFile();
        return saved != null && saved.equals(normalizeEmail(email));
    }
}
