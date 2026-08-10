import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class WasherGUI extends JFrame {
    private final WasherSystem system = new WasherSystem(3);
    private static final Font TITLE_FONT = new Font("Dialog", Font.BOLD, 30);
    private static final Font CARD_TITLE_FONT = new Font("Dialog", Font.BOLD, 26);
    private static final Font BADGE_FONT = new Font("Dialog", Font.BOLD, 13);
    private static final Font BODY_FONT = new Font("Dialog", Font.PLAIN, 14);
    private static final Font BUTTON_FONT = new Font("Dialog", Font.BOLD, 14);

    private LocalDate selectedDate = LocalDate.now();
    private boolean adminMode = false;
    private String currentUser = "guest";

    private JPanel cardPanel;
    private JPanel calendarGrid;
    private JLabel calendarMonthLabel;
    private JTable scheduleTable;
    private JTextArea historyArea;
    private JLabel currentDateLabel;
    private JLabel summaryCountValue;
    private JLabel summaryBusyValue;
    private JLabel summaryFreeValue;

    public WasherGUI() {
        super("세탁기 예약 시스템");

        if (!loginOrSignUp()) {
            dispose();
            return;
        }

        buildUI();
        refreshAll();
        setVisible(true);
    }

    private boolean loginOrSignUp() {
        while (true) {
            String[] options = {"로그인", "회원가입", "게스트 입장", "종료"};
            int choice = JOptionPane.showOptionDialog(
                    this,
                    "세탁기 예약 시스템에 로그인하세요.",
                    "로그인",
                    JOptionPane.DEFAULT_OPTION,
                    JOptionPane.INFORMATION_MESSAGE,
                    null,
                    options,
                    options[0]
            );

            if (choice == 2) {
                currentUser = "guest";
                return true;
            }
            if (choice == 3 || choice == JOptionPane.CLOSED_OPTION) {
                return false;
            }

            JPanel panel = new JPanel(new GridLayout(2, 2, 8, 8));
            JTextField idField = new JTextField();
            JPasswordField passField = new JPasswordField();
            panel.add(new JLabel("아이디"));
            panel.add(idField);
            panel.add(new JLabel("비밀번호"));
            panel.add(passField);

            int result = JOptionPane.showConfirmDialog(
                    this,
                    panel,
                    choice == 0 ? "로그인" : "회원가입",
                    JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE
            );
            if (result != JOptionPane.OK_OPTION) {
                continue;
            }

            String userName = idField.getText().trim();
            String password = new String(passField.getPassword()).trim();

            if (choice == 0) {
                if (DBManager.authenticateUser(userName, password)) {
                    currentUser = userName;
                    JOptionPane.showMessageDialog(this, userName + "님 환영합니다!");
                    return true;
                }
                JOptionPane.showMessageDialog(this, "아이디 또는 비밀번호가 올바르지 않습니다.");
            } else {
                if (DBManager.registerUser(userName, password)) {
                    currentUser = userName;
                    JOptionPane.showMessageDialog(this, "회원가입 완료! " + userName + "님 환영합니다.");
                    return true;
                }
                JOptionPane.showMessageDialog(this, "이미 존재하는 아이디거나 입력 값이 올바르지 않습니다.");
            }
        }
    }

    private void buildUI() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1250, 820);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel root = new JPanel(new BorderLayout(16, 16));
        root.setBackground(new Color(239, 245, 255));
        root.setBorder(new EmptyBorder(18, 18, 18, 18));

        root.add(buildTopBar(), BorderLayout.NORTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, buildCenterArea(), buildBottomArea());
        splitPane.setBorder(null);
        splitPane.setResizeWeight(0.68);
        splitPane.setDividerSize(8);
        splitPane.setContinuousLayout(true);
        splitPane.setEnabled(false);

        root.add(splitPane, BorderLayout.CENTER);

        setContentPane(root);
    }

    private JPanel buildTopBar() {
        JPanel top = new JPanel(new BorderLayout(12, 0));
        top.setOpaque(false);

        JLabel title = new JLabel("Laundry Reservation");
        title.setFont(TITLE_FONT);
        title.setForeground(new Color(24, 54, 118));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);

        JButton adminBtn = new JButton("관리자 모드");
        adminBtn.addActionListener(e -> toggleAdminMode());

        JButton myBtn = new JButton("내 예약");
        myBtn.addActionListener(e -> showMyReservations());

        JButton refreshBtn = new JButton("새로고침");
        refreshBtn.addActionListener(e -> refreshAll());

        JButton prevDay = new JButton("◀");
        prevDay.addActionListener(e -> {
            selectedDate = selectedDate.minusDays(1);
            refreshAll();
        });

        JButton today = new JButton("오늘");
        today.addActionListener(e -> {
            selectedDate = LocalDate.now();
            refreshAll();
        });

        JButton nextDay = new JButton("▶");
        nextDay.addActionListener(e -> {
            selectedDate = selectedDate.plusDays(1);
            refreshAll();
        });

        currentDateLabel = new JLabel();
        currentDateLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
        currentDateLabel.setForeground(new Color(58, 84, 144));

        actions.add(adminBtn);
        actions.add(myBtn);
        actions.add(refreshBtn);
        actions.add(prevDay);
        actions.add(today);
        actions.add(nextDay);
        actions.add(currentDateLabel);

        top.add(title, BorderLayout.WEST);
        top.add(actions, BorderLayout.EAST);
        return top;
    }

    private JPanel buildCenterArea() {
        JPanel center = new JPanel(new BorderLayout(14, 0));
        center.setOpaque(false);

        center.add(buildCalendarPanel(), BorderLayout.WEST);

        cardPanel = new JPanel(new GridLayout(1, 3, 18, 0));
        cardPanel.setOpaque(false);
        cardPanel.setBorder(new EmptyBorder(4, 0, 4, 0));
        cardPanel.setMinimumSize(new Dimension(0, 430));
        for (int i = 1; i <= system.getMachineCount(); i++) {
                cardPanel.add(new WasherCard(
                    system,
                    i,
                    () -> selectedDate,
                    () -> adminMode,
                    () -> currentUser,
                    this::refreshAll,
                    this::recordCompletedHistory
            ));
        }
        center.add(cardPanel, BorderLayout.CENTER);

        return center;
    }

    private JPanel buildCalendarPanel() {
        JPanel wrap = new JPanel(new BorderLayout(8, 8));
        wrap.setPreferredSize(new Dimension(300, 0));
        wrap.setOpaque(false);
        wrap.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder("달력"),
                new EmptyBorder(8, 8, 8, 8)
        ));

        JPanel monthBar = new JPanel(new BorderLayout());
        monthBar.setOpaque(false);

        JButton prevMonth = new JButton("◀");
        prevMonth.addActionListener(e -> {
            selectedDate = selectedDate.withDayOfMonth(1).minusMonths(1);
            refreshAll();
        });

        JButton nextMonth = new JButton("▶");
        nextMonth.addActionListener(e -> {
            selectedDate = selectedDate.withDayOfMonth(1).plusMonths(1);
            refreshAll();
        });

        calendarMonthLabel = new JLabel("", SwingConstants.CENTER);
        calendarMonthLabel.setFont(new Font("SansSerif", Font.BOLD, 15));

        monthBar.add(prevMonth, BorderLayout.WEST);
        monthBar.add(calendarMonthLabel, BorderLayout.CENTER);
        monthBar.add(nextMonth, BorderLayout.EAST);

        calendarGrid = new JPanel(new GridLayout(7, 7, 4, 4));
        calendarGrid.setOpaque(false);

        wrap.add(monthBar, BorderLayout.NORTH);
        wrap.add(calendarGrid, BorderLayout.CENTER);
        return wrap;
    }

    private JPanel buildBottomArea() {
        JPanel bottom = new JPanel(new BorderLayout(10, 10));
        bottom.setOpaque(false);
        bottom.setPreferredSize(new Dimension(0, 260));

        JPanel summary = new JPanel(new GridLayout(1, 3, 8, 0));
        summary.setOpaque(false);

        summaryCountValue = createSummaryBox(summary, "오늘 예약");
        summaryBusyValue = createSummaryBox(summary, "사용 중");
        summaryFreeValue = createSummaryBox(summary, "사용 가능");

        String[] cols = {"세탁기", "시간", "예약자"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        scheduleTable = new JTable(model);
        scheduleTable.setRowHeight(28);

        historyArea = new JTextArea(4, 10);
        historyArea.setEditable(false);
        historyArea.setLineWrap(true);
        historyArea.setWrapStyleWord(true);

        JPanel tableWrap = new JPanel(new BorderLayout(8, 8));
        tableWrap.setOpaque(false);
        tableWrap.setBorder(BorderFactory.createTitledBorder("일별 예약/완료 이력"));
        tableWrap.add(new JScrollPane(scheduleTable), BorderLayout.CENTER);
        tableWrap.add(new JScrollPane(historyArea), BorderLayout.SOUTH);

        bottom.add(summary, BorderLayout.NORTH);
        bottom.add(tableWrap, BorderLayout.CENTER);
        return bottom;
    }

    private JLabel createSummaryBox(JPanel parent, String title) {
        JPanel box = new JPanel(new BorderLayout());
        box.setBackground(Color.WHITE);
        box.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(206, 215, 236)),
                new EmptyBorder(8, 10, 8, 10)
        ));

        JLabel t = new JLabel(title);
        t.setFont(new Font("SansSerif", Font.PLAIN, 12));
        t.setForeground(new Color(90, 106, 139));

        JLabel v = new JLabel("0", SwingConstants.CENTER);
        v.setFont(new Font("SansSerif", Font.BOLD, 22));
        v.setForeground(new Color(31, 58, 114));

        box.add(t, BorderLayout.NORTH);
        box.add(v, BorderLayout.CENTER);
        parent.add(box);
        return v;
    }

    private void refreshAll() {
        currentDateLabel.setText(selectedDate.format(DateTimeFormatter.ofPattern("yyyy년 MM월 dd일")));
        refreshCalendar();
        refreshSummary();
        refreshScheduleTable();
        refreshHistory();
        for (Component c : cardPanel.getComponents()) {
            if (c instanceof WasherCard) {
                ((WasherCard) c).refresh();
            }
        }
    }

    private void refreshCalendar() {
        calendarGrid.removeAll();

        String[] days = {"일", "월", "화", "수", "목", "금", "토"};
        for (String d : days) {
            JLabel l = new JLabel(d, SwingConstants.CENTER);
            l.setForeground(new Color(85, 99, 130));
            calendarGrid.add(l);
        }

        LocalDate first = selectedDate.withDayOfMonth(1);
        YearMonth ym = YearMonth.from(selectedDate);
        int offset = first.getDayOfWeek().getValue() % 7;
        int day = 1;

        calendarMonthLabel.setText(selectedDate.format(DateTimeFormatter.ofPattern("yyyy년 MM월")));

        for (int i = 0; i < 42; i++) {
            JButton b = new JButton();
            b.setMargin(new Insets(1, 1, 1, 1));
            if (i >= offset && day <= ym.lengthOfMonth()) {
                LocalDate d = first.plusDays(day - 1);
                b.setText(String.valueOf(day));
                if (d.equals(selectedDate)) {
                    b.setBackground(new Color(92, 141, 255));
                    b.setForeground(Color.WHITE);
                }
                b.addActionListener(e -> {
                    selectedDate = d;
                    refreshAll();
                });
                day++;
            } else {
                b.setEnabled(false);
            }
            calendarGrid.add(b);
        }

        calendarGrid.revalidate();
        calendarGrid.repaint();
    }

    private void refreshSummary() {
        int dayCount = system.getDayReservations(selectedDate).size();
        int busy = 0;
        for (int i = 1; i <= system.getMachineCount(); i++) {
            if (!system.getReservations(i).isEmpty()) {
                busy++;
            }
        }
        int free = system.getMachineCount() - busy;

        summaryCountValue.setText(dayCount + "건");
        summaryBusyValue.setText(busy + "대");
        summaryFreeValue.setText(free + "대");
    }

    private void refreshScheduleTable() {
        DefaultTableModel model = (DefaultTableModel) scheduleTable.getModel();
        model.setRowCount(0);

        List<String> rows = system.getDayReservations(selectedDate);
        if (rows.isEmpty()) {
            model.addRow(new Object[]{"-", "예약 없음", "-"});
            return;
        }

        for (String row : rows) {
            String[] parts = row.split(" \\| ");
            if (parts.length == 3) {
                model.addRow(new Object[]{"세탁기 " + parts[0], formatTimeRange(parts[1]), parts[2]});
            }
        }
    }

    private String formatTimeRange(String raw) {
        String[] times = raw.split(" ~ ");
        if (times.length == 2 && times[0].length() >= 16 && times[1].length() >= 16) {
            return times[0].substring(11, 16) + " ~ " + times[1].substring(11, 16);
        }
        return raw;
    }

    private void refreshHistory() {
        List<String> history = DBManager.getCompletedHistory();
        if (history.isEmpty()) {
            historyArea.setText("아직 완료된 세탁 내역이 없습니다.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String s : history) {
            sb.append(s).append("\n");
        }
        historyArea.setText(sb.toString().trim());
    }

    private void recordCompletedHistory(String line) {
        DBManager.saveCompletedHistory(currentUser, line);
        refreshHistory();
    }

    private void showMyReservations() {
        List<String> list = system.getReservationsByUser(currentUser);
        if (list.isEmpty()) {
            JOptionPane.showMessageDialog(this, "현재 예약 내역이 없습니다.");
            return;
        }
        JTextArea area = new JTextArea();
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            sb.append(s).append("\n");
        }
        area.setText(sb.toString().trim());
        area.setEditable(false);
        JOptionPane.showMessageDialog(this, new JScrollPane(area), currentUser + "님의 예약", JOptionPane.INFORMATION_MESSAGE);
    }

    private void toggleAdminMode() {
        String pw = JOptionPane.showInputDialog(this, "관리자 비밀번호를 입력하세요.");
        if (pw == null) {
            return;
        }
        adminMode = "admin123".equals(pw.trim());
        JOptionPane.showMessageDialog(this, adminMode ? "관리자 모드 ON" : "비밀번호가 일치하지 않습니다.");
        refreshAll();
    }

    private static class WasherCard extends JPanel {
        private final WasherSystem system;
        private final int machineNumber;
        private final Supplier<LocalDate> selectedDateSupplier;
        private final Supplier<Boolean> adminModeSupplier;
        private final Supplier<String> currentUserSupplier;
        private final Runnable refreshParent;
        private final Consumer<String> completeHistorySink;

        private final JLabel statusLabel;
        private final JTextArea reservationArea;

        WasherCard(
                WasherSystem system,
                int machineNumber,
                Supplier<LocalDate> selectedDateSupplier,
                Supplier<Boolean> adminModeSupplier,
                Supplier<String> currentUserSupplier,
                Runnable refreshParent,
                Consumer<String> completeHistorySink
        ) {
            this.system = system;
            this.machineNumber = machineNumber;
            this.selectedDateSupplier = selectedDateSupplier;
            this.adminModeSupplier = adminModeSupplier;
            this.currentUserSupplier = currentUserSupplier;
            this.refreshParent = refreshParent;
            this.completeHistorySink = completeHistorySink;

            setLayout(new GridBagLayout());
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(200, 210, 230)),
                    new EmptyBorder(12, 12, 12, 12)
            ));
            setBackground(Color.WHITE);

            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);

            setPreferredSize(new Dimension(330, 430));

            JLabel machineLabel = new JLabel("세탁기 " + machineNumber);
            machineLabel.setFont(CARD_TITLE_FONT);
            machineLabel.setForeground(new Color(33, 54, 104));

            statusLabel = new JLabel("대기 중", SwingConstants.CENTER);
            statusLabel.setFont(BADGE_FONT);
            statusLabel.setOpaque(true);
            statusLabel.setForeground(Color.WHITE);
            statusLabel.setBackground(new Color(117, 196, 122));
            statusLabel.setBorder(new EmptyBorder(6, 14, 6, 14));
            statusLabel.setPreferredSize(new Dimension(92, 36));

            top.add(machineLabel, BorderLayout.WEST);
            top.add(statusLabel, BorderLayout.EAST);
            top.setBorder(new EmptyBorder(2, 2, 8, 2));

            reservationArea = new JTextArea();
            reservationArea.setEditable(false);
            reservationArea.setFont(BODY_FONT);
            reservationArea.setLineWrap(true);
            reservationArea.setWrapStyleWord(true);
            reservationArea.setBackground(new Color(246, 249, 255));

            JPanel buttonPanel = new JPanel(new GridLayout(2, 3, 10, 10));
            buttonPanel.setOpaque(false);

            JButton reserve = new JButton("예약");
            reserve.setFont(BUTTON_FONT);
            reserve.setMargin(new Insets(8, 12, 8, 12));
            reserve.setPreferredSize(new Dimension(0, 38));
            reserve.addActionListener(e -> reserve());
            JButton edit = new JButton("수정");
            edit.setFont(BUTTON_FONT);
            edit.setMargin(new Insets(8, 12, 8, 12));
            edit.setPreferredSize(new Dimension(0, 38));
            edit.addActionListener(e -> editReservation());
            JButton cancel = new JButton("취소");
            cancel.setFont(BUTTON_FONT);
            cancel.setMargin(new Insets(8, 12, 8, 12));
            cancel.setPreferredSize(new Dimension(0, 38));
            cancel.addActionListener(e -> cancelReservation());
            JButton done = new JButton("완료");
            done.setFont(BUTTON_FONT);
            done.setMargin(new Insets(8, 12, 8, 12));
            done.setPreferredSize(new Dimension(0, 38));
            done.addActionListener(e -> completeReservation());
            JButton clear = new JButton("초기화");
            clear.setFont(BUTTON_FONT);
            clear.setMargin(new Insets(8, 12, 8, 12));
            clear.setPreferredSize(new Dimension(0, 38));
            clear.addActionListener(e -> clearAll());
            JButton info = new JButton("관리자");
            info.setFont(BUTTON_FONT);
            info.setMargin(new Insets(8, 12, 8, 12));
            info.setPreferredSize(new Dimension(0, 38));
            info.addActionListener(e -> JOptionPane.showMessageDialog(this, adminModeSupplier.get() ? "관리자 모드 ON" : "관리자 모드 OFF"));

            buttonPanel.add(reserve);
            buttonPanel.add(edit);
            buttonPanel.add(cancel);
            buttonPanel.add(done);
            buttonPanel.add(clear);
            buttonPanel.add(info);

            JScrollPane textScroll = new JScrollPane(reservationArea);
            textScroll.setBorder(BorderFactory.createLineBorder(new Color(220, 225, 238)));
            textScroll.setPreferredSize(new Dimension(0, 110));
            textScroll.setMinimumSize(new Dimension(0, 110));

            buttonPanel.setBorder(new EmptyBorder(10, 0, 0, 0));

            GridBagConstraints gc = new GridBagConstraints();
            gc.gridx = 0;
            gc.gridy = 0;
            gc.weightx = 1.0;
            gc.fill = GridBagConstraints.HORIZONTAL;
            gc.anchor = GridBagConstraints.NORTH;
            add(top, gc);

            gc.gridy = 1;
            gc.weighty = 1.0;
            gc.fill = GridBagConstraints.BOTH;
            gc.insets = new Insets(0, 0, 6, 0);
            add(textScroll, gc);

            gc.gridy = 2;
            gc.weighty = 0;
            gc.fill = GridBagConstraints.HORIZONTAL;
            gc.insets = new Insets(0, 0, 0, 0);
            add(buttonPanel, gc);

            refresh();
        }

        void refresh() {
            List<String> list = system.getReservations(machineNumber);
            if (list.isEmpty()) {
                reservationArea.setText("예약 없음");
                statusLabel.setText("대기 중");
                statusLabel.setBackground(new Color(117, 196, 122));
                return;
            }

            StringBuilder sb = new StringBuilder();
            for (String s : list) {
                sb.append(formatReservation(s)).append("\n");
            }
            reservationArea.setText(sb.toString().trim());
            statusLabel.setText("예약 중");
            statusLabel.setBackground(new Color(255, 153, 102));
        }

        private String formatReservation(String raw) {
            int pipe = raw.lastIndexOf(" | ");
            if (pipe > 0) {
                String range = raw.substring(0, pipe);
                String user = raw.substring(pipe + 3);
                String[] times = range.split(" ~ ");
                if (times.length == 2 && times[0].length() >= 16 && times[1].length() >= 16) {
                    return times[0].substring(11, 16) + " ~ " + times[1].substring(11, 16) + " | " + user;
                }
            }
            return raw;
        }

        private void reserve() {
            LocalDate date = selectedDateSupplier.get();
            JTextField dateField = new JTextField(date.toString());
            JTextField startField = new JTextField("09:00");
            JTextField endField = new JTextField("10:00");
            JTextField nameField = new JTextField(currentUserSupplier.get());

            JPanel panel = formPanel(dateField, startField, endField, nameField, "예약자");
            int result = JOptionPane.showConfirmDialog(this, panel, "예약", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) {
                return;
            }

            try {
                LocalDate d = LocalDate.parse(dateField.getText().trim());
                LocalTime s = LocalTime.parse(startField.getText().trim(), DateTimeFormatter.ofPattern("HH:mm"));
                LocalTime e = LocalTime.parse(endField.getText().trim(), DateTimeFormatter.ofPattern("HH:mm"));
                String n = nameField.getText().trim();

                boolean ok = system.reserveMachine(machineNumber, d, s, e, n);
                JOptionPane.showMessageDialog(this, ok ? "예약 완료" : "예약 실패(중복 또는 입력 오류)");
                refreshParent.run();
            } catch (DateTimeParseException ex) {
                JOptionPane.showMessageDialog(this, "형식 오류: 날짜 yyyy-MM-dd, 시간 HH:mm");
            }
        }

        private void editReservation() {
            String oldUser = JOptionPane.showInputDialog(this, "수정할 예약자 이름");
            if (oldUser == null || oldUser.trim().isEmpty()) {
                return;
            }

            JTextField dateField = new JTextField(selectedDateSupplier.get().toString());
            JTextField startField = new JTextField("09:00");
            JTextField endField = new JTextField("10:00");
            JTextField nameField = new JTextField(oldUser.trim());

            JPanel panel = formPanel(dateField, startField, endField, nameField, "새 이름");
            int result = JOptionPane.showConfirmDialog(this, panel, "예약 수정", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) {
                return;
            }

            try {
                LocalDate d = LocalDate.parse(dateField.getText().trim());
                LocalTime s = LocalTime.parse(startField.getText().trim(), DateTimeFormatter.ofPattern("HH:mm"));
                LocalTime e = LocalTime.parse(endField.getText().trim(), DateTimeFormatter.ofPattern("HH:mm"));
                String newUser = nameField.getText().trim();

                boolean deleted = system.deleteReservation(machineNumber, oldUser.trim());
                if (!deleted) {
                    JOptionPane.showMessageDialog(this, "수정할 예약이 없습니다.");
                    return;
                }

                boolean ok = system.reserveMachine(machineNumber, d, s, e, newUser);
                JOptionPane.showMessageDialog(this, ok ? "수정 완료" : "수정 실패(중복 시간)");
                refreshParent.run();
            } catch (DateTimeParseException ex) {
                JOptionPane.showMessageDialog(this, "형식 오류: 날짜 yyyy-MM-dd, 시간 HH:mm");
            }
        }

        private void cancelReservation() {
            String user = JOptionPane.showInputDialog(this, "취소할 예약자 이름");
            if (user == null) {
                return;
            }
            boolean ok = system.deleteReservation(machineNumber, user);
            JOptionPane.showMessageDialog(this, ok ? "예약 취소 완료" : "취소할 예약 없음");
            refreshParent.run();
        }

        private void completeReservation() {
            String user = JOptionPane.showInputDialog(this, "완료 처리할 예약자 이름");
            if (user == null) {
                return;
            }

            boolean ok = system.deleteReservation(machineNumber, user);
            if (ok) {
                String line = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                        + " | 세탁기 " + machineNumber + " | " + user.trim() + " 완료";
                completeHistorySink.accept(line);
            }
            JOptionPane.showMessageDialog(this, ok ? "완료 처리 완료" : "완료할 예약 없음");
            refreshParent.run();
        }

        private void clearAll() {
            if (!adminModeSupplier.get()) {
                JOptionPane.showMessageDialog(this, "관리자 모드에서만 가능");
                return;
            }
            int c = JOptionPane.showConfirmDialog(this, "전체 예약을 삭제할까요?", "확인", JOptionPane.YES_NO_OPTION);
            if (c == JOptionPane.YES_OPTION) {
                system.clearMachine(machineNumber);
                refreshParent.run();
            }
        }

        private JPanel formPanel(JTextField date, JTextField start, JTextField end, JTextField name, String nameLabel) {
            JPanel p = new JPanel(new GridLayout(4, 2, 8, 8));
            p.add(new JLabel("날짜"));
            p.add(date);
            p.add(new JLabel("시작 시간"));
            p.add(start);
            p.add(new JLabel("종료 시간"));
            p.add(end);
            p.add(new JLabel(nameLabel));
            p.add(name);
            return p;
        }
    }
}