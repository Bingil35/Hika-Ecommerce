FROM eclipse-temurin:25.0.5.1_2-jre-noble@sha256:22979b66470fe2b26bfe2716793388ddcc131cc6965772f1d0383c8154138fdd
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 hika \
    && useradd --uid 10001 --gid hika --no-create-home hika
WORKDIR /app
ARG SERVICE
ARG JAR_VERSION=0.0.1-SNAPSHOT
ARG BUILD_REVISION=unknown
LABEL org.opencontainers.image.source="https://github.com/Bingil35/Hika-Ecommerce" \
      org.opencontainers.image.revision="${BUILD_REVISION}" \
      com.hika.service="${SERVICE}"
COPY --chown=10001:10001 services/${SERVICE}/target/${SERVICE}-${JAR_VERSION}.jar /app/app.jar
USER 10001:10001
ENV SPRING_PROFILES_ACTIVE=container
HEALTHCHECK --interval=10s --timeout=3s --start-period=60s --retries=6 \
  CMD curl --fail --silent --max-time 2 http://127.0.0.1:9000/actuator/health/readiness || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "/app/app.jar"]
