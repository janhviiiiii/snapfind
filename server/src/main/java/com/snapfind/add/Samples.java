package com.snapfind.add;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Component;

/** Draws made-up screenshots, so you can try SnapFind without using your own. They go through the same OCR as real ones. */
@Component
public class Samples {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final int W = 720;
    private final Importer importer;

    public Samples(Importer importer) {
        this.importer = importer;
    }

    public void add(String owner) throws IOException {
        LocalDate today = LocalDate.now();
        save(owner, "college-fee-payment", today.minusDays(40), paid(today.minusDays(40), "₹12,500", "Northfield College", "Semester 3 tuition fee", "SAMPLE4410927"));
        save(owner, "cafe-upi", today.minusDays(3), paid(today.minusDays(3), "₹340", "Blue Door Cafe", "Cold coffee and sandwich", "SAMPLE7781203"));
        save(owner, "grocery-bill", today.minusDays(12), bill(today.minusDays(12)));
        save(owner, "electricity-bill", today.minusDays(25), power(today.minusDays(25)));
        save(owner, "train-ticket", today.minusDays(2), train(today.plusDays(9)));
        save(owner, "concert-ticket", today.minusDays(6), concert(today.plusDays(23)));
        save(owner, "trip-chat", today.minusDays(5), chat("Goa gang", new String[][]{
                {"<", "Did everyone book the train?", "7:02 PM"}, {">", "Yes! Seats are together", "7:04 PM"},
                {"<", "Who is bringing the speaker?", "7:05 PM"}, {">", "Me. Also sunscreen", "7:06 PM"},
                {"<", "Hostel address is 14 Palm Road", "7:11 PM"}, {">", "Saving this so I don't lose it", "7:12 PM"}}));
        save(owner, "project-chat", today.minusDays(9), chat("Riya (project)", new String[][]{
                {"<", "Can you send the report by Friday?", "10:15 AM"}, {">", "Sure, only the testing part is left", "10:18 AM"},
                {"<", "Sir wants the ER diagram too", "10:19 AM"}, {">", "Okay, adding it tonight", "10:21 AM"}}));
        save(owner, "timetable", today.minusDays(60), timetable());
        save(owner, "null-pointer-error", today.minusDays(8), code("OrderService.java", new String[]{
                "public Order find(Long id) {", "    Order o = repo.get(id);", "    return o.copy();", "}", "",
                "NullPointerException:", "Cannot invoke \"Order.copy()\"", "because \"o\" is null", "  at OrderService.java:42"}));
        save(owner, "sql-join", today.minusDays(18), code("report.sql", new String[]{
                "SELECT s.name, AVG(m.score)", "FROM students s", "JOIN marks m", "  ON m.student_id = s.id", "GROUP BY s.name", "HAVING AVG(m.score) > 60;"}));
        save(owner, "dbms-notes", today.minusDays(15), note("DBMS notes: unit 3", new String[]{
                "1. Atomicity: all or nothing", "2. Consistency: rules always hold", "3. Isolation: no interference", "4. Durability: survives a crash", "", "Remember: 3NF removes", "transitive dependency"}));
        save(owner, "wifi-password", today.minusDays(70), note("Hostel Wi-Fi", new String[]{"Network: PalmHostel", "Password: sample-pass-42", "", "Room 204, second floor"}));
        save(owner, "pasta-recipe", today.minusDays(30), note("Ten minute pasta", new String[]{"200 g pasta", "3 garlic cloves", "Chilli flakes", "Olive oil", "", "Save a cup of pasta water", "before you drain it"}));
    }

