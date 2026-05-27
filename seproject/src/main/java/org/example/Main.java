package org.example;

import repository.GradeService;
import java.util.Scanner;

public class Main {

    public static void main(String[] args) {

        // Read menu choices and IDs from the console.
        Scanner sc = new Scanner(System.in);
        // Central service that contains all grade calculation logic.
        GradeService service = new GradeService();

        // Keep showing the menu until the user chooses to exit.
        while (true) {

            System.out.println(
                    "\n===== MENU =====\n" +
                            "1. Assessment Grade\n" +
                            "2. Module Grade\n" +
                            "3. Degree Classification\n" +
                            "0. Exit"
            );

            int choice = getValidInt(sc, "Choose option: ");

            // Route the user's menu choice to the matching grade calculation.
            switch (choice) {

                case 1:
                    int s1 = getValidInt(sc, "Student ID: ");
                    int m1 = getValidInt(sc, "Module ID: ");
                    int a1 = getValidInt(sc, "Assessment ID: ");

                    // Returns -1 when the requested record cannot be found.
                    double ag = service.getAssessmentGrade(s1, m1, a1);
                    if (ag < 0) {
                        System.out.println("No data found.");
                    } else {
                        System.out.printf("Assessment Grade: %.2f%n", ag);
                    }
                    break;

                case 2:
                    int s2 = getValidInt(sc, "Student ID: ");
                    int m2 = getValidInt(sc, "Module ID: ");

                    // Returns 0 for non-submission and -1 for invalid or missing data.
                    double mg = service.getModuleGrade(s2, m2);
                    if (mg < 0) {
                        System.out.println("No data found.");
                    } else {
                        System.out.printf("Module Grade: %.2f%n", mg);
                    }
                    break;

                case 3:
                    int s3 = getValidInt(sc, "Student ID: ");

                    // Degree classification is derived from level 5 and level 6 module grades.
                    String dg = service.getDegreeClassification(s3);
                    System.out.println("Degree Classification: " + dg);
                    break;

                case 0:
                    System.out.println("Exiting program...");
                    sc.close();
                    return;

                default:
                    System.out.println("Invalid option. Try again.");
            }
        }
    }

    // Re-prompts until the user enters a non-negative integer.
    private static int getValidInt(Scanner sc, String message) {
        int value;

        while (true) {
            System.out.print(message);

            try {
                value = sc.nextInt();

                if (value < 0) {
                    System.out.println("Input cannot be a negative number. Try again.");
                } else {
                    return value;
                }

            } catch (Exception e) {
                System.out.println("Invalid input. Please enter a number.");
                sc.nextLine(); // clear bad input
            }
        }
    }
}
