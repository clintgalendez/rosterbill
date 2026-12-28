package io.rosterbill.billing.ratecard;

import io.rosterbill.billing.web.ConflictException;
import io.rosterbill.billing.web.NotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rate-cards/{clientId}")
@PreAuthorize("hasRole('BILLING')")
class RateCardController {

  private final RateCardRepository rateCards;

  RateCardController(RateCardRepository rateCards) {
    this.rateCards = rateCards;
  }

  @GetMapping
  Rates get(@PathVariable UUID clientId) {
    return rateCards
        .findById(clientId)
        .map(Rates::of)
        .orElseThrow(() -> new NotFoundException("This client has no rate card"));
  }

  /** New rates apply to shifts billed from now on. Lines already on an invoice keep their price. */
  @PutMapping
  @Transactional
  Rates put(@PathVariable UUID clientId, @Valid @RequestBody Rates rates) {
    rateCards
        .findById(clientId)
        .filter(existing -> !existing.getCurrency().equals(rates.currency()))
        .ifPresent(existing -> {
          // An open invoice would otherwise add up amounts in two currencies.
          throw new ConflictException(
              "This client is billed in " + existing.getCurrency() + ", which cannot change");
        });
    return Rates.of(rateCards.save(rates.toRateCard(clientId)));
  }

  record Rates(
      @NotBlank String clientName,
      @NotNull Currency currency,
      @NotNull @Positive @Digits(integer = 6, fraction = 4) BigDecimal hourlyRate,
      @NotNull @DecimalMin("0") @DecimalMax("5") @Digits(integer = 1, fraction = 4)
          BigDecimal nightPremium,
      @NotNull @DecimalMin("1") @DecimalMax("5") @Digits(integer = 1, fraction = 4)
          BigDecimal overtimeMultiplier) {

    static Rates of(RateCard card) {
      return new Rates(
          card.getClientName(),
          card.getCurrency(),
          card.getHourlyRate(),
          card.getNightPremium(),
          card.getOvertimeMultiplier());
    }

    RateCard toRateCard(UUID clientId) {
      return new RateCard(
          clientId, clientName, currency, hourlyRate, nightPremium, overtimeMultiplier);
    }
  }
}
