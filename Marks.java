
import java.io.PrintStream;
import java.util.Scanner;

public class Marks {

    static final String[] SUBJECTS = {
        "English", "Hindi", "Mathematics", "Science", "Social Science"
    };

    static final int MAX_MARK = 100;
    static final int PASS_MARK = 35;

    // TODO 1: Parse and validate mark
    static int parseMark(String text) {

        try {
            int mark = Integer.parseInt(text.trim());

            if (mark < 0 || mark > MAX_MARK) {
                throw new IllegalArgumentException(
                    "A mark is from 0 to 100."
                );
            }

            return mark;

        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                "Type a whole number, such as 72."
            );
        }
    }

    // TODO 2: Read mark from user
    static int readMark(Scanner in, PrintStream out, String subject) {

        while (true) {
            out.print(subject + ": ");
            String text = in.nextLine();

            try {
                return parseMark(text);

            } catch (IllegalArgumentException e) {
                out.println(e.getMessage());
            }
        }
    }

    // TODO 3: Calculate total
    static int total(int[] marks) {

        int sum = 0;

        for (int mark : marks) {
            sum += mark;
        }

        return sum;
    }

    // TODO 4: Calculate percentage
    static double percentage(int total, int subjects) {

        return total * 100.0 / (subjects * MAX_MARK);
    }

    // TODO 5: Calculate grade
    static String grade(double percent) {

        if (percent >= 90) {
            return "A+";
        } else if (percent >= 80) {
            return "A";
        } else if (percent >= 70) {
            return "B";
        } else if (percent >= 60) {
            return "C";
        } else if (percent >= 50) {
            return "D";
        } else if (percent >= 40) {
            return "E";
        } else {
            return "F";
        }
    }

    // TODO 6: Check pass or fail
    static boolean passedAll(int[] marks) {

        for (int mark : marks) {
            if (mark < PASS_MARK) {
                return false;
            }
        }

        return true;
    }

    // TODO 7: Print report card
    static void printReport(
        PrintStream out,
        String name,
        String[] subjects,
        int[] marks
    ) {

        int sum = total(marks);
        double percent = percentage(sum, marks.length);
        String line = "-".repeat(36);

        out.println();
        out.println("=".repeat(36));
        out.println("REPORT CARD: " + name);
        out.println("=".repeat(36));

        out.printf("%-20s %6s %8s%n",
            "Subject", "Mark", "Out of");

        out.println(line);

        for (int i = 0; i < subjects.length; i++) {
            out.printf(
                "%-20s %6d %8d%n",
                subjects[i],
                marks[i],
                MAX_MARK
            );
        }

        out.println(line);

        out.printf("%-20s %6d %8d%n",
            "Total", sum, subjects.length * MAX_MARK);

        out.printf("%-20s %6.2f%%%n",
            "Percentage", percent);

        out.printf("%-20s %6s%n",
            "Grade", grade(percent));

        out.printf("%-20s %6s%n",
            "Result", passedAll(marks) ? "Pass" : "Fail");

        out.println("=".repeat(36));
    }

    // Main program execution
    static void run(Scanner in, PrintStream out) {

        out.println(
            "Term Report: type the student's name, then a mark from 0 to 100 for each subject."
        );

        out.print("Student's name: ");
        String name = in.nextLine().trim();

        int[] marks = new int[SUBJECTS.length];

        for (int i = 0; i < SUBJECTS.length; i++) {
            marks[i] = readMark(in, out, SUBJECTS[i]);
        }

        printReport(out, name, SUBJECTS, marks);
    }
}
