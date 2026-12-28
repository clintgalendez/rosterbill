package io.rosterbill.timesheet.staff;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentRepository extends JpaRepository<Assignment, UUID> {

  Optional<Assignment> findByStaffIdAndClientId(UUID staffId, UUID clientId);
}
