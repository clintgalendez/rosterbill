package io.rosterbill.timesheet.staff;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import java.time.ZoneId;
import java.util.UUID;
import org.hibernate.annotations.UuidGenerator;

@Entity
public class Staff {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  private String email;
  private String fullName;
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  private Role role;

  private ZoneId timeZone;

  protected Staff() {}

  public Staff(String email, String fullName, String passwordHash, Role role, ZoneId timeZone) {
    this.email = email;
    this.fullName = fullName;
    this.passwordHash = passwordHash;
    this.role = role;
    this.timeZone = timeZone;
  }

  public UUID getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  public String getFullName() {
    return fullName;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public Role getRole() {
    return role;
  }

  /** Where the person works, which decides what counts as night. */
  public ZoneId getTimeZone() {
    return timeZone;
  }
}
