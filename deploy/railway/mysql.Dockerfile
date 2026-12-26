# Build from the repository root. Keep the baseline aligned with database/Dockerfile.
FROM golang:1.27.5-alpine3.24@sha256:73ccbb50bd7aee45389a12248d61e76f144a841429551fd6208201b535b09868 AS gosu-builder
ARG GOSU_VERSION=1.19
RUN CGO_ENABLED=0 go install github.com/tianon/gosu@${GOSU_VERSION}

FROM mysql:9.7.4.1@sha256:5f4a2cb7e07ec00c119d129fea05b4f6013017ff1967eec9754c33dbb076be96 AS prepared
RUN microdnf upgrade -y curl-7.76.1-44.el9_9.1 libcurl-7.76.1-44.el9_9.1 \
    && microdnf remove -y mysql-shell \
    && microdnf install -y httpd-tools \
    && microdnf clean all \
    && rm -rf /var/cache/dnf /usr/local/bin/gosu
COPY --from=gosu-builder /go/bin/gosu /usr/local/bin/gosu
COPY database/a_old.sql /opt/silverpilot/a_old.sql
COPY deploy/railway/mysql-init-accounts.sh /docker-entrypoint-initdb.d/10-silverpilot.sh
COPY deploy/railway/mysql-entrypoint.sh /usr/local/bin/silverpilot-mysql-entrypoint.sh
# The official MySQL entrypoint sources non-executable .sh files, which makes
# its docker_process_sql helper available without exposing database credentials.
RUN chmod 0644 /opt/silverpilot/a_old.sql /docker-entrypoint-initdb.d/10-silverpilot.sh \
    && chmod 0755 /usr/local/bin/silverpilot-mysql-entrypoint.sh

FROM scratch
COPY --from=prepared / /
ENV PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
    GOSU_VERSION=1.19 \
    MYSQL_MAJOR=9.7 \
    MYSQL_VERSION=9.7.4.1-1.el9 \
    MYSQL_DATABASE=a_old \
    MYSQL_USER=cecsms \
    TZ=Asia/Shanghai
# Railway mounts the persistent volume at /var/lib/mysql through service settings.
# Its builder rejects Dockerfile VOLUME directives.
EXPOSE 3306
ENTRYPOINT ["silverpilot-mysql-entrypoint.sh"]
CMD ["mysqld", "--bind-address=::", "--character-set-server=utf8mb4", "--collation-server=utf8mb4_0900_ai_ci", "--default-time-zone=+08:00"]
