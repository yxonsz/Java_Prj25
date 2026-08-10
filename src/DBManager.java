import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class DBManager {
    private static final String URL = "jdbc:mysql://127.0.0.1:3306/washerdb?serverTimezone=Asia/Seoul&characterEncoding=UTF-8";
    private static final String USER = "root";
    private static final String PASSWORD = "";

    private static final Map<Integer, List<ReservationEntry>> MEMORY_RESERVATIONS = new ConcurrentHashMap<>();
    private static final Map<String, String> USERS = new ConcurrentHashMap<>();
    private static final List<String> COMPLETED_HISTORY = new ArrayList<>();

    static {
        USERS.put("admin", "admin123");
        USERS.put("guest", "guest123");
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            System.out.println("MySQL 드라이버를 찾지 못했습니다. 메모리 모드로 동작합니다.");
        }
    }

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    private static boolean databaseAvailable() {
        try (Connection ignored = getConnection()) {
            return true;
        } catch (SQLException e) {
            return false;
        }
    }

    private static void ensureSchema() {
        if (!databaseAvailable()) {
            return;
        }

        String reservationsSql = "CREATE TABLE IF NOT EXISTS reservations ("
                + "id INT AUTO_INCREMENT PRIMARY KEY,"
                + "machine_number INT NOT NULL,"
                + "start_time DATETIME NOT NULL,"
                + "end_time DATETIME NOT NULL,"
                + "user_name VARCHAR(100) NOT NULL"
                + ")";

        String usersSql = "CREATE TABLE IF NOT EXISTS users ("
                + "id INT AUTO_INCREMENT PRIMARY KEY,"
                + "user_name VARCHAR(100) NOT NULL UNIQUE,"
                + "password VARCHAR(255) NOT NULL"
                + ")";

        String historySql = "CREATE TABLE IF NOT EXISTS completed_history ("
                + "id INT AUTO_INCREMENT PRIMARY KEY,"
                + "user_name VARCHAR(100) NOT NULL,"
                + "history_text VARCHAR(255) NOT NULL,"
                + "created_at DATETIME DEFAULT CURRENT_TIMESTAMP"
                + ")";

        try (Connection conn = getConnection()) {
            try (PreparedStatement p = conn.prepareStatement(reservationsSql)) {
                p.executeUpdate();
            }
            try (PreparedStatement p = conn.prepareStatement(usersSql)) {
                p.executeUpdate();
            }
            try (PreparedStatement p = conn.prepareStatement(historySql)) {
                p.executeUpdate();
            }
        } catch (SQLException e) {
            System.out.println("DB 스키마 준비 중 오류: " + e.getMessage());
        }
    }

    public static boolean insertReservation(int machineNumber, LocalDate date, LocalTime start, LocalTime end, String userName) {
        LocalDateTime startDateTime = LocalDateTime.of(date, start);
        LocalDateTime endDateTime = LocalDateTime.of(date, end);
        return insertReservation(machineNumber, Timestamp.valueOf(startDateTime), Timestamp.valueOf(endDateTime), userName);
    }

    public static boolean insertReservation(int machineNumber, Timestamp start, Timestamp end, String userName) {
        if (machineNumber <= 0 || start == null || end == null || userName == null || userName.trim().isEmpty() || !end.after(start)) {
            return false;
        }

        String trimmedUser = userName.trim();

        if (databaseAvailable()) {
            ensureSchema();
            String checkSql = "SELECT COUNT(*) FROM reservations WHERE machine_number=? AND start_time < ? AND end_time > ?";
            String insertSql = "INSERT INTO reservations(machine_number, start_time, end_time, user_name) VALUES (?, ?, ?, ?)";

            try (Connection conn = getConnection();
                 PreparedStatement checkStmt = conn.prepareStatement(checkSql)) {
                checkStmt.setInt(1, machineNumber);
                checkStmt.setTimestamp(2, end);
                checkStmt.setTimestamp(3, start);

                try (ResultSet rs = checkStmt.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) {
                        return false;
                    }
                }

                try (PreparedStatement insertStmt = conn.prepareStatement(insertSql)) {
                    insertStmt.setInt(1, machineNumber);
                    insertStmt.setTimestamp(2, start);
                    insertStmt.setTimestamp(3, end);
                    insertStmt.setString(4, trimmedUser);
                    insertStmt.executeUpdate();
                    return true;
                }
            } catch (SQLException e) {
                System.out.println("DB 예약 저장 실패: " + e.getMessage());
            }
        }

        List<ReservationEntry> entries = MEMORY_RESERVATIONS.computeIfAbsent(machineNumber, key -> new ArrayList<>());
        for (ReservationEntry entry : entries) {
            if (start.before(entry.endTime) && end.after(entry.startTime)) {
                return false;
            }
        }
        entries.add(new ReservationEntry(start, end, trimmedUser));
        entries.sort(Comparator.comparing(ReservationEntry::getStartTime));
        return true;
    }

    public static List<String> getReservations(int machineNumber) {
        List<String> list = new ArrayList<>();
        if (machineNumber <= 0) {
            return list;
        }

        if (databaseAvailable()) {
            ensureSchema();
            String sql = "SELECT start_time, end_time, user_name FROM reservations WHERE machine_number=? ORDER BY start_time";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, machineNumber);
                try (ResultSet rs = pstmt.executeQuery()) {
                    while (rs.next()) {
                        list.add(rs.getTimestamp("start_time") + " ~ " + rs.getTimestamp("end_time") + " | " + rs.getString("user_name"));
                    }
                }
                return list;
            } catch (SQLException e) {
                System.out.println("DB 예약 조회 실패: " + e.getMessage());
            }
        }

        List<ReservationEntry> entries = MEMORY_RESERVATIONS.getOrDefault(machineNumber, new ArrayList<>());
        for (ReservationEntry entry : entries) {
            list.add(entry.startTime + " ~ " + entry.endTime + " | " + entry.userName);
        }
        return list;
    }

    public static List<String> getReservationsByDate(LocalDate date) {
        List<String> result = new ArrayList<>();
        if (date == null) {
            return result;
        }

        if (databaseAvailable()) {
            ensureSchema();
            String sql = "SELECT machine_number, start_time, end_time, user_name FROM reservations WHERE DATE(start_time)=? ORDER BY machine_number, start_time";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, date.toString());
                try (ResultSet rs = pstmt.executeQuery()) {
                    while (rs.next()) {
                        result.add(rs.getInt("machine_number") + " | " + rs.getTimestamp("start_time") + " ~ " + rs.getTimestamp("end_time") + " | " + rs.getString("user_name"));
                    }
                }
                return result;
            } catch (SQLException e) {
                System.out.println("DB 날짜별 조회 실패: " + e.getMessage());
            }
        }

        for (Map.Entry<Integer, List<ReservationEntry>> entry : MEMORY_RESERVATIONS.entrySet()) {
            for (ReservationEntry r : entry.getValue()) {
                if (r.startTime.toLocalDateTime().toLocalDate().equals(date)) {
                    result.add(entry.getKey() + " | " + r.startTime + " ~ " + r.endTime + " | " + r.userName);
                }
            }
        }
        return result;
    }

    public static List<String> getReservationsByUser(String userName) {
        List<String> result = new ArrayList<>();
        if (userName == null || userName.trim().isEmpty()) {
            return result;
        }
        String target = userName.trim();

        if (databaseAvailable()) {
            ensureSchema();
            String sql = "SELECT machine_number, start_time, end_time, user_name FROM reservations WHERE user_name=? ORDER BY start_time";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, target);
                try (ResultSet rs = pstmt.executeQuery()) {
                    while (rs.next()) {
                        result.add("세탁기 " + rs.getInt("machine_number") + " | " + rs.getTimestamp("start_time") + " ~ " + rs.getTimestamp("end_time") + " | " + rs.getString("user_name"));
                    }
                }
                return result;
            } catch (SQLException e) {
                System.out.println("사용자 예약 조회 실패: " + e.getMessage());
            }
        }

        for (Map.Entry<Integer, List<ReservationEntry>> entry : MEMORY_RESERVATIONS.entrySet()) {
            for (ReservationEntry r : entry.getValue()) {
                if (r.userName.equalsIgnoreCase(target)) {
                    result.add("세탁기 " + entry.getKey() + " | " + r.startTime + " ~ " + r.endTime + " | " + r.userName);
                }
            }
        }
        return result;
    }

    public static boolean deleteSpecificReservation(int machineNumber, String userName) {
        if (machineNumber <= 0 || userName == null || userName.trim().isEmpty()) {
            return false;
        }
        String target = userName.trim();

        if (databaseAvailable()) {
            ensureSchema();
            String sql = "DELETE FROM reservations WHERE machine_number=? AND user_name=?";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, machineNumber);
                pstmt.setString(2, target);
                return pstmt.executeUpdate() > 0;
            } catch (SQLException e) {
                System.out.println("DB 예약 취소 실패: " + e.getMessage());
            }
        }

        List<ReservationEntry> entries = MEMORY_RESERVATIONS.get(machineNumber);
        if (entries == null) {
            return false;
        }
        return entries.removeIf(r -> r.userName.equalsIgnoreCase(target));
    }

    public static void deleteByMachine(int machineNumber) {
        if (machineNumber <= 0) {
            return;
        }

        if (databaseAvailable()) {
            ensureSchema();
            String sql = "DELETE FROM reservations WHERE machine_number=?";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, machineNumber);
                pstmt.executeUpdate();
                return;
            } catch (SQLException e) {
                System.out.println("DB 예약 전체 삭제 실패: " + e.getMessage());
            }
        }

        MEMORY_RESERVATIONS.remove(machineNumber);
    }

    public static boolean registerUser(String userName, String password) {
        if (userName == null || password == null || userName.trim().isEmpty() || password.trim().isEmpty()) {
            return false;
        }
        String u = userName.trim();
        String p = password.trim();

        if (databaseAvailable()) {
            ensureSchema();
            String sql = "INSERT INTO users(user_name, password) VALUES (?, ?)";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, u);
                pstmt.setString(2, p);
                pstmt.executeUpdate();
                USERS.put(u, p);
                return true;
            } catch (SQLException e) {
                System.out.println("DB 사용자 등록 실패: " + e.getMessage());
            }
        }

        if (USERS.containsKey(u)) {
            return false;
        }
        USERS.put(u, p);
        return true;
    }

    public static boolean authenticateUser(String userName, String password) {
        if (userName == null || password == null || userName.trim().isEmpty() || password.trim().isEmpty()) {
            return false;
        }
        String u = userName.trim();
        String p = password.trim();

        if (databaseAvailable()) {
            ensureSchema();
            String sql = "SELECT password FROM users WHERE user_name=?";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, u);
                try (ResultSet rs = pstmt.executeQuery()) {
                    if (rs.next()) {
                        return p.equals(rs.getString("password"));
                    }
                }
            } catch (SQLException e) {
                System.out.println("DB 로그인 확인 실패: " + e.getMessage());
            }
        }

        String stored = USERS.get(u);
        return stored != null && stored.equals(p);
    }

    public static void saveCompletedHistory(String userName, String historyText) {
        if (historyText == null || historyText.trim().isEmpty()) {
            return;
        }
        String u = userName == null || userName.trim().isEmpty() ? "unknown" : userName.trim();
        String h = historyText.trim();

        if (databaseAvailable()) {
            ensureSchema();
            String sql = "INSERT INTO completed_history(user_name, history_text) VALUES (?, ?)";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, u);
                pstmt.setString(2, h);
                pstmt.executeUpdate();
                return;
            } catch (SQLException e) {
                System.out.println("DB 완료 이력 저장 실패: " + e.getMessage());
            }
        }

        synchronized (COMPLETED_HISTORY) {
            COMPLETED_HISTORY.add(0, Timestamp.valueOf(LocalDateTime.now()) + " | " + u + " | " + h);
            if (COMPLETED_HISTORY.size() > 20) {
                COMPLETED_HISTORY.remove(COMPLETED_HISTORY.size() - 1);
            }
        }
    }

    public static List<String> getCompletedHistory() {
        List<String> result = new ArrayList<>();

        if (databaseAvailable()) {
            ensureSchema();
            String sql = "SELECT user_name, history_text, created_at FROM completed_history ORDER BY created_at DESC LIMIT 20";
            try (Connection conn = getConnection();
                 PreparedStatement pstmt = conn.prepareStatement(sql);
                 ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    result.add(rs.getTimestamp("created_at") + " | " + rs.getString("user_name") + " | " + rs.getString("history_text"));
                }
                return result;
            } catch (SQLException e) {
                System.out.println("DB 완료 이력 조회 실패: " + e.getMessage());
            }
        }

        synchronized (COMPLETED_HISTORY) {
            result.addAll(COMPLETED_HISTORY);
        }
        return result;
    }

    private static class ReservationEntry {
        private final Timestamp startTime;
        private final Timestamp endTime;
        private final String userName;

        ReservationEntry(Timestamp startTime, Timestamp endTime, String userName) {
            this.startTime = startTime;
            this.endTime = endTime;
            this.userName = userName;
        }

        public Timestamp getStartTime() {
            return startTime;
        }
    }
}