package io.rosterbill.timesheet.shift;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface ShiftRepository
    extends JpaRepository<Shift, UUID>, JpaSpecificationExecutor<Shift> {

  @Query(
      """
      select s from Shift s
      join fetch s.staff
      join fetch s.assignment a
      join fetch a.client
      where s.id = :id and a.supervisor.id = :supervisorId
      """)
  Optional<Shift> findSupervised(UUID id, UUID supervisorId);
}
