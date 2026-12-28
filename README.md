# api-gateway

Single entry point of the system (Spring Cloud Gateway on WebFlux). It checks the JWT of every request,
routes it to the service and registers users across auth-service and user-service.

## Routes

| Path                                                       | Service       |
|------------------------------------------------------------|---------------|
| `/api/v1/orders/**`, `/api/v1/items/**`, `/api/v1/users/*/orders` | order-service |
| `/api/v1/users/**`, `/api/v1/cards/**`                     | user-service  |
| `/api/payments/**`                                         | payment-service |
| `/api/v1/auth/**` (except `register`)                      | auth-service  |
| `POST /api/v1/auth/register`                               | the gateway itself |

The order-service route is listed first, because `/api/v1/users/{id}/orders` would otherwise go to user-service.

## JWT check

Every request needs `Authorization: Bearer <access token>`, except:

- `POST /api/v1/auth/login`
- `POST /api/v1/auth/register`

`POST /api/v1/auth/refresh` also needs a valid access token, so the client refreshes the pair before the access
token expires. After that the user logs in again.

The gateway checks the RS256 signature with the public key of auth-service (JWKS, `JWT_JWK_SET_URI`), expiry, issuer and that the token is an access token (a refresh token
is rejected). Invalid requests get `401` with the usual `ApiError` body and never reach the services.
The header is forwarded, the services still check roles and ownership themselves.

## Registration

`POST /api/v1/auth/register`

```json
{"login": "ivan", "password": "password123", "name": "Ivan", "surname": "Petrov",
 "birthDate": "1995-05-20", "email": "ivan@mail.com"}
```

`201` returns `{user, login, role}`, then the user logs in with `POST /api/v1/auth/login`.

The data lives in two services, so the registration is a saga with compensations:

1. the gateway logs in as the auth-service admin (`ADMIN_LOGIN` / `ADMIN_PASSWORD`, the token is cached);
2. `POST user-service /api/v1/users` creates the profile and gives the user id;
3. `POST auth-service /api/v1/auth/credentials` saves the login and BCrypt password with this id;
4. if step 3 fails, the registration is rolled back:
   - `DELETE user-service /api/v1/users/{id}` removes the profile;
   - after a timeout or `5xx` it is unknown whether the credentials were saved, so
     `DELETE auth-service /api/v1/auth/credentials/{userId}` removes them too (idempotent).

A failed rollback is logged as `ROLLBACK FAILED` and the client still gets the original error.

| Situation                         | Response |
|-----------------------------------|----------|
| invalid body                      | `400`, nothing is called |
| email already used (user-service) | `409`, credentials are not saved |
| login already used (auth-service) | `409`, the profile is deleted |
| auth-service or user-service down | `503`, the profile is deleted |

## Health probes

`/actuator/health/liveness` and `/actuator/health/readiness` (Spring Boot Actuator) are public, no token is needed. Readiness checks only the gateway itself, not the services behind it, so one service being down does not take the whole entry point out of traffic. Kubernetes uses them as liveness and readiness probes, the manifests are in the `k8s` repository.

## Run everything

The compose file builds all services from the neighbouring repositories:

```
inno/
  api-gateway/   auth-service/   user-service/   order-service/   payment-service/
```

It also starts all databases, Redis and Kafka. All services must be on versions that verify tokens with JWKS:
auth-service `feat/JAC-33-jwks`, user-service `feat/JAC-33-jwks`, order-service `feat/JAC-24-payment-events`.

```bash
cp .env.example .env   # fill ADMIN_PASSWORD and, to keep tokens after a restart, JWT_PRIVATE_KEY
docker compose up --build
```

Only the gateway is published: `http://localhost:8000`.

## Run locally

Start the services, fill `.env` and run `./mvnw spring-boot:run`. The service URLs default to
`localhost:8081` (auth), `8080` (user) `8082` (order) and `8083` (payment).

## Tests

`./mvnw verify`. The services are replaced by WireMock, Docker is not needed.