    private void save(String owner, String name, LocalDate day, BufferedImage img) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        importer.add(owner, name + ".png", out.toByteArray(), day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(), Set.of("sample"));
    }

    /** A blank picture with short drawing commands. */
    private static final class Sheet {
        final BufferedImage img;
        final Graphics2D g;

        Sheet(int height, String background) {
            img = new BufferedImage(W, height, BufferedImage.TYPE_INT_RGB);
            g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            box(0, 0, W, height, 0, background);
        }

        Sheet box(int x, int y, int w, int h, int round, String color) {
            g.setColor(Color.decode(color));
            g.fillRoundRect(x, y, w, h, round, round);
            return this;
        }

        Sheet text(String s, int x, int y, int size, boolean bold, String color) {
            return write(s, x, y, new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size), color);
        }

        Sheet write(String s, int x, int y, Font font, String color) {
            g.setFont(font);
            g.setColor(Color.decode(color));
            g.drawString(s, x, y);
            return this;
        }

        int width(String s, int size, boolean bold) {
            return g.getFontMetrics(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size)).stringWidth(s);
        }

        Sheet centred(String s, int y, int size, boolean bold, String color) {
            return text(s, (W - width(s, size, bold)) / 2, y, size, bold, color);
        }

        Sheet row(String left, String right, int y, int size, boolean bold, String color) {
            return text(left, 56, y, size, bold, color).text(right, W - 56 - width(right, size, bold), y, size, bold, color);
        }
    }

    private static BufferedImage paid(LocalDate day, String amount, String to, String what, String ref) {
        Sheet s = new Sheet(1120, "#ffffff").box(0, 0, W, 560, 0, "#1466d8");
        s.box(W / 2 - 64, 90, 128, 128, 128, "#ffffff");
        s.g.setStroke(new BasicStroke(14, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        s.g.setColor(Color.decode("#1466d8"));
        s.g.drawPolyline(new int[]{W / 2 - 28, W / 2 - 6, W / 2 + 32}, new int[]{156, 178, 132}, 3);
        s.centred("Payment successful", 300, 36, false, "#ffffff").centred(amount, 420, 96, true, "#ffffff")
                .centred(day.format(DAY) + ", 12:40 PM", 500, 30, false, "#ffffff");
        return s.text("Paid to", 56, 650, 28, false, "#66707c").text(to, 56, 700, 40, true, "#14181d")
                .text("For", 56, 790, 28, false, "#66707c").text(what, 56, 838, 34, false, "#14181d")
                .text("Transaction ID", 56, 930, 28, false, "#66707c").text(ref, 56, 978, 34, false, "#14181d").img;
    }

    private static BufferedImage bill(LocalDate day) {
        Sheet s = new Sheet(1160, "#fbfaf6");
        s.centred("GREEN BASKET", 100, 54, true, "#1d1d1b").centred("Tax invoice", 150, 30, false, "#55534c").centred(day.format(DAY), 196, 30, false, "#55534c");
        String[][] items = {{"Basmati rice 5 kg", "640.00"}, {"Toor dal 1 kg", "168.00"}, {"Milk 1 L x 4", "272.00"}, {"Shampoo", "349.00"}, {"Apples 1 kg", "210.00"}};
        int y = 300;
        for (String[] i : items) {
            s.row(i[0], i[1], y, 32, false, "#1d1d1b");
            y += 72;
        }
        s.box(56, y, W - 112, 4, 0, "#1d1d1b").row("GST", "81.95", y + 70, 32, false, "#1d1d1b").row("Total", "Rs. 1,720.95", y + 150, 46, true, "#1d1d1b");
        return s.centred("Thank you, come again", y + 290, 30, false, "#55534c").img;
    }

    private static BufferedImage power(LocalDate day) {
        Sheet s = new Sheet(980, "#ffffff").box(0, 0, W, 190, 0, "#f3b51b");
        s.text("City Power", 56, 92, 52, true, "#2a2005").text("Electricity bill", 56, 144, 32, false, "#2a2005");
        s.row("Bill date", day.format(DAY), 290, 32, false, "#23272c").row("Units used", "214", 360, 32, false, "#23272c")
                .row("Amount payable", "Rs. 1,486.00", 450, 40, true, "#23272c");
        int[] bars = {120, 170, 210, 260, 190, 150};
        for (int i = 0; i < bars.length; i++) s.box(76 + i * 98, 850 - bars[i], 62, bars[i], 8, i == 5 ? "#f3b51b" : "#d9dde2");
        return s.centred("Your use over six months", 920, 28, false, "#66707c").img;
    }

    private static BufferedImage train(LocalDate day) {
        Sheet s = new Sheet(960, "#e9eef5").box(36, 40, W - 72, 880, 36, "#ffffff").box(36, 40, W - 72, 130, 36, "#b3261e");
        s.text("E-ticket", 76, 122, 46, true, "#ffffff");
        s.text("Mumbai", 76, 270, 52, true, "#1a1d21").text("Goa", W - 76 - s.width("Goa", 52, true), 270, 52, true, "#1a1d21");
        s.text("Departs 7:10 AM", 76, 320, 28, false, "#5b636d").text("Arrives 4:45 PM", W - 76 - s.width("Arrives 4:45 PM", 28, false), 320, 28, false, "#5b636d");
        s.text("Travel date", 76, 430, 28, false, "#5b636d").text(day.format(DAY), 76, 482, 42, true, "#1a1d21");
        s.text("Coach", 76, 580, 28, false, "#5b636d").text("S4", 76, 632, 42, true, "#1a1d21").text("Seat", 300, 580, 28, false, "#5b636d").text("31", 300, 632, 42, true, "#1a1d21")
                .text("Platform", 480, 580, 28, false, "#5b636d").text("12", 480, 632, 42, true, "#1a1d21");
        return s.text("PNR", 76, 740, 28, false, "#5b636d").text("SAMPLE204518", 76, 792, 42, true, "#1a1d21").img;
    }

    private static BufferedImage concert(LocalDate day) {
        Sheet s = new Sheet(1000, "#e8432e");
        s.text("MONSOON", 50, 190, 112, true, "#fff3d6").text("SOUNDS", 50, 300, 112, true, "#fff3d6").text("Live open air concert", 56, 370, 36, false, "#fff3d6");
        s.box(0, 480, W, 520, 0, "#fff3d6").text(day.format(DAY), 56, 590, 54, true, "#2b1512").text("Gate 3, opens 6:30 PM", 56, 650, 34, false, "#2b1512");
        return s.text("Ticket: general standing", 56, 760, 34, false, "#2b1512").text("Booking ID SAMPLE9921", 56, 820, 34, false, "#2b1512").text("Admit one", 56, 910, 46, true, "#e8432e").img;
    }

    private static BufferedImage chat(String who, String[][] messages) {
        Sheet s = new Sheet(260 + messages.length * 150, "#ece5db").box(0, 0, W, 140, 0, "#0b6b58");
        s.box(40, 34, 72, 72, 72, "#f2c879").text(who, 140, 68, 36, true, "#ffffff").text("online", 140, 108, 26, false, "#ffffff");
        int y = 180;
        for (String[] m : messages) {
            boolean mine = m[0].equals(">");
            int w = Math.max(s.width(m[1], 30, false), 160) + 56, x = mine ? W - 32 - w : 32;
            s.box(x, y, w, 118, 28, mine ? "#d5f5c8" : "#ffffff").text(m[1], x + 28, y + 50, 30, false, "#16201c").text(m[2], x + 28, y + 94, 24, false, "#55615c");
            y += 146;
        }
        return s.img;
    }

    private static BufferedImage timetable() {
        Sheet s = new Sheet(940, "#ffffff");
        s.text("Timetable", 48, 100, 58, true, "#1b1f3b").text("MCA semester 3, division A", 48, 152, 30, false, "#5a5f7a");
        String[][] days = {{"Monday", "Java lecture", "9:00"}, {"Tuesday", "DBMS lab", "11:00"}, {"Wednesday", "Cloud lecture", "10:00"}, {"Thursday", "Python lab", "2:00"}, {"Friday", "Project work", "9:30"}};
        String[] colors = {"#ffd9cf", "#d4ecff", "#ffeeb8", "#dcf3d2", "#e9defc"};
        for (int i = 0; i < days.length; i++)
            s.box(48, 200 + i * 138, W - 96, 118, 22, colors[i]).text(days[i][0], 76, 250 + i * 138, 28, false, "#3b4060")
                    .text(days[i][1], 76, 294 + i * 138, 36, true, "#1b1f3b").text(days[i][2], 560, 274 + i * 138, 34, true, "#1b1f3b");
        return s.img;
    }

    private static BufferedImage code(String file, String[] lines) {
        Sheet s = new Sheet(220 + lines.length * 62, "#1b2027").box(0, 0, W, 84, 0, "#262d36");
        s.box(34, 32, 20, 20, 20, "#ff6b5e").box(66, 32, 20, 20, 20, "#ffc24b").box(98, 32, 20, 20, 20, "#4fcf70").text(file, 150, 54, 28, false, "#c9d3de");
        Font mono = new Font(Font.MONOSPACED, Font.PLAIN, 30);
        for (int i = 0; i < lines.length; i++)
            s.write(lines[i], 40, 170 + i * 62, mono, lines[i].contains("Exception") ? "#ff9d92" : i % 3 == 0 ? "#9fd3ff" : "#e9eef4");
        return s.img;
    }

    private static BufferedImage note(String title, String[] lines) {
        Sheet s = new Sheet(280 + lines.length * 78, "#fff2ad");
        s.text(title, 56, 120, 46, true, "#3a3108").box(56, 150, 120, 6, 0, "#d9a800");
        for (int i = 0; i < lines.length; i++) s.text(lines[i], 56, 236 + i * 78, 34, false, "#3a3108");
        return s.img;
    }
}
