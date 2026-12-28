package io.rosterbill.billing.ratecard;

import static org.assertj.core.api.Assertions.assertThat;

import io.rosterbill.billing.invoice.WorkedMinutes;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RateCardTest {

  @ParameterizedTest(name = "{0} {1}/h for {2}+{3}+{4}+{5} minutes is {6}")
  @CsvSource({
    // currency, hourly rate, regular day, regular night, overtime day, overtime night, amount
    "USD, 12.00, 480,   0,  0,  0,  96.00",
    "USD, 12.00,   0, 480,  0,  0, 105.60",
    "USD, 12.00,   0,   0, 60,  0,  15.00",
    // 12.00 x 1.25 x 1.10
    "USD, 12.00,   0,   0,  0, 60,  16.50",
    // 12.00 + 7 x 13.20 + 15.00
    "USD, 12.00,  60, 420, 60,  0, 119.40",
    // 10.01 x 50 / 60 = 8.341666...
    "USD, 10.01,  50,   0,  0,  0,   8.34",
    // Exactly half a cent rounds up.
    "USD,  0.30,   1,   0,  0,  0,   0.01",
    // Yen have no minor unit: 1000 / 60 = 16.666...
    "JPY,  1000,   1,   0,  0,  0,     17",
    "USD, 12.00,   0,   0,  0,  0,   0.00",
  })
  void pricesEachKindOfMinuteAndRoundsOnce(
      String currency,
      BigDecimal hourlyRate,
      int day,
      int night,
      int overtimeDay,
      int overtimeNight,
      BigDecimal amount) {
    RateCard rates =
        new RateCard(
            UUID.randomUUID(),
            "Client",
            Currency.getInstance(currency),
            hourlyRate,
            new BigDecimal("0.10"),
            new BigDecimal("1.25"));

    assertThat(rates.price(new WorkedMinutes(day, night, overtimeDay, overtimeNight)))
        .isEqualTo(amount);
  }
}
