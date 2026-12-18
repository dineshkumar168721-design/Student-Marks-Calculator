// Check.java: checks your code the way a reviewer would.
//
// javac builds it together with your code. Run it in this folder:
//
//     javac -d out *.java
//     java -cp out Check
//
// Each line says PASS or FAIL, and a FAIL line says what came back instead. Build again after every change:
// the checks run the code from your last build. They type into your methods and read what they print, and
// checks that save files use temporary files, so your own files stay as they are. You do not need to
// change this file.

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Scanner;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Check {
    static final int SECONDS = 10;                  // the most time one check may take
    static int passed = 0;
    static int failed = 0;
    static final List<Path> temporary = new ArrayList<>();

    // ---------------------------------------------------------------- what a check can report
    static class Failed extends RuntimeException {
        Failed(String message) {
            super(message);
        }
    }

    interface Body {
        void run() throws Exception;
    }

    static void expect(boolean ok, String message) {
        if (!ok) throw new Failed(message);
    }

    // expectSame(what, expected, actual): a FAIL line that shows both values
    static void expectSame(String what, Object expected, Object actual) {
        boolean same = expected == null ? actual == null
                : expected instanceof Double && actual instanceof Double
                        ? Math.abs((Double) expected - (Double) actual) < 1e-9
                        : expected.equals(actual);
        if (!same) throw new Failed(what + " gave " + show(actual) + ", expected " + show(expected));
    }

    // expectThrows(what, kind, body): body must throw kind (or a subclass); gives back what it threw
    static <T extends Throwable> T expectThrows(String what, Class<T> kind, Body body) throws Exception {
        try {
            body.run();
        } catch (Throwable thrown) {
            if (isTodo(thrown)) throw (RuntimeException) thrown;
            if (kind.isInstance(thrown)) return kind.cast(thrown);
            throw new Failed(what + " threw " + thrown.getClass().getSimpleName() + " (" + thrown.getMessage()
                    + "), expected " + kind.getSimpleName());
        }
        throw new Failed(what + " threw nothing, expected " + kind.getSimpleName());
    }

    // ---------------------------------------------------------------- how values look in a FAIL line
    static String show(Object value) {
        if (value == null) return "null";
        if (value instanceof String) {
            String text = (String) value;
            if (text.length() > 300) text = text.substring(0, 300) + " (and more)";
            return "\"" + text.replace("\n", "\\n").replace("\t", "\\t").replace("\"", "\\\"") + "\"";
        }
        if (value instanceof Character) return "'" + value + "'";
        if (value instanceof Collection) {
            List<String> parts = new ArrayList<>();
            for (Object item : (Collection<?>) value) parts.add(show(item));
            return "[" + String.join(", ", parts) + "]";
        }
        if (value instanceof Map) {
            List<String> parts = new ArrayList<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                parts.add(show(e.getKey()) + "=" + show(e.getValue()));
            }
            return "{" + String.join(", ", parts) + "}";
        }
        return String.valueOf(value);
    }

    // ---------------------------------------------------------------- typing in and reading what is printed
    // typing("85", "92"): a Scanner that reads those lines, as if a person typed them and pressed Enter
    static Scanner typing(String... lines) {
        StringBuilder text = new StringBuilder();
        for (String line : lines) text.append(line).append('\n');
        return new Scanner(text.toString());
    }

    // A screen to print on: pass screen.out where your method takes a PrintStream, then read screen.text()
    static final class Screen {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        final PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);

        String text() {
            return bytes.toString(StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    // A temporary file with these lines (deleted at the end), for checks that read or save files
    static Path tempFile(String suffix, String... lines) throws Exception {
        Path file = Files.createTempFile("check-temp-", suffix);
        Files.write(file, List.of(lines), StandardCharsets.UTF_8);
        temporary.add(file);
        return file;
    }

    static Path tempPath(String suffix) throws Exception {
        Path file = tempFile(suffix);
        Files.delete(file);
        return file;
    }

    // ---------------------------------------------------------------- running one check
    static boolean isTodo(Throwable thrown) {
        return thrown instanceof UnsupportedOperationException && thrown.getMessage() != null
                && thrown.getMessage().startsWith("TODO ");
    }

    static String where(Throwable thrown) {
        for (StackTraceElement frame : thrown.getStackTrace()) {
            String file = frame.getFileName();
            if (file != null && !file.equals("Check.java") && frame.getClassName().indexOf('.') < 0
                    && frame.getLineNumber() > 0) {
                return " at " + file + ":" + frame.getLineNumber();
            }
        }
        return "";
    }

    static String explain(Throwable thrown) {
        if (thrown instanceof Failed) return thrown.getMessage();
        if (isTodo(thrown)) return "not written yet: " + thrown.getMessage();
        if (thrown instanceof NoSuchElementException && String.valueOf(thrown.getMessage()).contains("No line")
                || thrown instanceof NoSuchElementException && thrown.getMessage() == null) {
            return "kept reading after the typed lines ran out" + where(thrown)
                    + ": does it ask again forever, or read one line too many?";
        }
        String message = thrown.getMessage() == null ? "" : ": " + thrown.getMessage();
        return "threw " + thrown.getClass().getSimpleName() + message + where(thrown);
    }

    static final ExecutorService worker = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task);
        thread.setDaemon(true);
        return thread;
    });

    static void check(String name, Body body) {
        Future<?> running = worker.submit(() -> {
            body.run();
            return null;
        });
        String problem = null;
        try {
            running.get(SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            running.cancel(true);
            problem = "took more than " + SECONDS + " seconds: is there a loop that never ends?";
        } catch (ExecutionException e) {
            problem = explain(e.getCause());
        } catch (InterruptedException e) {
            problem = "was stopped";
        }
        if (problem == null) {
            passed++;
            System.out.println("  PASS  " + name);
        } else {
            failed++;
            System.out.println("  FAIL  " + name);
            for (String line : problem.split("\n")) System.out.println("        " + line);
        }
    }

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.US);              // 2.50, not 2,50, whatever the computer's language
        System.out.println("Checking Term Report");
        System.out.println();
        all();
        System.out.println();
        System.out.println(passed + " of " + (passed + failed) + " checks passed.");
        for (Path file : temporary) Files.deleteIfExists(file);
        System.exit(0);
    }

    static void all() throws Exception {
        check("The program's files are here: TermReport.java and Marks.java, with five subjects", () -> {
            expect(Files.exists(Path.of("TermReport.java")) && Files.exists(Path.of("Marks.java")),
                    "run the checks in the starter folder, next to TermReport.java and Marks.java");
            expectSame("Marks.SUBJECTS.length", 5, Marks.SUBJECTS.length);
        });

        check("parseMark turns typed text into a mark, spaces and all (TODO 1)", () -> {
            expectSame("parseMark(\"72\")", 72, Marks.parseMark("72"));
            expectSame("parseMark(\" 85 \")", 85, Marks.parseMark(" 85 "));
            expectSame("parseMark(\"0\")", 0, Marks.parseMark("0"));
            expectSame("parseMark(\"100\")", 100, Marks.parseMark("100"));
        });

        check("parseMark turns down words and decimals, with a message that says what to type (TODO 1)", () -> {
            for (String text : new String[] {"abc", "", "72.5", "seventy"}) {
                IllegalArgumentException e = expectThrows("parseMark(" + show(text) + ")",
                        IllegalArgumentException.class, () -> Marks.parseMark(text));
                expect(e.getMessage() != null && e.getMessage().contains("whole number"),
                        "parseMark(" + show(text) + ") said " + show(e.getMessage()) + ": say to type a whole number");
            }
        });

        check("parseMark turns down marks below 0 and above 100 (TODO 1)", () -> {
            for (String text : new String[] {"-1", "101", "150"}) {
                IllegalArgumentException e = expectThrows("parseMark(" + show(text) + ")",
                        IllegalArgumentException.class, () -> Marks.parseMark(text));
                expect(e.getMessage() != null && e.getMessage().contains("0 to 100"),
                        "parseMark(" + show(text) + ") said " + show(e.getMessage()) + ": say a mark is from 0 to 100");
            }
        });

        check("readMark asks with the subject's name and gives back the mark (TODO 2)", () -> {
            Screen screen = new Screen();
            int mark = Marks.readMark(typing("85"), screen.out, "Science");
            expectSame("the mark", 85, mark);
            expectSame("what it printed", "Science: ", screen.text());
        });

        check("readMark asks again after a wrong answer, and says why (TODO 2)", () -> {
            Screen screen = new Screen();
            int mark = Marks.readMark(typing("abc", "150", "90"), screen.out, "Hindi");
            expectSame("the mark", 90, mark);
            String text = screen.text();
            int asked = text.split("Hindi: ", -1).length - 1;
            expectSame("the number of times it asked \"Hindi: \"", 3, asked);
            expect(text.contains("whole number") && text.contains("0 to 100"),
                    "it printed " + show(text) + ": print parseMark's message after each wrong answer");
        });

        check("total adds up the marks (TODO 3)", () -> {
            expectSame("total({78, 85, 92, 66, 91})", 412, Marks.total(new int[] {78, 85, 92, 66, 91}));
            expectSame("total({0, 0, 0, 0, 0})", 0, Marks.total(new int[] {0, 0, 0, 0, 0}));
            expectSame("total({100, 100, 100, 100, 100})", 500, Marks.total(new int[] {100, 100, 100, 100, 100}));
        });

        check("percentage gives the decimals too, not a whole-number division (TODO 4)", () -> {
            expectSame("percentage(412, 5)", 82.4, Marks.percentage(412, 5));
            expectSame("percentage(333, 5)", 66.6, Marks.percentage(333, 5));
            expectSame("percentage(0, 5)", 0.0, Marks.percentage(0, 5));
            expectSame("percentage(500, 5)", 100.0, Marks.percentage(500, 5));
            expectSame("percentage(45, 1)", 45.0, Marks.percentage(45, 1));
        });

        check("grade follows the scale, top grade first (TODO 5)", () -> {
            double[] at = {100, 90, 89.99, 80, 79.99, 70, 60, 50, 40, 39.99, 0};
            String[] want = {"A+", "A+", "A", "A", "B", "B", "C", "D", "E", "F", "F"};
            for (int i = 0; i < at.length; i++) {
                expectSame("grade(" + at[i] + ")", want[i], Marks.grade(at[i]));
            }
        });

        check("passedAll needs at least 35 in every subject (TODO 6)", () -> {
            expectSame("passedAll({78, 85, 92, 66, 91})", true, Marks.passedAll(new int[] {78, 85, 92, 66, 91}));
            expectSame("passedAll({78, 85, 34, 66, 91})", false, Marks.passedAll(new int[] {78, 85, 34, 66, 91}));
            expectSame("passedAll({35, 35, 35, 35, 35})", true, Marks.passedAll(new int[] {35, 35, 35, 35, 35}));
            expectSame("passedAll({90, 90, 90, 90, 0})", false, Marks.passedAll(new int[] {90, 90, 90, 90, 0}));
        });

        check("printReport prints a line for each subject, with its mark (TODO 7)", () -> {
            Screen screen = new Screen();
            Marks.printReport(screen.out, "Aditi Rao", Marks.SUBJECTS, new int[] {78, 85, 92, 66, 91});
            String text = screen.text();
            expect(text.contains("REPORT CARD: Aditi Rao"), "the report should start with REPORT CARD: and the name");
            int[] want = {78, 85, 92, 66, 91};
            for (int i = 0; i < 5; i++) {
                Pattern row = Pattern.compile("(?m)^" + Pattern.quote(Marks.SUBJECTS[i]) + " +" + want[i] + " +100$");
                expect(row.matcher(text).find(), "no line like " + show(Marks.SUBJECTS[i] + "   " + want[i] + "   100")
                        + " in the report:\n" + text);
            }
        });

        check("printReport ends with the total, the percentage, the grade and the result (TODO 7)", () -> {
            Screen screen = new Screen();
            Marks.printReport(screen.out, "Aditi Rao", Marks.SUBJECTS, new int[] {78, 85, 92, 66, 91});
            String text = screen.text();
            String[][] want = {{"Total", "412"}, {"Percentage", "82.40%"}, {"Grade", "A"}, {"Result", "Pass"}};
            for (String[] pair : want) {
                Matcher m = Pattern.compile("(?m)^" + pair[0] + " +(\\S+)").matcher(text);
                expect(m.find(), "no " + pair[0] + " line in the report:\n" + text);
                expectSame("the " + pair[0] + " line", pair[1], m.group(1));
            }
        });

        check("printReport lines up the numbers in columns (TODO 7)", () -> {
            Screen screen = new Screen();
            Marks.printReport(screen.out, "Kabir", Marks.SUBJECTS, new int[] {7, 100, 45, 30, 64});
            String text = screen.text();
            int width = -1;
            for (String subject : Marks.SUBJECTS) {
                Matcher m = Pattern.compile("(?m)^" + Pattern.quote(subject) + " .*$").matcher(text);
                expect(m.find(), "no line for " + subject + " in the report:\n" + text);
                if (width < 0) width = m.group().length();
                expectSame("the length of the " + subject + " line (each line the same, as printf lines them up)",
                        width, m.group().length());
            }
            expect(Pattern.compile("(?m)^Result +Fail$").matcher(text).find(), "30 in Science is below 35, so the "
                    + "result should be Fail:\n" + text);
        });

        check("The whole program: a name and five marks give the report card", () -> {
            Screen screen = new Screen();
            Marks.run(typing("Aditi Rao", "78", "85", "92", "66", "91"), screen.out);
            String text = screen.text();
            expect(text.contains("REPORT CARD: Aditi Rao") && text.contains("82.40%"),
                    "the report is not right:\n" + text);
        });

        check("The whole program: a wrong mark is asked again, and the report still comes out right", () -> {
            Screen screen = new Screen();
            Marks.run(typing("Kabir Shah", "88", "eighty", "81", "79", "101", "70", "65"), screen.out);
            String text = screen.text();
            expect(text.contains("Total") && text.contains("383") && text.contains("76.60%"),
                    "after asking again, the total should be 383 (76.60%):\n" + text);
        });
    }
}
