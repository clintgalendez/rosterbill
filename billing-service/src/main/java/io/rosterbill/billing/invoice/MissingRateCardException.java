package io.rosterbill.billing.invoice;

import java.util.UUID;

public class MissingRateCardException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  MissingRateCardException(UUID clientId) {
    super("Client " + clientId + " has no rate card");
  }
}
