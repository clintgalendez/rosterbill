package io.rosterbill.billing.invoice;

import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/** One billed shift. The amount is fixed when the line is added, so later rate changes leave it. */
@Entity
public class InvoiceLine {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private Invoice invoice;

  private UUID shiftId;
  private String staffName;
  private LocalDate workDate;
  @Embedded private WorkedMinutes worked;
  private BigDecimal amount;

  protected InvoiceLine() {}

  InvoiceLine(
      Invoice invoice,
      UUID shiftId,
      String staffName,
      LocalDate workDate,
      WorkedMinutes worked,
      BigDecimal amount) {
    this.invoice = invoice;
    this.shiftId = shiftId;
    this.staffName = staffName;
    this.workDate = workDate;
    this.worked = worked;
    this.amount = amount;
  }

  public UUID getId() {
    return id;
  }

  public Invoice getInvoice() {
    return invoice;
  }

  public UUID getShiftId() {
    return shiftId;
  }

  public String getStaffName() {
    return staffName;
  }

  public LocalDate getWorkDate() {
    return workDate;
  }

  public WorkedMinutes getWorked() {
    return worked;
  }

  public BigDecimal getAmount() {
    return amount;
  }
}
