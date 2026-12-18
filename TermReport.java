// TermReport.java: the program. It asks for a name and five marks, then prints a report card.
//
// Build and run it in this folder:
//
//     javac -d out *.java
//     java -cp out TermReport
//
// The work is in Marks.java. This file only starts it, so that Check.java can run the same code with typed
// lines instead of the keyboard.

import java.util.Scanner;

public class TermReport {
    public static void main(String[] args) {
        Scanner in = new Scanner(System.in);
        Marks.run(in, System.out);
    }
}
