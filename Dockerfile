# syntax=docker/dockerfile:1.7
#
# Node base for development, CI and the UI build: Node and pnpm. Production is two
# images (ADR-0029): `server`, the Java API and MCP server with Chromium and poppler,
# and `web`, Caddy serving the built UI and proxying to the server.
#
# Chromium comes from Debian rather than Google Chrome: Google ships Chrome for
# Linux on amd64 only, and the server image must also run natively on arm64 (Apple Silicon).

ARG NODE_VERSION=24

FROM node:${NODE_VERSION}-trixie-slim AS base
RUN apt-get update \
 && apt-get install -y --no-install-recommends \
      ca-certificates \
 && rm -rf /var/lib/apt/lists/*
ENV PNPM_HOME=/home/node/.local/share/pnpm \
    PATH=/home/node/.local/share/pnpm:$PATH \
    COREPACK_ENABLE_DOWNLOAD_PROMPT=0
RUN corepack enable
WORKDIR /workspace
RUN chown node:node /workspace
USER node
# Pre-fetch the pnpm version pinned in package.json so containers start offline.
RUN corepack install --global pnpm@12.15.0

# Development: the repository is bind-mounted at /workspace (see compose.yaml).
FROM base AS dev
CMD ["sleep", "infinity"]

# CI: install from the lockfile and run every check inside the image.
FROM base AS ci
COPY --chown=node:node package.json pnpm-lock.yaml pnpm-workspace.yaml ./
COPY --chown=node:node packages/web/package.json packages/web/
RUN pnpm install --frozen-lockfile
COPY --chown=node:node . .
RUN pnpm check

# Production build: every dependency from the lockfile, then the UI.
FROM base AS build
COPY --chown=node:node package.json pnpm-lock.yaml pnpm-workspace.yaml ./
COPY --chown=node:node packages/web/package.json packages/web/
RUN pnpm install --frozen-lockfile
COPY --chown=node:node . .
# The release version the UI shows (deploy workflow); empty builds show "dev".
ARG APP_VERSION=
RUN pnpm --filter @markup-resume/web build --define "APP_VERSION='${APP_VERSION}'"

# Production web: Caddy terminates TLS, serves the built UI and proxies the
# app's paths to it (deploy/Caddyfile).
FROM caddy:2.10-alpine AS web
COPY deploy/Caddyfile /etc/caddy/Caddyfile
COPY --from=build /workspace/packages/web/dist/web/browser /srv

# The Java server: built with the Maven Wrapper, run on a JRE.
FROM eclipse-temurin:25-jdk AS server-build
WORKDIR /server
COPY server/.mvn .mvn
COPY server/mvnw server/pom.xml ./
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp dependency:go-offline
COPY server/src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp package -DskipTests \
 && cp target/markup-resume-server-*.jar /server/server.jar

# Debian, not the Temurin image: Ubuntu's chromium package is a snap stub that does not run in Docker. The JRE comes
# from the Temurin image. Chromium prints PDFs over CDP (ADR-0008), poppler checks them (ADR-0009), curl serves the
# container healthcheck.
FROM debian:trixie-slim AS server
COPY --from=eclipse-temurin:25-jre /opt/java/openjdk /opt/java/openjdk
RUN apt-get update \
 && apt-get install -y --no-install-recommends \
      chromium \
      poppler-utils \
      fonts-dejavu-core \
      curl \
 && rm -rf /var/lib/apt/lists/* \
 && useradd --system --create-home --uid 10001 server
# The heap follows the container's memory limit (compose.prod.yaml); Chromium takes the rest during an export.
ENV JAVA_HOME=/opt/java/openjdk \
    PATH=/opt/java/openjdk/bin:$PATH \
    LANG=C.UTF-8 \
    CHROME_PATH=/usr/bin/chromium \
    JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=50 \
    MARKUP_ASSETS_FONTS_DIR=/opt/server/assets/fonts \
    MARKUP_ASSETS_ICONS_DIR=/opt/server/assets/icons \
    MARKUP_TEMPLATES_DIR=/opt/server/styles/templates \
    MARKUP_TEMPLATES_ATS_DIR=/opt/server/styles/ats
COPY --from=server-build /server/server.jar /opt/server/server.jar
# The style library's fonts and icons, which the server answers by URL (ADR-0007), and the template styles it puts
# into a document (ADR-0006).
COPY packages/styles/fonts/inter /opt/server/assets/fonts
COPY packages/styles/icons /opt/server/assets/icons
COPY packages/styles/templates /opt/server/styles/templates
COPY packages/styles/ats /opt/server/styles/ats
USER server
EXPOSE 8080
CMD ["java", "-jar", "/opt/server/server.jar"]
