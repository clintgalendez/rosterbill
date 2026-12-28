package io.rosterbill.billing.summary;

import io.rosterbill.billing.invoice.ShiftBilled;
import io.rosterbill.billing.ratecard.RateCard;
import io.rosterbill.billing.ratecard.RateCardRepository;
import io.rosterbill.billing.web.NotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
class ClientSummaryService {

  static final String CACHE = "client-summaries";

  private final RateCardRepository rateCards;
  private final JdbcClient jdbc;

  ClientSummaryService(RateCardRepository rateCards, JdbcClient jdbc) {
    this.rateCards = rateCards;
    this.jdbc = jdbc;
  }

  @Cacheable(cacheNames = CACHE, key = "#clientId + ':' + #year")
  @Transactional(readOnly = true)
  public ClientSummary summarise(UUID clientId, int year) {
    RateCard rates =
        rateCards
            .findById(clientId)
            .orElseThrow(() -> new NotFoundException("This client has no rate card"));
    List<ClientSummary.Month> months =
        jdbc.sql(
                """
                SELECT i.period,
                       count(*) AS shifts,
                       sum(l.regular_day_minutes + l.regular_night_minutes
                           + l.overtime_day_minutes + l.overtime_night_minutes) AS minutes,
                       sum(l.amount) AS amount
                FROM invoice i
                JOIN invoice_line l ON l.invoice_id = i.id
                WHERE i.client_id = :clientId AND i.period >= :from AND i.period < :to
                GROUP BY i.period
                ORDER BY i.period
                """)
            .param("clientId", clientId)
            .param("from", LocalDate.of(year, 1, 1))
            .param("to", LocalDate.of(year + 1, 1, 1))
            .query((row, _) ->
                new ClientSummary.Month(
                    YearMonth.from(row.getObject("period", LocalDate.class)),
                    row.getLong("shifts"),
                    row.getLong("minutes"),
                    row.getObject("amount", BigDecimal.class)))
            .list();
    return new ClientSummary(clientId, year, rates.getCurrency().getCurrencyCode(), months);
  }

  /**
   * Runs after the commit, because evicting earlier would let another request cache the old total
   * again. A request that read the old total just before the commit can still store it just after
   * this, and the expiry time limits how long that lasts.
   */
  @TransactionalEventListener
  @CacheEvict(cacheNames = CACHE, key = "#billed.clientId() + ':' + #billed.month().year")
  public void forget(ShiftBilled billed) {}
}
