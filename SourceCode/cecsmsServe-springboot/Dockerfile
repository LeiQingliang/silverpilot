# syntax=docker/dockerfile:1.7
FROM eclipse-temurin:25.0.5_8-jdk-resolute@sha256:1ba05eab8e59bad9cbc9c6294b5c4a1d71150cfd00a5cdf04e67bb36a0a10916 AS build
WORKDIR /workspace
COPY .mvn .mvn
COPY mvnw mvnw.cmd pom.xml ./
COPY src src
RUN --mount=type=cache,target=/root/.m2/repository,sharing=locked \
    chmod +x mvnw \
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
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system --gid 10001 silverpilot \
    && useradd --system --uid 10001 --gid silverpilot --home-dir /app silverpilot
WORKDIR /app
COPY --from=build --chown=silverpilot:silverpilot /workspace/target/cecsms-serve-*.jar /app/cecsms-serve.jar
RUN mkdir -p /app/logs /app/uploads /app/knowledge-base \
    && chown -R silverpilot:silverpilot /app

# Flatten the prepared rootfs so the removed Ubuntu rock helper is absent from
# every delivered layer rather than merely hidden by an overlay whiteout.
FROM scratch AS runtime
COPY --from=runtime-rootfs / /
ENV JAVA_HOME=/opt/java/openjdk \
    JAVA_VERSION=jdk-25.0.5+8 \
    LANG=en_US.UTF-8 \
    LANGUAGE=en_US:en \
    LC_ALL=en_US.UTF-8 \
    PATH=/opt/java/openjdk/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
WORKDIR /app
USER silverpilot
EXPOSE 8083
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-Djava.security.egd=file:/dev/urandom", "-jar", "/app/cecsms-serve.jar"]
