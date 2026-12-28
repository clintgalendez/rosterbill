package io.rosterbill.timesheet.shift;

import io.rosterbill.timesheet.staff.Assignment;
import io.rosterbill.timesheet.staff.Staff;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;
import org.jspecify.annotations.Nullable;

@Entity
public class Shift {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private Assignment assignment;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private Staff staff;

  @Embedded
  @AttributeOverride(name = "start", column = @Column(name = "starts_at"))
  @AttributeOverride(name = "end", column = @Column(name = "ends_at"))
  private TimeRange time;

  @Embedded
  @AttributeOverride(name = "start", column = @Column(name = "break_starts_at"))
  @AttributeOverride(name = "end", column = @Column(name = "break_ends_at"))
  private @Nullable TimeRange unpaidBreak;

  @Enumerated(EnumType.STRING)
  private ShiftStatus status;

  private Instant submittedAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "decided_by")
  private @Nullable Staff decidedBy;

  private @Nullable Instant decidedAt;
  private @Nullable String rejectionReason;

  @Version private long version;

  protected Shift() {}

  public Shift(
      Assignment assignment, TimeRange time, @Nullable TimeRange unpaidBreak, Instant submittedAt) {
    if (unpaidBreak != null && !time.contains(unpaidBreak)) {
      throw new IllegalArgumentException("The break must fall within the shift");
    }
    this.assignment = assignment;
    this.staff = assignment.getStaff();
    this.time = time;
    this.unpaidBreak = unpaidBreak;
    this.status = ShiftStatus.SUBMITTED;
    this.submittedAt = submittedAt;
  }

  public void approve(Staff supervisor, Instant at) {
    decide(ShiftStatus.APPROVED, supervisor, at);
  }

  public void reject(Staff supervisor, String reason, Instant at) {
    decide(ShiftStatus.REJECTED, supervisor, at);
    this.rejectionReason = reason;
  }

  private void decide(ShiftStatus decision, Staff supervisor, Instant at) {
    if (status != ShiftStatus.SUBMITTED) {
      throw new ShiftAlreadyDecidedException(status);
    }
    this.status = decision;
    this.decidedBy = supervisor;
    this.decidedAt = at;
  }

  public WorkedTime workedTime() {
    return WorkedTimeCalculator.split(time, unpaidBreak, staff.getTimeZone());
  }

  public UUID getId() {
    return id;
  }

  public Assignment getAssignment() {
    return assignment;
  }

  public Staff getStaff() {
    return staff;
  }

  public TimeRange getTime() {
    return time;
  }

  public @Nullable TimeRange getUnpaidBreak() {
    return unpaidBreak;
  }

  public ShiftStatus getStatus() {
    return status;
  }

  public Instant getSubmittedAt() {
    return submittedAt;
  }

  public @Nullable Staff getDecidedBy() {
    return decidedBy;
  }

  public @Nullable Instant getDecidedAt() {
    return decidedAt;
  }

  public @Nullable String getRejectionReason() {
    return rejectionReason;
  }
}
