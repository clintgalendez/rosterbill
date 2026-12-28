package io.rosterbill.billing;

import io.rosterbill.billing.ratecard.RateCard;
import io.rosterbill.billing.ratecard.RateCardRepository;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.UUID;
import org.springframework.transaction.support.TransactionTemplate;

/** Creates rows with unique IDs, so tests can share a database without cleaning it. */
public class TestData {

  private final RateCardRepository rateCards;
  private final TransactionTemplate transaction;

  TestData(RateCardRepository rateCards, TransactionTemplate transaction) {
    this.rateCards = rateCards;
    this.transaction = transaction;
  }

  public void inTransaction(Runnable work) {
    transaction.executeWithoutResult(_ -> work.run());
  }

  /** A new client paying USD 12 an hour, 10% more at night and 25% more for overtime. */
  public UUID client() {
    UUID clientId = UUID.randomUUID();
    rateCards.save(
        new RateCard(
            clientId,
            "Client " + clientId,
            Currency.getInstance("USD"),
            new BigDecimal("12.00"),
            new BigDecimal("0.10"),
            new BigDecimal("1.25")));
    return clientId;
  }
}
