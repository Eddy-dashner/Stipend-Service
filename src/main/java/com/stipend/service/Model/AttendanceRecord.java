package com.stipend.service.Model;

import com.stipend.service.Enum.AttendanceStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
@Entity
@Table(name = "stipend_attendance")
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Data
@Schema(description = "Represents an attendance record for a student in the stipend system")
public class AttendanceRecord {

    @Id
    @Schema(description = "Unique identifier for the attendance record, provided by Kafka source system")
    @Column(name = "attendance_id", nullable = false)
    private UUID attendanceId;

    @Schema(description = "ID of the student")
    private UUID studentId;

    @Schema(description = "ID of the cohort")
    private UUID cohortId;

    @Schema(description = "ID of the program")
    private UUID programId;

    @Schema(description = "Attendance status of the student")
    @Enumerated(EnumType.STRING)
    private AttendanceStatus status;

    @Schema(description = "Date of the attendance record")
    private LocalDate date;

    @Schema(description = "Timestamp when the record was created")
    private LocalDateTime createdAt;

    @Schema(description = "Timestamp when the record was last updated")
    private LocalDateTime updatedAt;

    @Column(name = "event_version", nullable = false, columnDefinition = "integer default 0")
    private int eventVersion;

    @Schema(description = "Group the register was taken for: a day is a class day for a group when anyone "
            + "in it has a record that day")
    @Column(name = "group_id")
    private UUID groupId;

    @Schema(description = "The student's track on the day")
    @Column(name = "track_id")
    private UUID trackId;

    @Schema(description = "Who took the group's register that day")
    @Column(name = "session_trainer_name")
    private String sessionTrainerName;
}
