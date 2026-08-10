import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public class WasherSystem {
    private final int machineCount;

    public WasherSystem(int machineCount) {
        if (machineCount <= 0) {
            throw new IllegalArgumentException("세탁기 수는 1 이상이어야 합니다.");
        }
        this.machineCount = machineCount;
    }

    public int getMachineCount() {
        return machineCount;
    }

    public boolean reserveMachine(int machineNumber, LocalDate date, LocalTime start, LocalTime end, String userName) {
        if (machineNumber < 1 || machineNumber > machineCount) {
            throw new IllegalArgumentException("세탁기 번호가 범위를 벗어났습니다.");
        }
        if (date == null || start == null || end == null || userName == null || userName.trim().isEmpty()) {
            return false;
        }
        if (!end.isAfter(start)) {
            return false;
        }
        return DBManager.insertReservation(machineNumber, date, start, end, userName.trim());
    }

    public void clearMachine(int machineNumber) {
        if (machineNumber < 1 || machineNumber > machineCount) {
            throw new IllegalArgumentException("세탁기 번호가 범위를 벗어났습니다.");
        }
        DBManager.deleteByMachine(machineNumber);
    }

    public boolean deleteReservation(int machineNumber, String userName) {
        if (machineNumber < 1 || machineNumber > machineCount) {
            throw new IllegalArgumentException("세탁기 번호가 범위를 벗어났습니다.");
        }
        if (userName == null || userName.trim().isEmpty()) {
            return false;
        }
        return DBManager.deleteSpecificReservation(machineNumber, userName.trim());
    }

    public List<String> getReservations(int machineNumber) {
        if (machineNumber < 1 || machineNumber > machineCount) {
            throw new IllegalArgumentException("세탁기 번호가 범위를 벗어났습니다.");
        }
        return DBManager.getReservations(machineNumber);
    }

    public List<String> getDayReservations(LocalDate date) {
        return DBManager.getReservationsByDate(date);
    }

    public List<String> getReservationsByUser(String userName) {
        return DBManager.getReservationsByUser(userName);
    }
}