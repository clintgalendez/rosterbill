#!/bin/bash
# Succeeds if the service on this port is ready. The Java image has no curl or wget.
exec 3<>"/dev/tcp/localhost/$1"
printf 'GET /actuator/health/readiness HTTP/1.0\r\n\r\n' >&3
read -r _ status _ <&3
[ "$status" = 200 ]
