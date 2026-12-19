# syntax=docker/dockerfile:1

FROM eclipse-temurin:21-jdk-jammy AS jdk

FROM debian:bookworm-slim AS builder

COPY --from=jdk /opt/java/openjdk /opt/java/openjdk
ENV JAVA_HOME=/opt/java/openjdk
ENV PATH="${JAVA_HOME}/bin:${PATH}"

RUN apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates \
    curl \
    libcurl4-openssl-dev \
    libcrypt-dev \
    libncurses5 \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /workspace

# Copy Gradle wrapper and build definitions first for caching
COPY gradlew gradlew.bat gradle.properties settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
COPY shared/build.gradle.kts ./shared/
COPY backend/build.gradle.kts ./backend/
COPY frontend/build.gradle.kts ./frontend/

RUN chmod +x ./gradlew

# Copy source code
COPY shared/src ./shared/src
COPY backend/src ./backend/src
COPY frontend/src ./frontend/src

# Run native shared + black-box backend tests, build Compose HTML frontend, and link Linux x64 release binary
RUN ./gradlew --no-daemon --console=plain \
    :shared:linuxX64Test \
    :backend:linuxX64Test \
    :frontend:jsBrowserDistribution \
    :backend:linkReleaseExecutableLinuxX64

RUN mkdir -p /out/static \
    && cp backend/build/bin/linuxX64/releaseExecutable/steambans-backend.kexe /out/steambans-backend \
    && cp -r frontend/build/dist/js/productionExecutable/* /out/static/ \
    && chmod +x /out/steambans-backend \
    && ldd /out/steambans-backend

FROM debian:bookworm-slim AS runtime

RUN apt-get update && apt-get install -y --no-install-recommends \
    ca-certificates \
    libcurl4 \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --no-create-home steambans

WORKDIR /app
COPY --from=builder /out/steambans-backend /app/steambans-backend
COPY --from=builder /out/static /app/static

USER steambans

ENV PORT=8080
ENV HOST=0.0.0.0
ENV STATIC_DIR=/app/static

EXPOSE 8080

ENTRYPOINT ["/app/steambans-backend"]
