package io.rosterbill.timesheet;

import io.rosterbill.timesheet.staff.Assignment;
import io.rosterbill.timesheet.staff.AssignmentRepository;
import io.rosterbill.timesheet.staff.Client;
import io.rosterbill.timesheet.staff.ClientRepository;
import io.rosterbill.timesheet.staff.Role;
import io.rosterbill.timesheet.staff.Staff;
import io.rosterbill.timesheet.staff.StaffRepository;
import java.time.ZoneId;
import java.util.UUID;

/** Creates rows with unique names, so tests can share a database without cleaning it. */
public class TestData {

  private final StaffRepository staff;
  private final ClientRepository clients;
  private final AssignmentRepository assignments;

  TestData(StaffRepository staff, ClientRepository clients, AssignmentRepository assignments) {
    this.staff = staff;
    this.clients = clients;
    this.assignments = assignments;
  }

  public Staff staff(Role role) {
    String email = role + "-" + UUID.randomUUID() + "@example.com";
    return staff.save(new Staff(email, "Test " + role, "{noop}pw", role, ZoneId.of("Asia/Manila")));
  }

  public Assignment assignment() {
    return assignment(staff(Role.EMPLOYEE), staff(Role.SUPERVISOR));
  }

  public Assignment assignment(Staff employee, Staff supervisor) {
    Client client = clients.save(new Client("Client " + UUID.randomUUID()));
    return assignments.save(new Assignment(employee, client, supervisor));
  }
}
