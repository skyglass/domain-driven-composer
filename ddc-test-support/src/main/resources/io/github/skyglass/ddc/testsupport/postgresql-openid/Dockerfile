# PostgreSQL 18 with Percona's pg_oidc_validator (Apache-2.0), the validator module of token logins
# (probe-postgresqls-openid-login, ADR-164). PostgresqlOpenidImage builds it once and tags it by this file's hash.
FROM postgres:18 AS build
# Release 1.1.0, pinned by its commit.
ARG VALIDATOR_COMMIT=ba9c4cb2dc9bd2e9779c7a33f7a30c9bb8c97862
RUN apt-get update \
    && apt-get install -y --no-install-recommends postgresql-server-dev-18 g++ make libcurl4-openssl-dev libkrb5-dev \
        git ca-certificates \
    && rm -rf /var/lib/apt/lists/*
RUN git init -q /src && cd /src \
    && git fetch -q --depth 1 https://github.com/Percona-Lab/pg_oidc_validator.git "$VALIDATOR_COMMIT" \
    && git checkout -q FETCH_HEAD \
    && make USE_PGXS=1 -j4 \
    && make USE_PGXS=1 install DESTDIR=/out

FROM postgres:18
# ca-certificates: the entrypoint trusts the test CA, which signs Keycloak's certificate. libpq-oauth: psql's device
# flow; it comes only for libpq 19, which it installs beside psql 18 (doc/experiments/postgresql-openid-login.md).
RUN apt-get update \
    && apt-get install -y --no-install-recommends libcurl4t64 ca-certificates libpq-oauth \
    && rm -rf /var/lib/apt/lists/*
COPY --from=build /out/ /
