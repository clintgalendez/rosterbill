package io.rosterbill.billing.ratecard;

import io.rosterbill.billing.invoice.WorkedMinutes;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.UUID;

/** What a client pays for an hour of someone's time. */
@Entity
public class RateCard {

  private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);

  @Id private UUID clientId;
  private String clientName;
  private Currency currency;
  private BigDecimal hourlyRate;
  private BigDecimal nightPremium;
  private BigDecimal overtimeMultiplier;

  protected RateCard() {}

  public RateCard(
      UUID clientId,
      String clientName,
      Currency currency,
      BigDecimal hourlyRate,
      BigDecimal nightPremium,
      BigDecimal overtimeMultiplier) {
    this.clientId = clientId;
    this.clientName = clientName;
    this.currency = currency;
    this.hourlyRate = hourlyRate;
    this.nightPremium = nightPremium;
    this.overtimeMultiplier = overtimeMultiplier;
  }

  /**
   * Prices one shift. The night premium applies on top of overtime, and the result is rounded once,
   * to the currency's smallest unit.
   */
  public BigDecimal price(WorkedMinutes worked) {
    BigDecimal night = BigDecimal.ONE.add(nightPremium);
    BigDecimal billableMinutes =
        BigDecimal.valueOf(worked.regularDay())
            .add(night.multiply(BigDecimal.valueOf(worked.regularNight())))
            .add(overtimeMultiplier.multiply(BigDecimal.valueOf(worked.overtimeDay())))
            .add(
                overtimeMultiplier
                    .multiply(night)
                    .multiply(BigDecimal.valueOf(worked.overtimeNight())));
    return hourlyRate
        .multiply(billableMinutes)
        .divide(MINUTES_PER_HOUR, currency.getDefaultFractionDigits(), RoundingMode.HALF_UP);
  }

  public UUID getClientId() {
    return clientId;
  }

  public String getClientName() {
    return clientName;
  }

  public Currency getCurrency() {
    return currency;
  }

  public BigDecimal getHourlyRate() {
    return hourlyRate;
  }

  public BigDecimal getNightPremium() {
    return nightPremium;
  }

  public BigDecimal getOvertimeMultiplier() {
    return overtimeMultiplier;
  }
}
