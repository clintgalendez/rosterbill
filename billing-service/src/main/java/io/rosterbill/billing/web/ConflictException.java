package io.rosterbill.billing.web;

/** The request is valid, but not in the current state of the thing it applies to. */
public class ConflictException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ConflictException(String message) {
    super(message);
  }
}
