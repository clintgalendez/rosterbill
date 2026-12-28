package io.rosterbill.timesheet.staff;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffRepository extends JpaRepository<Staff, UUID> {

  Optional<Staff> findByEmailIgnoreCase(String email);
}
