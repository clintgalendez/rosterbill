# 5. Signed tokens with a shared secret

Date: 2026-12-28

## Context

Both services need to know who is calling and what they may do, without billing-service asking
timesheet-service on every request.

## Decision

timesheet-service checks passwords and issues a one-hour JWT signed with HMAC-SHA256. Both services
verify it with Spring Security's resource server support. The secret comes from the environment, and
a service refuses to start if it is missing or shorter than 32 characters.

## Alternatives

- **An identity provider** such as Keycloak. The right choice for a real deployment. It would add a
  large dependency to a project about something else.
- **A key pair.** billing-service could then verify tokens but not create them. That is better, and is
  the first thing to change if a third service appears.
- **Sessions.** Would need a store shared by both services.

## Consequences

Anyone with the secret can create tokens, so both services have to protect it. A token cannot be
revoked before it expires. Sign-in attempts are not limited here and would need a gateway to do that.
Moving to an identity provider would replace `JwtDecoder` and the sign-in endpoint, and the rest of
the code only sees roles.
