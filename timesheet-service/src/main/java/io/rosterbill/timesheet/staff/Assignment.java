package io.rosterbill.timesheet.staff;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

/** One person working for one client, answerable to one supervisor. */
@Entity
public class Assignment {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private Staff staff;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private Client client;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  private Staff supervisor;

  protected Assignment() {}

  public Assignment(Staff staff, Client client, Staff supervisor) {
    this.staff = staff;
    this.client = client;
    this.supervisor = supervisor;
  }

  public UUID getId() {
    return id;
  }

  public Staff getStaff() {
    return staff;
  }

  public Client getClient() {
    return client;
  }

  public Staff getSupervisor() {
    return supervisor;
  }
}
