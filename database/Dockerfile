FROM golang:1.27.5-alpine3.24@sha256:73ccbb50bd7aee45389a12248d61e76f144a841429551fd6208201b535b09868 AS gosu-builder
ARG GOSU_VERSION=1.19
RUN CGO_ENABLED=0 go install github.com/tianon/gosu@${GOSU_VERSION}

FROM mysql:9.7.4.1@sha256:5f4a2cb7e07ec00c119d129fea05b4f6013017ff1967eec9754c33dbb076be96 AS prepared

# Upgrade the curl runtime from the supported Oracle Linux repository before
# flattening the image so newly fixed transport CVEs do not remain in the
# otherwise digest-pinned upstream snapshot.
# mysql-shell embeds an additional Python/Go runtime that is not used by the
# server, initialization entrypoint, healthcheck, or this application's SQL
# workflow. Removing it cuts the runtime attack surface while retaining
# mysqld, mysql, mysqladmin and mysqldump from server-minimal.
RUN microdnf upgrade -y curl-7.76.1-44.el9_9.1 libcurl-7.76.1-44.el9_9.1 \
    && microdnf remove -y mysql-shell \
    && microdnf clean all \
    && rm -rf /var/cache/dnf /usr/local/bin/gosu
COPY --from=gosu-builder /go/bin/gosu /usr/local/bin/gosu

# Copy the prepared root filesystem into a fresh final layer. A plain package
# removal leaves mysql-shell bytes in an inherited image layer, so scanners and
# anyone with layer access can still see that unnecessary runtime. The final
# stage preserves the official entrypoint/server contract without those bytes.
FROM scratch
COPY --from=prepared / /

ENV PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
    GOSU_VERSION=1.19 \
    MYSQL_MAJOR=9.7 \
    MYSQL_VERSION=9.7.4.1-1.el9
VOLUME ["/var/lib/mysql"]
EXPOSE 3306 33060
ENTRYPOINT ["docker-entrypoint.sh"]
CMD ["mysqld"]
