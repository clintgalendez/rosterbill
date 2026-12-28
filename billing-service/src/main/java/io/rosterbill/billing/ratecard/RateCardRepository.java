package io.rosterbill.billing.ratecard;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RateCardRepository extends JpaRepository<RateCard, UUID> {}
