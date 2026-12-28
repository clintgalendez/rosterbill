package io.rosterbill.timesheet.staff;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface StaffRepository extends JpaRepository<Staff, UUID> {

  Optional<Staff> findByEmailIgnoreCase(String email);

  /** Makes concurrent changes to one person's shifts wait for each other. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from Staff s where s.id = :id")
  Optional<Staff> lockById(UUID id);
}
