package repository;

import java.sql.*;
import java.util.*;

public class GradeService {

    // 1. ASSESSMENT GRADE
    public double getAssessmentGrade(int studentId, int moduleId, int assessmentId) {

        // Fetch the assessment row needed to compute the displayed grade.
        String query = """
                SELECT AssessmentType, AwardedMarks, MaximumMarks
                FROM Assessment
                WHERE StudentID = ? AND ModuleID = ? AND AssessmentID = ?
                """;

        try (Connection conn = DatabaseManager.connect();
             PreparedStatement stmt = conn.prepareStatement(query)) {

            stmt.setInt(1, studentId);
            stmt.setInt(2, moduleId);
            stmt.setInt(3, assessmentId);

            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                String type = rs.getString("AssessmentType");
                double marks = rs.getDouble("AwardedMarks");
                double max = rs.getDouble("MaximumMarks");

                // convert exam marks to a percentage.
                if (type.equalsIgnoreCase("Exam")) {
                    return (marks / max) * 100;
                } else {
                    // Coursework-style assessments already store the final grade value.
                    return marks;
                }
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        return -1;
    }

    // 2. MODULE GRADE
    // Calculates the overall module grade by combining all assessment contributions.
    // Returns 0 when there is a non-submission or missing assessment, and -1 for invalid data.
    public double getModuleGrade(int studentId, int moduleId) {

        double moduleGrade = 0;
        boolean hasAssessments = false;
        int submittedAssessments = 0;
        // Use the largest recorded assessment count for this module as the expected total.
        int expectedAssessments = getExpectedAssessmentCount(moduleId);

        if (expectedAssessments <= 0) {
            return -1;
        }

        // Pull the student's assessments together with weightings from the module structure.
        String query = """
        SELECT a.AssessmentID,
               COALESCE(s.Weighting, 100) AS Weighting,
               a.AwardedMarks,
               a.MaximumMarks,
               a.AssessmentType
        FROM Assessment a
        LEFT JOIN AssessmentStructure s
            ON s.AssessmentID = a.AssessmentID
            AND s.ModuleID = a.ModuleID
        WHERE a.StudentID = ?
          AND a.ModuleID = ?
        ORDER BY a.AssessmentID
        """;

        try (Connection conn = DatabaseManager.connect();
             PreparedStatement stmt = conn.prepareStatement(query)) {

            stmt.setInt(1, studentId);
            stmt.setInt(2, moduleId);

            ResultSet rs = stmt.executeQuery();

            while (rs.next()) {

                hasAssessments = true;
                submittedAssessments++;

                Double awardedMarks = getNullableDouble(rs, "AwardedMarks");
                Double maximumMarks = getNullableDouble(rs, "MaximumMarks");
                double weighting = rs.getDouble("Weighting");
                String assessmentType = rs.getString("AssessmentType");

                // A missing awarded mark means the assessment was not submitted.
                if (awardedMarks == null) {
                    return 0;
                }

                double contribution;

                if ("Exam".equalsIgnoreCase(assessmentType)) {

                    // Exams must have a valid maximum mark before converting to a percentage.
                    if (maximumMarks == null || maximumMarks <= 0) {
                        return -1;
                    }

                    contribution = (awardedMarks / maximumMarks) * 100.0;

                } else {
                    // Non-exam assessment marks are already treated as percentage-style contributions.
                    contribution = awardedMarks;
                }

                // Add this assessment's weighted share to the module total.
                moduleGrade += contribution * (weighting / 100.0);
            }

            // If the student has no assessment rows for this module, treat it as missing data.
            if (!hasAssessments) {
                return -1;
            }

            // If the student has fewer submissions than expected for the module, count it as incomplete.
            if (submittedAssessments < expectedAssessments) {
                return 0;
            }

        } catch (SQLException e) {
            System.out.println("Database error.");
            e.printStackTrace();
            return -1;
        }

        return moduleGrade;
    }


    // 3. DEGREE CLASSIFICATION
    public String getDegreeClassification(int studentId) {

        List<Double> level5 = new ArrayList<>();
        List<Double> level6 = new ArrayList<>();

        // Find every module the student is enrolled on and the academic level of each module.
        String query = """
                SELECT m.ModuleID, m.Level
                FROM Module m
                JOIN StudentEnrolment e ON m.ModuleID = e.ModuleID
                WHERE e.StudentID = ?
                """;

        try (Connection conn = DatabaseManager.connect();
             PreparedStatement stmt = conn.prepareStatement(query)) {

            stmt.setInt(1, studentId);

            ResultSet rs = stmt.executeQuery();

            while (rs.next()) {

                int moduleId = rs.getInt("ModuleID");
                int level = rs.getInt("Level");

                // Reuse the module-grade calculation for each enrolled module.
                double grade = getModuleGrade(studentId, moduleId);

                if (level == 5) {
                    level5.add(grade);
                } else if (level == 6) {
                    level6.add(grade);
                }
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        Double lowestGrade = null;
        boolean lowestFromLevel5 = false;

        // Find the single lowest module grade across both levels so it can be dropped.
        for (double grade : level5) {
            if (lowestGrade == null || grade < lowestGrade) {
                lowestGrade = grade;
                lowestFromLevel5 = true;
            }
        }

        for (double grade : level6) {
            if (lowestGrade == null || grade < lowestGrade) {
                lowestGrade = grade;
                lowestFromLevel5 = false;
            }
        }

        // Remove the lowest grade from whichever level list it came from.
        if (lowestGrade != null) {
            if (lowestFromLevel5) {
                level5.remove(lowestGrade);
            } else {
                level6.remove(lowestGrade);
            }
        }

        double avg5 = average(level5);
        double avg6 = average(level6);

        // Final degree weighting: 30% level 5 and 70% level 6.
        double finalGrade = (avg6 * 0.7) + (avg5 * 0.3);

        // Map the final numeric grade to the classification bands.
        if (finalGrade >= 70) return "First Class";
        else if (finalGrade >= 60) return "Upper Second (2:1)";
        else if (finalGrade >= 50) return "Lower Second (2:2)";
        else if (finalGrade >= 40) return "Third";
        else return "Fail";
    }

    // Returns the average of a list of grades, or 0 when the list is empty.
    private double average(List<Double> list) {
        if (list.isEmpty()) return 0;
        double sum = 0;
        for (double d : list) sum += d;
        return sum / list.size();
    }

    // Safely reads numeric database values that might be NULL, blank, or malformed.
    private Double getNullableDouble(ResultSet rs, String columnLabel) throws SQLException {
        String value = rs.getString(columnLabel);

        if (value == null) {
            return null;
        }

        value = value.trim();
        if (value.isEmpty()) {
            return null;
        }

        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw new SQLException("Invalid numeric value in column " + columnLabel + ": " + value, e);
        }
    }

    // Estimates how many assessment components a module should contain.
    private int getExpectedAssessmentCount(int moduleId) {
        String query = """
                SELECT MAX(component_count)
                FROM (
                    -- Count how many assessment rows each student has for this module.
                    SELECT COUNT(*) AS component_count
                    FROM Assessment
                    WHERE ModuleID = ?
                    GROUP BY StudentID
                )
                """;

        try (Connection conn = DatabaseManager.connect();
             PreparedStatement stmt = conn.prepareStatement(query)) {

            stmt.setInt(1, moduleId);
            ResultSet rs = stmt.executeQuery();

            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            System.out.println("Database error.");
            e.printStackTrace();
        }

        return -1;
    }
}
