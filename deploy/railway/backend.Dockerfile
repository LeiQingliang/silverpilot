# syntax=docker/dockerfile:1.7
# Build from the repository root. Keep the reviewed backend baseline in sync
# with SourceCode/cecsmsServe-springboot/Dockerfile.
FROM eclipse-temurin:25.0.5_8-jdk-resolute@sha256:1ba05eab8e59bad9cbc9c6294b5c4a1d71150cfd00a5cdf04e67bb36a0a10916 AS build
WORKDIR /workspace
COPY SourceCode/cecsmsServe-springboot/.mvn .mvn
COPY SourceCode/cecsmsServe-springboot/mvnw SourceCode/cecsmsServe-springboot/mvnw.cmd SourceCode/cecsmsServe-springboot/pom.xml ./
COPY SourceCode/cecsmsServe-springboot/src src
# Use ordinary build layers so this file works without a Railway-service-specific cache ID.
RUN chmod +x mvnw \
    && attempt=1 \
    && while [ "$attempt" -le 3 ]; do \
         if ./mvnw -B -ntp -DskipTests package; then break; fi; \
         if [ "$attempt" -eq 3 ]; then exit 1; fi; \
         echo "Maven build request failed; bounded retry $attempt of 2"; \
         sleep $((attempt * 5)); \
         attempt=$((attempt + 1)); \
       done

FROM eclipse-temurin:25.0.5_8-jre-resolute@sha256:480ef64e4540d45b0301e8afb7873bd3fa61ce93c5f66273eb569420718f38e2 AS runtime-rootfs
RUN rm -f /usr/bin/pebble \
    && apt-get update \
    && apt-get install -y --no-install-recommends curl util-linux \
    && command -v setpriv \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 silverpilot \
    && useradd --system --uid 10001 --gid silverpilot --home-dir /app silverpilot
WORKDIR /app
COPY --from=build /workspace/target/cecsms-serve-*.jar /app/cecsms-serve.jar
COPY knowledge-base/ima-ready /app/knowledge-base
COPY image /app/repository-media/image
COPY file /app/repository-media/file
COPY video /app/repository-media/video
COPY deploy/railway/backend-entrypoint.sh /usr/local/bin/silverpilot-backend-entrypoint
RUN chmod 0555 /usr/local/bin/silverpilot-backend-entrypoint \
    && chmod 0444 /app/cecsms-serve.jar \
    && chmod -R a-w /app/knowledge-base /app/repository-media \
    && mkdir -p /app/logs /app/uploads \
    && chown silverpilot:silverpilot /app/logs /app/uploads

# Retain the original flattened runtime layout. Root is used only to prepare
# the Railway volume mount; the entrypoint drops privileges before Java starts.
FROM scratch AS runtime
COPY --from=runtime-rootfs / /
ENV JAVA_HOME=/opt/java/openjdk \
    JAVA_VERSION=jdk-25.0.5+8 \
    LANG=en_US.UTF-8 \
    LANGUAGE=en_US:en \
    LC_ALL=en_US.UTF-8 \
    PATH=/opt/java/openjdk/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin \
    SPRING_PROFILES_ACTIVE=docker \
    PORT=8083 \
    CECSMS_SERVER_PORT=8083 \
    CECSMS_KNOWLEDGE_BASE_PATH=/app/knowledge-base \
    CECSMS_LEGACY_ASSET_DIR=/app/repository-media \
    CECSMS_UPLOAD_DIR=/app/uploads \
    CECSMS_REDIS_ENABLED=true \
    CECSMS_REDIS_HEALTH_ENABLED=true \
    CECSMS_DEMO_READ_ONLY_ENABLED=true \
    CECSMS_AI_MOCK_ENABLED=false
WORKDIR /app
USER root
EXPOSE 8083
ENTRYPOINT ["/usr/local/bin/silverpilot-backend-entrypoint"]
